(ns statekeeper.user-service.core.commands
  (:require [ai.obney.grain.command-processor-v2.interface :as cp :refer [defcommand]]
            [ai.obney.grain.time.interface :as time]
            [statekeeper.jwt.interface :as jwt]
            [statekeeper.user-service.core.logic :as logic]
            [statekeeper.user-service.core.read-models :as reads]))

(defcommand :user provision
  {:authorized? (constantly false) :grain.event-model/reads #{:user/accounts}
   :grain.event-model/produces #{:user/provisioned}}
  "Provision a mailbox from trusted application code."
  [{:keys [command] :as ctx}]
  (if-let [address (logic/normalize (:email-address command))]
    (if (reads/account ctx address)
      {:cognitect.anomalies/category :cognitect.anomalies/conflict}
      (logic/transition nil :user/provisioned {:user-id (random-uuid) :email-address address}))
    {:cognitect.anomalies/category :cognitect.anomalies/incorrect}))

(defcommand :user deactivate
  {:authorized? (constantly false) :grain.event-model/reads #{:user/accounts}
   :grain.event-model/produces #{:user/deactivated}}
  "Disable an account and its credentials."
  [{:keys [command] :as ctx}]
  (let [user (reads/account ctx (:email-address command))]
    (when (:active user)
      (logic/transition user :user/deactivated (select-keys user [:user-id :email-address])))))

(defcommand :user send-magic-link
  {:authorized? (constantly false) :grain.event-model/reads #{:user/accounts}
   :grain.event-model/produces #{:user/magic-link-sent}}
  "Queue a sign-in link for an active account."
  [{:keys [command] :as ctx}]
  (let [user (reads/account ctx (:email-address command))
        now (logic/now)]
    (if (and (:active user) (>= (- now (get user :issued-at 0)) 60))
      (logic/transition user :user/magic-link-sent
                        (assoc (select-keys user [:user-id :email-address :version])
                               :link-id (random-uuid) :issued-at now))
      {})))

(defcommand :user verify-magic-link
  {:authorized? (constantly false) :grain.event-model/reads #{:user/accounts}
   :grain.event-model/produces #{:user/magic-link-verified}}
  "Consume the current signed link exactly once."
  [{:keys [command] :as ctx}]
  (let [user (reads/account ctx (:email-address command))]
    (if (and (:active user) (= (:version command) (:version user))
             (= (:user-id command) (:user-id user))
             (= (:link-id command) (:link-id user))
             (< (logic/now) (+ 1800 (:issued-at user))))
      (assoc (logic/transition user :user/magic-link-verified
                               (select-keys user [:user-id :email-address]))
             :command/result user)
      {:cognitect.anomalies/category :cognitect.anomalies/incorrect})))

(defcommand :user logout
  {:authorized? (constantly false) :grain.event-model/reads #{:user/accounts}
   :grain.event-model/produces #{:user/logged-out}}
  "Invalidate the current generation of sessions and pending links."
  [{:keys [auth-claims] :as ctx}]
  (let [user (reads/account ctx (:email auth-claims))]
    (if (and (:active user) (= (:token-version auth-claims) (:version user)))
      (logic/transition user :user/logged-out (select-keys user [:user-id :email-address]))
      {})))

(defn invoke [ctx op payload]
  (cp/process-command (assoc ctx :command (assoc payload :command/name op :command/id (random-uuid)
                                                 :command/timestamp (time/now)))))

(defn redeem [ctx token]
  (when-let [claims (jwt/claims (:auth/secret ctx) "magic-link" (:tenant-id ctx) token)]
    (when-let [link-id (parse-uuid (str (:link-id claims)))]
      (let [result (invoke ctx :user/verify-magic-link {:email-address (:email claims)
                                                        :user-id (parse-uuid (str (:user-id claims)))
                                                       :link-id link-id :version (:version claims)})]
        (when-let [user (:command/result result)]
          (logic/signed-token ctx "session" user {} (+ (logic/now) 86400)))))))

(defn provision! [ctx email] (invoke ctx :user/provision {:email-address email}))

(defn deactivate! [ctx email] (invoke ctx :user/deactivate {:email-address email}))

(defn request-link! [ctx email]
  (if-let [address (logic/normalize email)]
    (invoke ctx :user/send-magic-link {:email-address address})
    {}))

(defn logout! [ctx] (invoke ctx :user/logout {}))
