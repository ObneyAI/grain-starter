(ns statekeeper.contribution-test
  (:require [clojure.java.io :as io]
            [clojure.java.shell :as sh]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]])
  (:import [java.nio.file Files]
           [java.nio.file.attribute FileAttribute]))

(defn command [dir & args]
  (apply sh/sh (concat args [:dir dir])))

(defn checked [dir & args]
  (let [{:keys [exit err out]} (apply command dir args)]
    (when-not (zero? exit)
      (throw (ex-info (str out err) {:command args :exit exit})))
    out))

(defn write-file [repo path content]
  (let [file (io/file repo path)]
    (io/make-parents file)
    (spit file content)))

(defn copy-tools [repo]
  (doseq [path (concat ["workspace.edn" ".githooks/pre-commit"]
                       (map str (filter #(.isFile %) (file-seq (io/file "scripts")))))]
    (let [dest (io/file repo path)]
      (io/make-parents dest)
      (io/copy (io/file path) dest)))
  (.setExecutable (io/file repo ".githooks/pre-commit") true))

(defn with-repository [f]
  (let [repo (.toFile (Files/createTempDirectory "grain hook " (make-array FileAttribute 0)))]
    (try
      (copy-tools repo)
      (write-file repo "statekeeper.allium" "-- allium: 3\n")
      (.mkdirs (io/file repo "components"))
      (checked repo "git" "init" "--quiet")
      (checked repo "git" "config" "user.name" "Fixture")
      (checked repo "git" "config" "user.email" "fixture@example.invalid")
      (checked repo "git" "config" "commit.gpgsign" "false")
      (checked repo "sh" "scripts/install-hooks.sh")
      (checked repo "git" "add" ".")
      (f repo)
      (finally
        (doseq [file (reverse (file-seq repo))] (io/delete-file file))))))

(defn commit-result [repo]
  (let [{:keys [out err exit]} (command repo "git" "commit" "--quiet" "-m" "fixture")]
    [exit (str out err)]))

(deftest hook-checks-index
  (with-repository
    (fn [repo]
      (let [path "development/subscriptions.clj"
            invalid "(def subscriptions {:grain/read-models {:fixture/items 2}})"
            valid "(def subscriptions {:grain/read-models {:fixture/items 1}})"]
        (write-file repo path invalid)
        (checked repo "git" "add" path)
        (write-file repo path valid)
        (let [[exit report] (commit-result repo)]
          (is (pos? exit))
          (is (str/includes? report "must use literal version 1") report)
          (is (= valid (slurp (io/file repo path))))
          (is (= invalid (checked repo "git" "show" (str ":" path)))))
        (checked repo "git" "add" path)
        (write-file repo "unstaged.py" "")
        (is (zero? (first (commit-result repo))))
        (testing "a forbidden staged path outside the application is checked"
          (write-file repo "Gemfile" "")
          (write-file repo "runner" "#!/usr/bin/env ruby\n")
          (checked repo "git" "add" "unstaged.py" "Gemfile" "runner")
          (io/delete-file (io/file repo "unstaged.py"))
          (let [[exit report] (commit-result repo)]
            (is (pos? exit))
            (is (str/includes? report "Gemfile") report)
            (is (str/includes? report "runner") report)
            (is (str/includes? report "unstaged.py") report)))))))

(deftest base-review-covers-exact-staged-change
  (with-repository
    (fn [repo]
      (let [path "bases/fixture/deps.edn"]
        (write-file repo path "{}")
        (checked repo "git" "add" path)
        (let [[exit report] (commit-result repo)
              fingerprint (second (re-find #"Review fingerprint: ([0-9a-f]{64})" report))]
          (is (pos? exit))
          (is (some? fingerprint) report)
          (when fingerprint
            (checked repo "bb" "scripts/lint_base_changes.bb" "approve" fingerprint
                     "Fixture reviewer" "Fixture wiring")
            (write-file repo path "{:paths []}")
            (checked repo "git" "add" path)
            (is (pos? (first (commit-result repo))))
            (write-file repo path "{}")
            (checked repo "git" "add" path)
            (is (zero? (first (commit-result repo))))))))))

(deftest read-model-versions
  (with-repository
    (fn [repo]
      (doseq [[source expected] [["(r/defreadmodel :sample rows {:version 1} [s e] s)" 0]
                                 ["(r/defreadmodel :sample rows {:version 2} [s e] s)" 1]
                                 ["{:grain/read-models (r/query-models query)}" 0]
                                 ["{:grain/read-models {:sample/rows current-version}}" 1]]]
        (write-file repo "fixture.clj" source)
        (is (= expected (:exit (command repo "bb" "scripts/lint_read_model_versions.bb"
                                        "fixture.clj"))) source)))))

(deftest lint-diagnostics-across-forms
  (with-repository
    (fn [repo]
      (doseq [[lint source diagnostic]
              [["lint_no_declare.bb"
                "(ns fixture)\n(do (require '[clojure.core :rename {declare ahead}]))\n(do\n  (ahead f))"
                "fixture.clj:4:4: error: declare is banned"]
               ["lint_explicit_dependencies.bb"
                "(ns fixture (:refer-clojure :rename {requiring-resolve lookup}))\n(lookup 'fixture/f)"
                "fixture.clj:2:2: error: requiring-resolve is banned"]
               ["lint_code_comments.bb"
                "(ns fixture (:refer-clojure :rename {comment aside}))\n(aside ignored)"
                "fixture.clj:2:1: error: Comment forms are banned"]
               ["lint_no_sql_delete.bb"
                "(ns fixture)\n  (str \"\\u0044EL\" ; split literal\n       (str \"ETE\" \" FRO\") \"M records\")"
                "fixture.clj:2:3: error: SQL DELETE statements are banned"]
               ["lint_no_declare.bb" "(ns fixture" "Cannot lint source"]]]
        (write-file repo "fixture.clj" source)
        (let [{:keys [exit out]} (command repo "bb" (str "scripts/" lint) "fixture.clj")]
          (is (pos? exit) lint)
          (is (str/includes? out diagnostic) out))))))

(deftest exactly-one-workspace-specification
  (with-repository
    (fn [repo]
      (let [extra ".tooling/extra.ALLIUM"
            lint #(command repo "bb" "scripts/lint_allium_files.bb")]
        (write-file repo extra "-- allium: 3\n")
        (is (pos? (:exit (lint))))
        (is (zero? (first (commit-result repo))) "The index has only the canonical spec")
        (checked repo "git" "add" extra)
        (io/delete-file (io/file repo extra))
        (is (zero? (:exit (lint))))
        (let [[exit report] (commit-result repo)]
          (is (pos? exit))
          (is (str/includes? report extra) report))
        (checked repo "git" "add" "-u")
        (checked repo "git" "mv" "statekeeper.allium" "renamed.allium")
        (is (pos? (first (commit-result repo))) "A single spec at the wrong path is rejected")
        (checked repo "git" "rm" "-f" "renamed.allium")
        (let [[exit report] (commit-result repo)]
          (is (pos? exit))
          (is (str/includes? report "(none)") report))))))

(deftest malli-schema-policy
  (with-repository
    (fn [repo]
      (let [dir "components/status-service/src/statekeeper/status_service/interface/"
            path (str dir "schemas.clj")
            source (fn [schema]
                     (str "(ns statekeeper.status-service.interface.schemas)\n"
                          "(def helper " (pr-str schema) ")\n"
                          "(defschemas schemas {:fixture/data helper})\n"))
            lint #(command repo "bb" "scripts/lint_no_any_schemas.bb" dir)
            invalid (concat [:any :some :map :map-of :vector :set :sequential :seqable :every]
                           '[any? some? associative? coll? empty? indexed? list? map?
                             seq? seqable? sequential? set? vector?]
                           [[:map] [:map nil] [:map {:closed false}] [:map-of :keyword] [:every {:min 1}]
                            [:fn 'clojure.core/map?] '(quote coll?) '(malli.core/schema [:map])])
            registry (into {} (map-indexed (fn [i value]
                                             [(keyword "bad" (str "case-" i)) [:vector value]]) invalid))]
        (write-file repo path (str "(defschemas schemas " (pr-str registry) ")"))
        (let [{:keys [exit out]} (lint)]
          (is (pos? exit))
          (doseq [k (keys registry)]
            (is (str/includes? out (str " " k " uses generic Malli schema")) (str k))))
        (let [valid [:map [:any :string] [:map [:map-of :keyword [:set :int]]]
                     [:tags [:enum :any :map]] [:flag [:= :some]]
                     [:items [:every :int]] [:queue [:seqable :uuid]]
                     [:order [:sequential :int]] [:coords [:vector [:tuple :int :int]]]
                     [:empty [:map {:closed true}]] [:unit [:tuple]]]]
          (write-file repo path (source [:map [:payload [:maybe :some]]]))
          (checked repo "git" "add" path)
          (write-file repo path (source valid))
          (is (zero? (:exit (lint))))
          (let [[exit report] (commit-result repo)]
            (is (pos? exit))
            (is (str/includes? report ":fixture/data uses generic Malli schema :some") report))
          (checked repo "git" "add" path)
          (is (zero? (first (commit-result repo)))))))))
