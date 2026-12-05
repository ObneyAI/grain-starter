#!/usr/bin/env bb

(ns lint-no-declare
  "Ban forward declarations without evaluating source.
   Includes application, test, development and tooling code.
   Usage: bb scripts/lint_no_declare.bb [directory-or-file ...]"
  (:require [babashka.fs :as fs]
            [rewrite-clj.zip :as z]))

(load-file (str (fs/path (fs/parent *file*) "lint_syntax.bb")))

(def default-roots ["components" "bases" "projects" "development" "scripts" "qa"])

(defn- unquoted [form]
  (if (and (seq? form) (contains? #{'quote 'clojure.core/quote} (first form)))
    (second form) form))

(defn- core-references [[provider & options]]
  (when (contains? #{'clojure.core 'cljs.core} provider)
    (let [{:keys [as as-alias rename]} (apply hash-map options)
          rename (unquoted rename)]
      (cond-> []
        (or as as-alias) (conj (symbol (str (or as as-alias)) "declare"))
        (get rename 'declare) (conj (get rename 'declare))))))

(defn- libspec-references [form prefix]
  (cond
    (and (sequential? form) (symbol? (first form)))
    (let [[provider & options] form
          provider (if prefix (symbol (str prefix "." provider)) provider)]
      (if (sequential? (first options))
        (mapcat #(libspec-references % provider) options)
        (core-references (cons provider options))))
    :else []))

(defn- references [tree]
  (into #{'declare 'clojure.core/declare 'cljs.core/declare}
        (mapcat
         (fn [loc]
           (cond
             (and (= :vector (z/tag loc))
                  (some #(and (= :list (z/tag %))
                              (contains? #{:require :require-macros :use
                                           'require 'clojure.core/require 'cljs.core/require
                                           'use 'clojure.core/use} (lint-syntax/value (z/down %))))
                        (take-while some? (iterate z/up (z/up loc)))))
             (libspec-references (lint-syntax/value loc) nil)
             (= :list (z/tag loc))
             (let [[head & options] (lint-syntax/value loc)]
               (cond
                 (and (lint-syntax/in-ns? loc) (contains? #{:require :require-macros :use} head))
                 (mapcat #(libspec-references % nil) options)
                 (and (lint-syntax/in-ns? loc) (= :refer-clojure head))
                 (when-let [renamed (get-in (apply hash-map options) [:rename 'declare])]
                   [renamed])
                 (contains? #{'require 'clojure.core/require 'cljs.core/require
                              'use 'clojure.core/use} head)
                 (mapcat #(libspec-references (unquoted %) nil) options)
                 (contains? #{'refer 'clojure.core/refer 'cljs.core/refer} head)
                 (core-references (cons (unquoted (first options)) (rest options)))
                 (and (contains? #{'alias 'clojure.core/alias 'cljs.core/alias} head)
                      (contains? #{'clojure.core 'cljs.core} (unquoted (second options))))
                 [(symbol (str (unquoted (first options))) "declare")]))))
         (remove lint-syntax/data? (lint-syntax/import-locations tree)))))

(defn lint-source [file source]
  (lint-syntax/reference-findings
   file source "declare" references
   "declare is banned; define dependencies before use, or use self-recursion, local letfn or explicit function arguments"))

(defn source-files [roots]
  (->> roots
       (mapcat (fn [root]
                 (when-not (fs/exists? root)
                   (throw (ex-info "Lint input does not exist" {:path root})))
                 (if (fs/directory? root)
                   (fs/glob root "**.{clj,cljc,cljs,bb}")
                   [(fs/path root)])))
       (map str)
       (remove #(re-find #"(^|/)(target|node_modules|\.git)/" %))
       distinct sort))

(defn -main [& args]
  (try
    (let [files (source-files (if (seq args) args (filter fs/exists? default-roots)))
          findings (mapcat #(lint-source % (slurp %)) files)]
      (doseq [{:keys [file row col message]} findings]
        (println (format "%s:%s:%s: error: %s" file row col message)))
      (if (seq findings)
        (do (println (format "FAIL: %d declare reference(s)." (count findings))) 1)
        (do (println (format "OK: no forward declarations; no declare (%d source files checked)."
                             (count files))) 0)))
    (catch Exception error
      (println "FAIL:" (ex-message error) (ex-data error)) 1)))

(when (= *file* (System/getProperty "babashka.file"))
  (System/exit (apply -main *command-line-args*)))
