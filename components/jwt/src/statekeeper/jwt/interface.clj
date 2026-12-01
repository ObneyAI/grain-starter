(ns statekeeper.jwt.interface
  (:require [buddy.sign.jwt :as jwt])
  (:import [java.time Instant]))

(defn sign [secret purpose claims expiration]
  (jwt/sign (assoc claims :purpose purpose :exp expiration) secret {:alg :hs256}))

(defn claims [secret purpose tenant-id token]
  (when (and (string? token) (<= 1 (count token) 4096))
    (try
      (let [payload (jwt/unsign token secret {:alg :hs256})]
        (when (and (= purpose (:purpose payload))
                   (= (str tenant-id) (:tenant-id payload))
                   (integer? (:exp payload))
                   (< (.getEpochSecond (Instant/now)) (:exp payload)))
          payload))
      (catch clojure.lang.ExceptionInfo _ nil)
      (catch IllegalArgumentException _ nil))))
