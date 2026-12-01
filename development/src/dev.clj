(ns dev
  (:require [ai.obney.grain.query-processor.interface :as query]
            [statekeeper.status-service.interface])
  (:import [java.time OffsetDateTime]))

(defn ping []
  (query/process-query {:query {:query/name :status/ping
                                :query/id (random-uuid)
                                :query/timestamp (OffsetDateTime/now)}}))
