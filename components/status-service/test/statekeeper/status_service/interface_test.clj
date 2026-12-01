(ns statekeeper.status-service.interface-test
  (:require [ai.obney.grain.query-processor.interface :as query]
            [clojure.test :refer [deftest is]]
            [statekeeper.status-service.interface])
  (:import [java.time OffsetDateTime]))

(deftest ping-through-registry
  (is (= {:query/result :pong}
         (query/process-query {:query {:query/name :status/ping
                                       :query/id (random-uuid)
                                       :query/timestamp (OffsetDateTime/now)}}))))
