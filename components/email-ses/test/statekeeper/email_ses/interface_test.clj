(ns statekeeper.email-ses.interface-test
  (:require [clojure.test :refer [deftest is]]
            [cognitect.aws.client.api :as aws]
            [statekeeper.email.interface :as email]
            [statekeeper.email-ses.interface :as ses]))

(deftest delivers-plain-text-through-ses
  (let [sender (ses/sender "sign-in@example.org" "us-east-1")
        message {:to "user@example.org" :subject "Sign-in link" :text "Open the link."}
        result (atom {:MessageId "accepted"})]
    (with-redefs [aws/client identity
                  aws/invoke (fn [client request]
                               (is (= {:api :sesv2 :region "us-east-1"} client))
                               (is (= {:op :SendEmail
                                       :request {:FromEmailAddress "sign-in@example.org"
                                                 :Destination {:ToAddresses ["user@example.org"]}
                                                 :Content {:Simple {:Subject {:Data "Sign-in link"}
                                                                    :Body {:Text {:Data "Open the link."}}}}}}
                                      request))
                               @result)]
      (email/send! sender message)
      (reset! result {:cognitect.anomalies/category :cognitect.anomalies/unavailable})
      (is (thrown-with-msg? clojure.lang.ExceptionInfo #"SES could not deliver"
                            (email/send! sender message))))))
