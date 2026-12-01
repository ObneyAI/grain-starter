(ns statekeeper.user-service.core.read-models
  (:require [ai.obney.grain.read-model-processor-v2.interface :as rmp]
            [statekeeper.jwt.interface :as jwt]
            [statekeeper.user-service.core.events :as events]
            [statekeeper.user-service.core.logic :as logic]
            [statekeeper.user-service.interface.schemas :as s]))

(rmp/defreadmodel :user accounts
  {:version 1 :key :email-address :events events/types :state-schema s/account}
  "Current identity, session generation and pending link per registered email."
  [state event] (logic/account-state state event))

(defn account [ctx email]
  (when-let [address (logic/normalize email)]
    (rmp/value ctx :user/accounts address)))

(defn session [ctx token]
  (when-let [claims (jwt/claims (:auth/secret ctx) "session" (:tenant-id ctx) token)]
    (let [user (account ctx (:email claims))]
      (when (and (:active user) (= (:user-id claims) (str (:user-id user)))
                 (= (:version claims) (:version user)))
        {:user-id (:user-id user) :email (:email-address user)
         :tenant-id (:tenant-id ctx) :token-version (:version user)}))))
