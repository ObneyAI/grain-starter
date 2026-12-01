(ns statekeeper.user-service.core.event-model
  (:require [ai.obney.grain.event-model.interface :refer [defeventmodel]]
            [statekeeper.user-service.core.events :as events]
            [statekeeper.user-service.interface.schemas :as s]))

(defeventmodel :user
  {:description "Magic-link authentication for provisioned accounts."
   :commands
   {
    :user/provision {:description "ProvisionAccount" :schema s/address
                  :reads #{:user/accounts} :produces #{:user/provisioned}
                  :grain/allium [{:spec "projects/statekeeper/authentication.allium"
                                  :kind :rule :name "ProvisionAccount"}]}
    :user/deactivate {:description "DeactivateAccount" :schema s/address
                  :reads #{:user/accounts} :produces #{:user/deactivated}
                  :grain/allium [{:spec "projects/statekeeper/authentication.allium"
                                  :kind :rule :name "DeactivateAccount"}]}
    :user/send-magic-link {:description "RequestLink" :schema s/address
                  :reads #{:user/accounts} :produces #{:user/magic-link-sent}
                  :grain/allium [{:spec "projects/statekeeper/authentication.allium"
                                  :kind :rule :name "RequestLink"}]}
    :user/verify-magic-link {:description "VerifyLink" :schema s/verification
                  :reads #{:user/accounts} :produces #{:user/magic-link-verified}
                  :grain/allium [{:spec "projects/statekeeper/authentication.allium"
                                  :kind :rule :name "VerifyLink"}]}
    :user/logout {:description "Logout" :schema [:map]
                  :reads #{:user/accounts} :produces #{:user/logged-out}
                  :grain/allium [{:spec "projects/statekeeper/authentication.allium"
                                  :kind :rule :name "Logout"}]}
   }
   :events
   {
    :user/provisioned {:description "A sign-in account was provisioned." :schema s/identity-fields}
    :user/deactivated {:description "The account was disabled." :schema s/identity-fields}
    :user/magic-link-sent {:description "A sign-in email was requested." :schema s/issued}
    :user/magic-link-verified {:description "A sign-in link was consumed." :schema s/identity-fields}
    :user/logged-out {:description "All current sessions were revoked." :schema s/identity-fields}
   }
   :read-models {:user/accounts {:description "Identity and credential state per account."
                                 :consumes events/types :version 1 :schema s/account}}
   :todo-processors {:user/magic-link-email-todo
                     {:description "Deliver the sign-in email." :subscribes #{:user/magic-link-sent}
                      :reads #{} :produces #{}}}})
