(ns statekeeper.user-service.interface.schemas
  (:require [ai.obney.grain.schema-util.interface :refer [defschemas]]))

(def email-address
  "WHATWG HTML email syntax. The length bound applies to the address between
   optional whitespace, consistent with String.strip during normalization.
   https://html.spec.whatwg.org/multipage/input.html#valid-e-mail-address"
  [:and :string
   [:re {:error/message "Use 1 to 254 characters for the email address."}
    #"\A\p{javaWhitespace}*+\P{javaWhitespace}{1,254}\p{javaWhitespace}*+\z"]
   [:re {:error/message "Enter a valid email address."}
    (str #"\A\p{javaWhitespace}*+"
         #"[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*"
         #"\p{javaWhitespace}*+\z")]])

(def address [:map [:email-address :user/email-address]])
(def identity-fields
  "Stored event payload. Historical events may carry addresses accepted before syntax validation."
  [:map [:email-address :string] [:user-id :uuid]])
(def issued [:map [:email-address :string] [:user-id :uuid] [:link-id :uuid]
             [:issued-at :int] [:version :int]])
(def verification [:map [:email-address :user/email-address] [:user-id :uuid] [:link-id :uuid] [:version :int]])
(def account [:map [:email-address :string] [:user-id :uuid] [:active :boolean]
              [:version :int] [:revision :uuid] [:issued-at {:optional true} :int]
              [:link-id {:optional true} :uuid]])

(def logout
  [:map {:closed true}
   [:command/name {:optional true} [:= :user/logout]]
   [:command/id {:optional true} :uuid]
   [:command/timestamp {:optional true} :time/offset-date-time]])

(defschemas schemas
  {:user/email-address email-address
   :user/provision address :user/deactivate address :user/send-magic-link address
   :user/verify-magic-link verification :user/logout logout})
