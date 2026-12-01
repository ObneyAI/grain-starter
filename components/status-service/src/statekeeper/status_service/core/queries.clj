(ns statekeeper.status-service.core.queries
  (:require [ai.obney.grain.query-processor.interface :refer [defquery]]))

(defquery :status ping
  {:authorized? (constantly true)
   :grain.event-model/reads #{}}
  "Checks that the application can dispatch a query."
  [_context]
  {:query/result :pong})
