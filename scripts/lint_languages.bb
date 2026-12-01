#!/usr/bin/env bb
(ns lint-languages
  (:require [babashka.fs :as fs]
            [babashka.process :as process]
            [clojure.java.io :as io]
            [clojure.string :as str]))

(defn forbidden-path? [path]
  (re-find #"(?i)(?:\.(?:py|pyw|pyi|pyc|pyo|pyz|ipynb|rb|rbw|gemspec|rake|ru|erb|gem)|(?:^|/)(?:Gemfile(?:\.lock)?|gems\.rb|gems\.locked|Rakefile|config\.ru|\.ruby-version|\.ruby-gemset|pyproject\.toml|Pipfile(?:\.lock)?|poetry\.lock|uv\.lock))$" path))

(defn forbidden-script? [path]
  (when (and (not (fs/sym-link? path)) (fs/regular-file? path))
    (with-open [input (io/input-stream path)]
      (when (and (= 35 (.read input)) (= 33 (.read input)))
        (let [line (first (str/split-lines (String. (.readNBytes input 512) "UTF-8")))]
          (re-find #"(?i)(?:^|[/\s])(?:python|pypy|ruby|jruby|truffleruby)[0-9.]*(?:\s|$)" (or line "")))))))

(let [paths (if-let [manifest (first *command-line-args*)]
              (slurp manifest)
              (:out (process/shell {:out :string} "git" "ls-files" "--cached" "--others"
                                   "--exclude-standard" "-z")))
      violations (->> (str/split paths #"\u0000")
                      (filter #(or (fs/sym-link? %) (fs/exists? %)))
                      (filter #(or (forbidden-path? %) (forbidden-script? %))))]
  (doseq [path violations] (println (str path ": Python and Ruby are banned in this project.")))
  (System/exit (if (seq violations) 1 0)))
