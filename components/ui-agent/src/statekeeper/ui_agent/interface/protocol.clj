(ns statekeeper.ui-agent.interface.protocol)

(defprotocol BrowserAdapter
  (page-head [adapter asset-root] "Return the Hiccup that enables the adapter on a Grain page."))
