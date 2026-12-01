(ns service-paths
  (:require [clojure.edn :as edn]
            [clojure.string :as str]))

(def top-namespace (:top-namespace (edn/read-string (slurp "workspace.edn"))))

(defn relative-source [component]
  (str "src/" (str/replace (str top-namespace "." component) #"[-.]" {"-" "_" "." "/"}) "/"))

(defn source-root [component]
  (str "components/" component "/" (relative-source component)))
