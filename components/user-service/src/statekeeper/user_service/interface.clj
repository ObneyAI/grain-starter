(ns statekeeper.user-service.interface
  (:require [statekeeper.user-service.core.commands :as commands]
            [statekeeper.user-service.core.event-model]
            [statekeeper.user-service.core.processors]
            [statekeeper.user-service.core.read-models :as reads]
            [statekeeper.user-service.views :as views]))

(def provision! commands/provision!)
(def deactivate! commands/deactivate!)
(def request-link! commands/request-link!)
(defn redeem! [ctx token] (commands/redeem ctx token))
(defn session [ctx token] (reads/session ctx token))
(def logout! commands/logout!)

(def sign-in-page views/sign-in)
(def check-email-page views/check-email)
(def invalid-link-page views/invalid-link)
(def signed-in-page views/signed-in)
