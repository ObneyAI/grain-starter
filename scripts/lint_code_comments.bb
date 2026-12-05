#!/usr/bin/env bb

(ns lint-code-comments
  "Reject Clojure comments except organizational section headers.
   Docstrings stay; development/ may retain reader discards."
  (:require [babashka.fs :as fs]
            [clojure.string :as str]
            [rewrite-clj.node :as n]
            [rewrite-clj.parser :as parser]
            [rewrite-clj.zip :as z]))

(load-file (str (fs/path (fs/parent *file*) "lint_syntax.bb")))

(def default-roots ["components" "bases" "projects" "development" "scripts" "qa"])
(def max-title-length 60)

(defn development? [file]
  (str/starts-with?
   (str/replace (str (fs/relativize (fs/cwd) (fs/normalize (fs/absolutize file)))) "\\" "/")
   "development/"))

(defn- unquoted [form]
  (if (and (seq? form) (contains? #{'quote 'clojure.core/quote} (first form)))
    (second form) form))

(defn- imported-comments [spec prefix]
  (when (and (sequential? spec) (symbol? (first spec)))
    (let [[provider & options] spec
          provider (if prefix (symbol (str prefix "." provider)) provider)]
      (if (sequential? (first options))
        (mapcat #(imported-comments % provider) options)
        (when (contains? #{'clojure.core 'cljs.core} provider)
          (let [{:keys [as as-alias rename]} (apply hash-map options)]
            (cond-> []
              (or as as-alias) (conj (symbol (str (or as as-alias)) "comment"))
              (get rename 'comment) (conj (get rename 'comment)))))))))

(defn- comment-names [tree]
  (into #{'comment 'clojure.core/comment 'cljs.core/comment}
        (mapcat
         (fn [loc]
           (let [head (lint-syntax/value (z/down loc))]
             (cond
               (contains? #{:require :require-macros 'require 'clojure.core/require} head)
               (mapcat #(imported-comments (unquoted %) nil) (rest (lint-syntax/value loc)))
               (= :refer-clojure head)
               (when-let [renamed (get-in (apply hash-map (rest (lint-syntax/value loc))) [:rename 'comment])]
                 [renamed])
               (contains? #{'alias 'clojure.core/alias} head)
               (let [[_ alias provider] (lint-syntax/value loc)]
                 (when (contains? #{'clojure.core 'cljs.core} (unquoted provider))
                   [(symbol (str (unquoted alias)) "comment")])))))
         (filter #(and (= :list (z/tag %)) (not (lint-syntax/data? %))) (lint-syntax/import-locations tree)))))

(defn comment-form? [loc names]
  (and (= :list (z/tag loc))
       (contains? names (lint-syntax/value (z/down loc)))
       (not (lint-syntax/data? loc))))

(defn- title? [title]
  (and (string? title) (= title (str/trim title))
       (<= 1 (count title) max-title-length)
       (boolean (re-matches #"[\p{L}\p{N}][\p{L}\p{N} &/_-]*" title))))

(defn allowed-comment-rows [comments source]
  (let [lines (str/split-lines source)
        standalone (filter (fn [node]
                             (let [{:keys [row col]} (meta node)]
                               (str/blank? (subs (nth lines (dec row)) 0 (dec col)))))
                           comments)
        by-row (into {} (map (fn [node] [(:row (meta node)) (str/replace (n/string node) #"\r?\n$" "")])) standalone)
        columns (into {} (map (comp (juxt :row :col) meta)) standalone)
        headers (mapcat
                   (fn [[row text]]
                     (let [[_ _ title] (re-matches #";; (-{3,}|={3,}) (.+) \1" text)
                           border? (re-matches #";; (?:-{3,}|={3,})" text)
                           middle (get by-row (inc row))
                           middle-title (when middle (second (re-matches #";; (.+)" middle)))]
                       (cond
                         (title? title) [row]
                         (and border? (= text (get by-row (+ row 2))) (title? middle-title)
                              (= (get columns row) (get columns (inc row)) (get columns (+ row 2))))
                         [row (inc row) (+ row 2)])))
                   by-row)
        interpreter (when (and (= 1 (get columns 1))
                               (re-matches #"#!/usr/bin/env (?:bb|clojure)" (get by-row 1 ""))) [1])]
    (set (concat headers interpreter))))

(defn- finding [file node message]
  (assoc (select-keys (meta node) [:row :col]) :file file :message message))

(defn lint-source [file source]
  (try
    (binding [*read-eval* false]
      (let [tree (parser/parse-string-all source)
            names (comment-names tree)
            markers (when (or (str/includes? source ";") (str/includes? source "#_")
                              (str/includes? source "#!"))
                      (group-by n/tag (filter #(contains? #{:comment :uneval} (n/tag %))
                                              (tree-seq n/inner? n/children tree))))
            comments (:comment markers)
            allowed (allowed-comment-rows comments source)]
        (vec
         (sort-by (juxt :row :col)
                  (concat
                   (for [node comments :when (not (contains? allowed (:row (meta node))))]
                     (finding file node "Code comments are banned; use a standalone framed section header"))
                   (when-not (development? file)
                     (for [node (:uneval markers)]
                       (finding file node "Reader discards (#_) are allowed only in the development project")))
                   (when (str/includes? source "comment")
                     (for [loc (lint-syntax/nodes (z/of-node* tree)) :when (comment-form? loc names)]
                       (finding file (z/node loc) "Comment forms are banned; development examples may use #_ instead"))))))))
    (catch Exception error
      [{:file file :row 1 :col 1 :message (str "Cannot lint source: " (ex-message error))}])))

(defn source-files [roots]
  (->> roots
       (mapcat (fn [root]
                 (when-not (fs/exists? root)
                   (throw (ex-info "Lint input does not exist" {:path root})))
                 (if (fs/directory? root) (fs/glob root "**.{clj,cljc,cljs,bb}") [(fs/path root)])))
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
        (do (println (format "FAIL: %d code comment policy violation(s)." (count findings))) 1)
        (do (println (format "OK: code comment policy satisfied (%d source files checked)." (count files))) 0)))
    (catch Exception error
      (println "FAIL:" (ex-message error) (ex-data error)) 1)))

(when (= *file* (System/getProperty "babashka.file"))
  (System/exit (apply -main *command-line-args*)))
