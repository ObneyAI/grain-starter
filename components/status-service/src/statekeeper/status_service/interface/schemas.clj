(ns statekeeper.status-service.interface.schemas
  (:require [ai.obney.grain.schema-util.interface :refer [defschemas]]))

(defschemas schemas
  {:status/ping [:map]})
