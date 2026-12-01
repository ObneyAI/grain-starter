(ns statekeeper.email-ses.interface
  (:require [cognitect.aws.client.api :as aws]
            [statekeeper.email.interface.protocol :as email]))

(defn sender
  "Build a text email sender using the AWS default credential chain."
  [from region]
  (let [client (delay (aws/client (cond-> {:api :sesv2} region (assoc :region region))))]
    (reify email/Email
      (send! [_ {:keys [to subject text]}]
        (let [result (aws/invoke @client
                                 {:op :SendEmail
                                  :request {:FromEmailAddress from
                                            :Destination {:ToAddresses [to]}
                                            :Content {:Simple {:Subject {:Data subject}
                                                               :Body {:Text {:Data text}}}}}})]
          (when (:cognitect.anomalies/category result)
            (throw (ex-info "SES could not deliver the message"
                            {:category (:cognitect.anomalies/category result)}))))))))
