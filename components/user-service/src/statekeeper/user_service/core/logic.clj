(ns statekeeper.user-service.core.logic
  (:require [ai.obney.grain.event-store-v3.interface :as es]
            [statekeeper.jwt.interface :as jwt]
            [statekeeper.user-service.core.events :as events])
  (:import java.nio.charset.StandardCharsets java.time.Instant java.util.Locale java.util.UUID))

(defn now [] (.getEpochSecond (Instant/now)))

(def ^:private email-pattern
  "WHATWG HTML single email address syntax (https://html.spec.whatwg.org/multipage/input.html#valid-e-mail-address)."
  #"[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*")

(defn normalize [address]
  (when (string? address)
    (let [email (.strip ^String address)]
      (when (and (<= (count email) 254) (re-matches email-pattern email))
        (.toLowerCase email Locale/ROOT)))))

(defn account-state [state event]
  (assoc
   (case (:event/type event)
     :user/provisioned (assoc (select-keys event [:user-id :email-address]) :active true :version 0)
     :user/deactivated (assoc state :active false)
     :user/magic-link-sent (merge state (select-keys event [:link-id :issued-at]))
     :user/magic-link-verified (dissoc state :link-id)
     :user/logged-out (-> state (update :version inc) (dissoc :link-id)))
   :revision (:event/id event)))

(defn transition [state type body]
  (let [{:keys [user-id email-address]} body
        address-tag [:email (UUID/nameUUIDFromBytes (.getBytes ^String email-address StandardCharsets/UTF_8))]]
    {:command-result/events [(es/->event {:type type :tags #{[:user user-id] address-tag} :body body})]
     :command-result/cas {:types events/types :tags #{address-tag} :reverse? true :limit 1
                          :predicate-fn (fn [history]
                                          (= (:revision state)
                                             (reduce (fn [_ e] (reduced (:event/id e))) nil history)))}}))

(defn signed-token [ctx purpose account extra expiry]
  (jwt/sign (:auth/secret ctx) purpose
            (merge {:tenant-id (str (:tenant-id ctx)) :user-id (str (:user-id account))
                    :email (:email-address account) :version (:version account)} extra)
            expiry))

(defn delivery [ctx event]
  (let [expires (+ (:issued-at event) 1800)]
    (when-let [address (and (< (now) expires) (normalize (:email-address event)))]
      (let [token (signed-token ctx "magic-link" event {:link-id (str (:link-id event))} expires)]
        ((:email/send! ctx)
         {:to address :subject "Your Statekeeper sign-in link"
          :text (str "Sign in to Statekeeper within 30 minutes:\n\n"
                     (:auth/origin ctx) "/auth/verify?jwt=" token)})))))
