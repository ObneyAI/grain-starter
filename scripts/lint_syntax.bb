(ns lint-syntax
  (:require [clojure.string :as str]
            [rewrite-clj.node :as n]
            [rewrite-clj.parser :as parser]
            [rewrite-clj.zip :as z]))

(defn nodes [loc]
  (take-while (complement z/end?) (iterate z/next loc)))

(defn value [loc]
  (when loc (try (z/sexpr loc) (catch Exception _ nil))))

(defn data? [loc]
  (loop [ancestor loc unquotes 0]
    (when ancestor
      (let [tag (z/tag ancestor)]
        (cond
          (or (contains? #{:quote :uneval} tag)
              (and (= :list tag)
                   (contains? #{'quote 'clojure.core/quote} (value (z/down ancestor))))) true
          (contains? #{:unquote :unquote-splicing} tag) (recur (z/up ancestor) (inc unquotes))
          (= :syntax-quote tag) (if (pos? unquotes) (recur (z/up ancestor) (dec unquotes)) true)
          :else (recur (z/up ancestor) unquotes))))))

(defn in-ns? [loc]
  (some #(and (= :list (z/tag %)) (= 'ns (value (z/down %))))
        (take-while some? (iterate z/up loc))))

(defn import-locations
  "Every supported core import or alias mentions core or :refer-clojure and an import
   operator in the same top-level form. Keep that whole form for quote and ns context."
  [tree]
  (for [form (n/children tree)
        :when (n/inner? form)
        :let [source (n/string form)]
        :when (and (or (str/includes? source "core") (str/includes? source ":refer-clojure"))
                   (re-find #"\b(?:require|refer|use|alias)\b" source))
        loc (nodes (z/of-node* form))]
    loc))

(defn reference-findings
  "Parse the complete file and validate its imports. Both direct references and
   rename declarations spell the original symbol somewhere in the source."
  [file source original references message]
  (try
    (binding [*read-eval* false]
      (let [tree (parser/parse-string-all source)
            banned (references tree)]
        (if (str/includes? source original)
          (vec (for [loc (nodes (z/of-node* tree))
                     :when (and (= :token (z/tag loc)) (contains? banned (value loc))
                                (not (data? loc)) (not (in-ns? loc)))]
                 (assoc (select-keys (meta (z/node loc)) [:row :col]) :file file :message message)))
          [])))
    (catch Exception error
      [{:file file :row 1 :col 1 :message (str "Cannot lint source: " (ex-message error))}])))
