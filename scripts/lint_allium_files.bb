#!/usr/bin/env bb
(ns lint-allium-files
  (:require [babashka.fs :as fs]
            [babashka.process :as process]
            [clojure.string :as str]))

(def canonical "statekeeper.allium")

(let [manifest (first *command-line-args*)
      paths (if manifest
              (slurp manifest)
              (:out (process/shell {:out :string} "git" "ls-files" "--cached" "--others" "-z"
                                   "--" ":(icase,glob)**/*.allium")))
      specs (into (sorted-set)
                  (comp (filter #(str/ends-with? (str/lower-case %) ".allium"))
                        (filter #(or (fs/regular-file? %) (fs/sym-link? %))))
                  (str/split paths #"\u0000"))]
  (when-not (and (= specs #{canonical}) (not (fs/sym-link? canonical)))
    (binding [*out* *err*]
      (println "Keep exactly one regular Allium file at the repository root:" canonical)
      (println "Found:" (if (seq specs) (str/join ", " specs) "(none)")))
    (System/exit 1)))
