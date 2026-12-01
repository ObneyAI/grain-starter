(ns statekeeper.email-mailpit.interface
  (:require [clojure.data.json :as json]
            [statekeeper.email.interface.protocol :as email])
  (:import [java.net URI]
           [java.net.http HttpClient HttpRequest HttpRequest$BodyPublishers HttpResponse$BodyHandlers]
           [java.time Duration]))

(defn sender [from url]
  (let [endpoint (.resolve (URI/create url) "/api/v1/send")
        client (HttpClient/newHttpClient)]
    (reify email/Email
      (send! [_ {:keys [to subject text]}]
        (let [body (json/write-str {:From {:Email from} :To [{:Email to}] :Subject subject :Text text})
              request (-> (HttpRequest/newBuilder endpoint)
                          (.timeout (Duration/ofSeconds 5))
                          (.header "Content-Type" "application/json")
                          (.POST (HttpRequest$BodyPublishers/ofString body))
                          (.build))
              response (.send client request (HttpResponse$BodyHandlers/discarding))
              status (.statusCode response)]
          (when-not (<= 200 status 299)
            (throw (ex-info "Mailpit rejected the message" {:status status}))))))))
