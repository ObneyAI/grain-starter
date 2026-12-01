(ns statekeeper.web-api.auth-config
  (:require [clojure.string :as str]
            [statekeeper.email.interface :as email]
            [statekeeper.email-mailpit.interface :as mailpit]
            [statekeeper.email-ses.interface :as ses])
  (:import [java.net URI]
           [java.security SecureRandom]
           [java.util Base64]))

(defn- dev-secret []
  (let [key (byte-array 32)]
    (.nextBytes (SecureRandom.) key)
    (.encodeToString (Base64/getEncoder) key)))

(defn- configured-sender [config dev?]
  (let [provider (keyword (or (:email/provider config) (if dev? :mailpit :ses)))
        from (:email/from config)]
    (case provider
      :mailpit (if dev?
                 (mailpit/sender (or from (:email/mailpit-from config)) (:email/mailpit-url config))
                 (throw (ex-info "Mailpit delivery requires the dev environment" {})))
      :ses (when (seq from) (ses/sender from (:email/region config)))
      (throw (ex-info "Unknown email provider" {:provider provider})))))

(defn settings [config]
  (let [dev? (= "dev" (name (:env config)))
        origin (URI. (:auth/public-origin config))
        secret (or (:auth/signing-secret config) (when dev? (dev-secret)))
        sender (if (contains? config :email/sender)
                 (:email/sender config)
                 (configured-sender config dev?))]
    (when-not (and (.getHost origin) (nil? (.getUserInfo origin))
                   (nil? (.getQuery origin)) (nil? (.getFragment origin))
                   (contains? #{"" "/"} (.getPath origin))
                   (or (= "https" (.getScheme origin))
                       (and dev? (= "http" (.getScheme origin))
                            (contains? #{"127.0.0.1" "localhost" "[::1]"} (.getHost origin)))))
      (throw (ex-info "Configure auth/public-origin as the application's HTTPS origin (HTTP loopback is supported in dev)" {})))
    (when-not (and (string? secret) (>= (count secret) 32))
      (throw (ex-info "Configure auth/signing-secret with at least 32 random characters" {})))
    (when (contains? config :email/send!)
      (throw (ex-info "Replace the email/send! callback with an Email implementation at email/sender" {})))
    (when (and (some? sender) (not (email/sender? sender)))
      (throw (ex-info "Configured email/sender must implement the Email protocol" {})))
    (when (and (not dev?) (nil? sender))
      (throw (ex-info "Configure email/from for magic-link delivery" {})))
    {:auth/secret secret :auth/origin (str/replace (str origin) #"/$" "")
     :auth/secure-cookie? (= "https" (.getScheme origin))
     :email/sender sender}))
