(ns statekeeper.status-service.core.event-model
  (:require [ai.obney.grain.event-model.interface :refer [defeventmodel]]
            [statekeeper.status-service.interface.schemas :as s]))

(defeventmodel :status
  {:description "In-process query dispatch check."
   :queries {:status/ping {:description "Checks that the application can dispatch a query."
                           :schema s/ping
                           :reads #{}}}})
