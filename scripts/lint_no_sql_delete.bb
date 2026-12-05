#!/usr/bin/env bb

(ns lint-no-sql-delete
  "Reject literal SQL deletion statements without evaluating source.
   Usage: bb scripts/lint_no_sql_delete.bb [directory-or-file ...]"
  (:require [babashka.fs :as fs]
            [clojure.string :as str]
            [rewrite-clj.node :as n]
            [rewrite-clj.parser :as parser]))

(def default-roots ["components" "bases" "projects" "development" "scripts" "qa"])
(def clojure-extensions #{"clj" "cljc" "cljs" "bb" "edn"})
(def source-extensions (into clojure-extensions #{"sql" "sh" "bash" "zsh" "js" "jsx" "ts" "tsx"}))
(def deletion-pattern #"(?i)\bdelete\s+from\b")
(def failure-message "SQL DELETE statements are banned; preserve event history and use the owning service's commands")

(defn- literal-string [node]
  (case (n/tag node)
    (:token :multi-line) (let [v (n/sexpr node)] (when (string? v) v))
    :list (let [[head & args] (remove n/whitespace-or-comment? (n/children node))]
            (when (and head (= :token (n/tag head))
                       (contains? #{'str 'clojure.core/str} (n/sexpr head)))
              (let [parts (mapv literal-string args)]
                (when (every? string? parts) (apply str parts)))))
    nil))

(defn- mask-sql-comments [text]
  (let [length (count text) result (StringBuilder.)]
    (loop [i 0 depth 0 line? false]
      (if (= i length)
        (str result)
        (let [ch (.charAt ^String text i)
              pair (subs text i (min length (+ i 2)))
              newline? (contains? #{\newline \return} ch)]
          (cond
            line? (do (.append result (if newline? ch \space))
                      (recur (inc i) depth (not newline?)))
            (= pair "/*") (do (.append result "  ") (recur (+ i 2) (inc depth) false))
            (and (pos? depth) (= pair "*/"))
            (do (.append result "  ") (recur (+ i 2) (dec depth) false))
            (pos? depth) (do (.append result (if newline? ch \space))
                             (recur (inc i) depth false))
            (= pair "--") (do (.append result "  ") (recur (+ i 2) 0 true))
            :else (do (.append result ch) (recur (inc i) 0 false))))))))

(defn- text-findings [file text row col]
  (let [sql (if (or (str/includes? text "/*") (str/includes? text "--"))
              (mask-sql-comments text)
              text)
        matcher (re-matcher deletion-pattern sql)]
    (loop [findings []]
      (if (.find matcher)
        (let [prefix (subs text 0 (.start matcher))
              lines (str/split prefix #"\n" -1)
              line-offset (dec (count lines))]
          (recur (conj findings {:file file :row (+ row line-offset)
                                :col (+ (if (zero? line-offset) col 1) (count (last lines)))
                                :message failure-message})))
        findings))))

(defn lint-source [file source]
  (try
    (if (contains? clojure-extensions (fs/extension file))
      (binding [*read-eval* false]
        (let [tree (parser/parse-string-all source)]
          (vec (for [node (tree-seq n/inner? n/children tree)
                     :let [text (literal-string node)]
                     :when (and text (re-find #"(?i)delete" text))
                     :let [{:keys [row col]} (meta node)]
                     hit (text-findings file text row col)]
                 (assoc hit :row row :col col)))))
      (if (re-find #"(?i)delete" source) (text-findings file source 1 1) []))
    (catch Exception error
      [{:file file :row 1 :col 1 :message (str "Cannot lint source: " (ex-message error))}])))

(defn source-files [roots]
  (->> roots
       (mapcat (fn [root]
                 (when-not (fs/exists? root)
                   (throw (ex-info "Lint input does not exist" {:path root})))
                 (if (fs/directory? root) (fs/glob root "**") [(fs/path root)])))
       (filter fs/regular-file?)
       (filter #(contains? source-extensions (fs/extension %)))
       (map str)
       (remove #(re-find #"(^|/)(target|node_modules|\.git|\.gitlibs|\.cpcache)/" %))
       distinct sort))

(defn -main [& args]
  (try
    (let [files (source-files (if (seq args) args (filter fs/exists? default-roots)))
          findings (mapcat #(lint-source % (slurp %)) files)]
      (doseq [{:keys [file row col message]} findings]
        (println (format "%s:%s:%s: error: %s" file row col message)))
      (if (seq findings)
        (do (println (format "FAIL: %d SQL deletion violation(s)." (count findings))) 1)
        (do (println (format "OK: no SQL DELETE statements (%d source files checked)." (count files))) 0)))
    (catch Exception error
      (println "FAIL:" (ex-message error) (ex-data error)) 1)))

(when (= *file* (System/getProperty "babashka.file"))
  (System/exit (apply -main *command-line-args*)))
