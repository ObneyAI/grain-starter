(ns statekeeper.status-service.interface.schemas
  (:require [ai.obney.grain.schema-util.interface :refer [defschemas]]))

(def ping
  [:map {:closed true}
   [:query/name {:optional true} [:= :status/ping]]
   [:query/id {:optional true} :uuid]
   [:query/timestamp {:optional true} :time/offset-date-time]])

(defschemas schemas
  {:status/ping ping})
