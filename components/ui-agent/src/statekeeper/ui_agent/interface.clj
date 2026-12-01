(ns statekeeper.ui-agent.interface
  (:require [clojure.string :as str]
            [statekeeper.ui-agent.interface.protocol :as protocol]))

(defn page-head [adapter asset-root]
  (protocol/page-head adapter asset-root))

(defn dialog
  "Declare a stable control ID and its agent actions around a trigger button and sb-modal.
   Each action (:open or :close) takes :allow or a nonblank human confirmation prompt."
  [id actions trigger modal]
  (when-not (and (string? id) (re-matches #"[A-Za-z][A-Za-z0-9_-]*" id)
                 (map? actions) (seq actions))
    (throw (ex-info "An agent dialog needs a stable HTML ID and declared actions" {:id id})))
  (let [attrs (reduce-kv (fn [attrs action policy]
                           (when-not (and (#{:open :close} action)
                                          (or (= :allow policy)
                                              (and (string? policy) (not (str/blank? policy)))))
                             (throw (ex-info "Invalid dialog action or confirmation policy" {:action action})))
                           (assoc attrs (keyword (str "data-sk-" (name action)))
                                  (if (= :allow policy) "" policy)))
                         {:id id} actions)]
    [:sk-agent-dialog attrs trigger modal]))
