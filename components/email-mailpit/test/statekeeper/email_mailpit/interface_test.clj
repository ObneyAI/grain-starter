(ns statekeeper.email-mailpit.interface-test
  (:require [clojure.data.json :as json]
            [clojure.test :refer [deftest is]]
            [statekeeper.email.interface :as email]
            [statekeeper.email-mailpit.interface :as mailpit])
  (:import [com.sun.net.httpserver HttpHandler HttpServer]
           [java.net InetSocketAddress]))

(deftest captures-plain-text-and-reports-delivery-failure
  (let [server (HttpServer/create (InetSocketAddress. "127.0.0.1" 0) 0)
        request (atom nil)
        status (atom 200)
        sender (mailpit/sender "sign-in@statekeeper.test"
                               (str "http://127.0.0.1:" (.getPort (.getAddress server))))
        message {:to "reader@example.test" :subject "Sign in" :text "Line 1\nLine 2"}]
    (.createContext server "/api/v1/send"
                    (reify HttpHandler
                      (handle [_ exchange]
                        (with-open [exchange exchange]
                          (reset! request [(.getRequestMethod exchange)
                                           (.getFirst (.getRequestHeaders exchange) "Content-Type")
                                           (json/read-str (slurp (.getRequestBody exchange))
                                                          :key-fn keyword)])
                          (.sendResponseHeaders exchange @status -1)))))
    (.start server)
    (try
      (email/send! sender message)
      (is (= ["POST" "application/json"
              {:From {:Email "sign-in@statekeeper.test"} :To [{:Email "reader@example.test"}]
               :Subject "Sign in" :Text "Line 1\nLine 2"}]
             @request))
      (reset! status 503)
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"Mailpit rejected"
                            (email/send! sender message)))
      (finally (.stop server 0)))))
