(ns statekeeper.email.interface
  (:require [statekeeper.email.interface.protocol :as protocol]))

(defn sender? [value]
  (satisfies? protocol/Email value))

(defn send! [sender message]
  (protocol/send! sender message))
