(ns statekeeper.user-service.email-test
  (:require [clojure.test :refer [deftest is testing]]
            [statekeeper.user-service.core.logic :as logic]
            [statekeeper.user-service.interface :as users]))

(deftest account-address-syntax
  (let [label (apply str (repeat 63 "a"))
        domain (str label "." label "." label)
        at-limit (str (apply str (repeat 62 "a")) "@" domain)]
    (testing "HTML email syntax with Statekeeper's canonicalization and length limit"
      (doseq [[input canonical] [["  O'Neil+Tag@Sub-Domain.Example " "o'neil+tag@sub-domain.example"]
                                 ["user@localhost" "user@localhost"]
                                 [(str "x@" label) (str "x@" label)]
                                 [at-limit at-limit]]]
        (is (= canonical (logic/normalize input)) input)))
    (testing "invalid syntax, oversize inputs and non-ASCII input before case folding"
      (doseq [input [nil "" "a@@example.org" "a b@example.org" "a@b..org" "a@example.org."
                     "a@bad_host" "a@-example.org" "a@example-.org" "a@b,c@d" "K@example.org"
                     "a\u0000@example.org" (str "a@" label "b") (str "x" at-limit)]]
        (is (nil? (logic/normalize input)) (pr-str input))))))

(deftest invalid-address-cannot-provision-or-receive-mail
  (let [invalid "user@bad_domain.example"]
    (is (= :cognitect.anomalies/incorrect
           (:cognitect.anomalies/category (users/provision! {} invalid))))
    (is (= {} (users/request-link! {} invalid)))
    (testing "a pending delivery recorded under older validation"
      (let [sent (atom [])]
        (logic/delivery {:email/send! #(swap! sent conj %)}
                        {:issued-at (logic/now) :email-address invalid})
        (is (empty? @sent))))))
