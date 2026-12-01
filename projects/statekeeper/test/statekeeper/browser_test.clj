(ns statekeeper.browser-test
  (:require [ai.obney.grain.datastar.ui :as ui]
            [ai.obney.grain.schema-util.interface :refer [defschemas]]
            [clojure.test :refer [deftest is testing]]
            [config.core :as config]
            [integrant.core :as ig]
            [statekeeper.web-api.core :as app])
  (:import [com.microsoft.playwright Playwright]
           [java.util.function Consumer]))

(defschemas schemas
  {::editor [:map [:heading {:optional true} :string]]
   ::dismiss [:map [:draft :string] [:reason :string]]})

(defn- editor [{:keys [query query-registry]}]
  {:datastar/hiccup
   (ui/hiccup
    (ui/with-signals [draft {:init ""}]
      [:main#app
       [:button#trigger {:on/click {:effect (ui/action "document.getElementById('editor').show()")}}
        "Edit"]
       [:sb-modal#editor
        {:heading (get query :heading "Draft")
         :on/sb-close {:effect (ui/dispatch ::dismiss {:draft draft :reason (ui/evt :detail.reason)})}}
        [:label "Draft"
         [:input#draft {:bind/value draft
                        :on/keydown {:effect (ui/on-keys {"Enter" (ui/refresh ::editor {:heading "Updated"})})}}]]]
       [:output#preview {:bind/text draft}]
       [:output#receipt {:data-text "$receipt"}]])
    {:query-registry query-registry})})

(defn- dismiss [{:keys [command]}]
  {:datastar/signals {:receipt (str (:reason command) ": " (:draft command))}})

(defn- exercise-dialog [page url]
  (let [errors (atom [])]
    (.onPageError page (reify Consumer (accept [_ message] (swap! errors conj message))))
    (.setDefaultTimeout page 10000)
    (.navigate page url)
    (.waitForFunction page "() => !!customElements.get('sb-modal') && !!document.querySelector('#trigger')")
    (.press (.locator page "#trigger") "Enter")
    (.waitFor (.locator page "sb-modal dialog:modal"))
    (let [draft (.locator page "#draft")]
      (.fill draft "work in progress")
      (.waitForFunction page "() => document.querySelector('#preview').textContent === 'work in progress'")
      (.press draft "Enter")
      (.waitFor (.getByText (.locator page "sb-modal dialog:modal") "Updated"))
      (is (= "work in progress" (.inputValue draft)))
      (is (= "draft" (.evaluate page "document.activeElement.id")))
      (.press draft "Escape"))
    (.waitForFunction page "() => document.querySelector('#receipt').textContent === 'escape: work in progress'")
    (is (= "trigger" (.evaluate page "document.activeElement.id")))
    (is (false? (.evaluate page "document.querySelector('#editor').isOpen")))
    @errors))

(deftest grain-rocket-dialog
  (let [context {:query-registry {::editor {:datastar/path "/test/editor"
                                            :authorized? (constantly true) :handler-fn editor}}
                 :command-registry {::dismiss {:authorized? (constantly true) :handler-fn dismiss}}}
        server (ig/init-key ::app/http {:context context :host "127.0.0.1" :port 0
                                        :ui-asset-root (:ui/asset-root (config/load-env {}))})]
    (try
      (let [jetty (get-in server [:ai.obney.grain.webserver.core/server :io.pedestal.http/server])
            url (str "http://127.0.0.1:" (.getLocalPort (first (.getConnectors jetty))) "/test/editor")]
        (with-open [playwright (Playwright/create)]
          (doseq [engine [(.chromium playwright) (.firefox playwright) (.webkit playwright)]]
            (testing (.name engine)
              (with-open [browser (.launch engine)
                          page (.newPage browser)]
                (is (empty? (exercise-dialog page url))))))))
      (finally (ig/halt-key! ::app/http server)))))
