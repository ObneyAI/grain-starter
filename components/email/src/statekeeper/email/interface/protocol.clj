(ns statekeeper.email.interface.protocol)

(defprotocol Email
  (send! [sender message]
    "Deliver one plain-text message with string values for :to, :subject and :text. Throw on failure."))
