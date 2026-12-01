(ns statekeeper.user-service.core.events
  (:require [ai.obney.grain.event-store-v3.interface :refer [defevent]]
            [statekeeper.user-service.interface.schemas :as s]))

(defevent :user/provisioned "A sign-in account was provisioned." {:schema s/identity-fields})
(defevent :user/deactivated "The account was disabled." {:schema s/identity-fields})
(defevent :user/magic-link-sent "A sign-in email was requested." {:schema s/issued})
(defevent :user/magic-link-verified "A sign-in link was consumed." {:schema s/identity-fields})
(defevent :user/logged-out "All current sessions were revoked." {:schema s/identity-fields})

(def types #{:user/provisioned :user/deactivated :user/magic-link-sent
             :user/magic-link-verified :user/logged-out})
