(ns statekeeper.user-service.interface.schemas
  (:require [ai.obney.grain.schema-util.interface :refer [defschemas]]))

(def address [:map [:email-address :string]])
(def identity-fields [:map [:email-address :string] [:user-id :uuid]])
(def issued [:map [:email-address :string] [:user-id :uuid] [:link-id :uuid]
             [:issued-at :int] [:version :int]])
(def verification [:map [:email-address :string] [:user-id :uuid] [:link-id :uuid] [:version :int]])
(def account [:map [:email-address :string] [:user-id :uuid] [:active :boolean]
              [:version :int] [:revision :uuid] [:issued-at {:optional true} :int]
              [:link-id {:optional true} :uuid]])

(defschemas schemas
  {:user/provision address :user/deactivate address :user/send-magic-link address
   :user/verify-magic-link verification :user/logout [:map]})
