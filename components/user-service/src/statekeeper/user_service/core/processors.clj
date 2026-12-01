(ns statekeeper.user-service.core.processors
  (:require [ai.obney.grain.todo-processor-v2.interface :refer [defprocessor]]
            [statekeeper.user-service.core.logic :as logic]))

(defprocessor :user magic-link-email-todo
  {:topics #{:user/magic-link-sent} :grain.event-model/reads #{} :grain.event-model/produces #{}}
  "Deliver the expiring sign-in link to the registered mailbox."
  [{:keys [event] :as ctx}]
  {:result/effect #(logic/delivery ctx event) :result/checkpoint :after})
