(ns statekeeper.user-service.email-test
  (:require [clojure.test :refer [deftest is testing]]
            [malli.core :as m]
            [statekeeper.email.interface.protocol :as email]
            [statekeeper.user-service.core.logic :as logic]
            [statekeeper.user-service.interface :as users]
            [statekeeper.user-service.interface.schemas :as schemas]))

(deftest account-address-syntax
  (let [label (apply str (repeat 63 "a"))
        domain (str label "." label "." label)
        at-limit (str (apply str (repeat 62 "a")) "@" domain)]
    (testing "HTML email syntax with Statekeeper's canonicalization and length limit"
      (doseq [[input canonical] [["  O'Neil+Tag@Sub-Domain.Example " "o'neil+tag@sub-domain.example"]
                                 ["user@localhost" "user@localhost"]
                                 [(str "x@" label) (str "x@" label)]
                                 [at-limit at-limit]]]
        (is (m/validate :user/email-address input) input)
        (is (= canonical (logic/normalize input)) input)))
    (testing "invalid syntax, oversize inputs and non-ASCII input before case folding"
      (doseq [input [nil "" "a@@example.org" "a b@example.org" "a@b..org" "a@example.org."
                     "a@bad_host" "a@-example.org" "a@example-.org" "a@b,c@d" "K@example.org"
                     "a\u0000@example.org" (str "a@" label "b") (str "x" at-limit)]]
        (is (false? (m/validate :user/email-address input)) (pr-str input))
        (is (nil? (logic/normalize input)) (pr-str input))))))

(deftest invalid-address-cannot-provision-or-receive-mail
  (let [invalid "user@bad_domain.example"]
    (is (= :cognitect.anomalies/incorrect
           (:cognitect.anomalies/category (users/provision! {} invalid))))
    (is (= {} (users/request-link! {} invalid)))
    (testing "a pending delivery recorded under older validation"
      (let [sent (atom [])]
        (logic/delivery {:email/sender (reify email/Email
                                       (send! [_ message] (swap! sent conj message)))}
                        {:issued-at (logic/now) :email-address invalid})
        (is (empty? @sent))))))

(deftest registered-command-email-schemas
  (doseq [op [:user/provision :user/deactivate :user/send-magic-link :user/verify-magic-link]]
    (testing (str op)
      (let [payload (if (= op :user/verify-magic-link)
                      {:user-id (random-uuid) :link-id (random-uuid) :version 0}
                      {})]
        (is (m/validate op (assoc payload :email-address " User+Tag@Example.org ")))
        (is (false? (m/validate op (assoc payload :email-address "user@bad_domain.example"))))))))

(deftest replay-previously-accepted-account-address
  (let [payload {:user-id (random-uuid) :email-address "user@bad_domain.example"}
        event (assoc payload :event/type :user/provisioned :event/id (random-uuid))
        state (logic/account-state nil event)]
    (is (m/validate schemas/identity-fields payload))
    (is (m/validate schemas/account state))
    (is (= (:email-address payload) (:email-address state)))))
