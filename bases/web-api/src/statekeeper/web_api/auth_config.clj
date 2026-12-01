(ns statekeeper.web-api.auth-config
  (:require [clojure.string :as str]
            [statekeeper.email-ses.interface :as mail])
  (:import [java.net URI]
           [java.security SecureRandom]
           [java.util Base64]))

(defn- dev-secret []
  (let [key (byte-array 32)]
    (.nextBytes (SecureRandom.) key)
    (.encodeToString (Base64/getEncoder) key)))

(defn settings [config]
  (let [dev? (= "dev" (name (:env config)))
        origin (URI. (:auth/public-origin config))
        secret (or (:auth/signing-secret config) (when dev? (dev-secret)))
        from (:email/from config)
        send! (or (:email/send! config)
                  (when (seq from) (mail/sender from (:email/region config))))]
    (when-not (and (.getHost origin) (nil? (.getUserInfo origin))
                   (nil? (.getQuery origin)) (nil? (.getFragment origin))
                   (contains? #{"" "/"} (.getPath origin))
                   (or (= "https" (.getScheme origin))
                       (and dev? (= "http" (.getScheme origin))
                            (contains? #{"127.0.0.1" "localhost" "[::1]"} (.getHost origin)))))
      (throw (ex-info "Configure auth/public-origin as the application's HTTPS origin (HTTP loopback is supported in dev)" {})))
    (when-not (and (string? secret) (>= (count secret) 32))
      (throw (ex-info "Configure auth/signing-secret with at least 32 random characters" {})))
    (when (and (not dev?) (nil? send!))
      (throw (ex-info "Configure email/from for magic-link delivery" {})))
    {:auth/secret secret :auth/origin (str/replace (str origin) #"/$" "")
     :auth/secure-cookie? (= "https" (.getScheme origin))
     :email/send! send!}))
