(ns statekeeper.ui-agent-sdk.interface
  (:require [statekeeper.ui-agent.interface.protocol :as protocol]))

(def adapter
  (reify protocol/BrowserAdapter
    (page-head [_ asset-root]
      [:script {:type "module" :src (str asset-root "/webmcp.js")}])))
