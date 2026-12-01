(ns statekeeper.web-api.core-test
  (:require [ai.obney.grain.code-agent-tools.interface :as tools]
            [ai.obney.grain.control-plane.interface :as control]
            [ai.obney.grain.event-store-v3.interface :as events]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is]]
            [config.core :as config]
            [cognitect.transit :as transit]
            [statekeeper.web-api.core :as app])
  (:import [java.io ByteArrayInputStream ByteArrayOutputStream]
           [java.net URI]
           [java.net.http HttpClient HttpRequest HttpRequest$BodyPublishers HttpResponse$BodyHandlers]
           [java.nio.file Files]
           [java.nio.file.attribute FileAttribute]
           [java.time Duration]))

(defn- transit-body [value]
  (let [out (ByteArrayOutputStream.)]
    (transit/write (transit/writer out :json) value)
    (.toByteArray out)))

(defn- post-query [port]
  (let [request (-> (HttpRequest/newBuilder (URI/create (str "http://127.0.0.1:" port "/query")))
                    (.timeout (Duration/ofSeconds 5))
                    (.header "Content-Type" "application/transit+json")
                    (.POST (HttpRequest$BodyPublishers/ofByteArray
                            (transit-body {:query {:query/name :status/ping}})))
                    .build)
        response (.send (HttpClient/newHttpClient) request (HttpResponse$BodyHandlers/ofByteArray))]
    [(.statusCode response)
     (transit/read (transit/reader (ByteArrayInputStream. (.body response)) :json))]))

(deftest application-lifecycle
  (let [dir (.toFile (Files/createTempDirectory "statekeeper-test-" (make-array FileAttribute 0)))
        opts (config/load-env {:webserver/http-port 0 :webserver/http-host "127.0.0.1"
                               :env "dev" :nrepl-port nil
                               :event-store-conn/type :sqlite
                               :event-store-conn/database-file (str (io/file dir "events.sqlite"))})]
    (try
      (let [system (app/start opts)
            context (::app/context system)
            jetty (get-in system [::app/http :ai.obney.grain.webserver.core/server :io.pedestal.http/server])
            cache-dir (io/file (get-in context [:cache :config :storage-dir]))
            heartbeat (try
                        (is (= [200 :pong] (post-query (.getLocalPort (first (.getConnectors jetty))))))
                        (is (= {:query/result :pong} (tools/invoke-query {:query/name :status/ping})))
                        (->> (events/read (:event-store context) {:tenant-id control/control-plane-tenant-id})
                             (into [] (take 1)) first :event/id)
                        (finally (app/stop system)))]
        (is (.isStopped jetty))
        (is (false? (.exists cache-dir)))
        (is (some? heartbeat))
        (let [restarted (app/start opts)]
          (try
            (is (= heartbeat
                   (->> (events/read (get-in restarted [::app/context :event-store])
                                     {:tenant-id control/control-plane-tenant-id})
                        (into [] (take 1)) first :event/id)))
            (finally (app/stop restarted)))))
      (finally (doseq [file (reverse (file-seq dir))] (io/delete-file file))))))
