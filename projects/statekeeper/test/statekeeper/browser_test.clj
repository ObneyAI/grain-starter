(ns statekeeper.browser-test
  (:require [ai.obney.grain.datastar.ui :as ui]
            [ai.obney.grain.schema-util.interface :refer [defschemas]]
            [clojure.test :refer [deftest is testing]]
            [config.core :as config]
            [integrant.core :as ig]
            [statekeeper.ui-agent.interface :as agent]
            [statekeeper.ui-agent.interface.protocol :as protocol]
            [statekeeper.web-api.core :as app])
  (:import [com.microsoft.playwright BrowserType$LaunchOptions Playwright PlaywrightException]
           [java.util.function Consumer]))

(defschemas schemas
  {::editor [:map [:heading {:optional true} :string]]
   ::dismiss [:map [:draft :string] [:reason :string]]})

(defn- editor [{:keys [query query-registry]}]
  {:datastar/hiccup
   (ui/hiccup
    (ui/with-signals [draft {:init ""}]
      [:main#app
       (agent/dialog
        "draft-editor" (cond-> {:close "Close the draft editor?"}
                         (nil? (:heading query)) (assoc :open :allow))
        [:button#trigger {:on/click {:effect (ui/action "document.getElementById('editor').show()")}}
         "Edit"]
        [:sb-modal#editor
         {:heading (get query :heading "Draft")
          :on/sb-close {:effect (ui/dispatch ::dismiss {:draft draft :reason (ui/evt :detail.reason)})}}
         [:label "Draft"
          [:input#draft {:bind/value draft
                         :on/keydown {:effect (ui/on-keys {"Enter" (ui/refresh ::editor {:heading "Updated"})})}}]]])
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

(defn- with-editor [adapter run]
  (let [context {:query-registry {::editor {:datastar/path "/test/editor"
                                            :authorized? (constantly true) :handler-fn editor}}
                 :command-registry {::dismiss {:authorized? (constantly true) :handler-fn dismiss}}}
        server (ig/init-key ::app/http {:context context :host "127.0.0.1" :port 0
                                        :agent-adapter adapter
                                        :ui-asset-root (:ui/asset-root (config/load-env {}))})]
    (try
      (let [jetty (get-in server [:ai.obney.grain.webserver.core/server :io.pedestal.http/server])
            url (str "http://127.0.0.1:" (.getLocalPort (first (.getConnectors jetty))) "/test/editor")]
        (run url))
      (finally (ig/halt-key! ::app/http server)))))

(deftest grain-rocket-dialog
  (with-editor nil
    (fn [url]
      (with-open [playwright (Playwright/create)]
        (doseq [engine [(.chromium playwright) (.firefox playwright) (.webkit playwright)]]
          (testing (.name engine)
            (with-open [browser (.launch engine)
                        page (.newPage browser)]
              (.addInitScript page "Object.defineProperty(document, 'modelContext', {value: undefined})")
              (is (empty? (exercise-dialog page url)))
              (is (false? (.evaluate page "() => performance.getEntriesByType('resource').some(r => r.name.includes('/ui-sdk-'))"))))))))))

(defn- call-tool [page tool input]
  (.evaluate page
             "async ([name, input]) => {
                const ctx = document.modelContext;
                const tool = (await ctx.getTools()).find(t => t.name === name);
                const value = await ctx.executeTool(tool, input);
                return typeof value === 'string' ? JSON.parse(value) : value;
              }"
             [tool input]))

(defn- exercise-agent [page url]
  (.setDefaultTimeout page 10000)
  (.navigate page url)
  (.waitForFunction page "async () => (await document.modelContext.getTools()).some(t => t.name === 'act')")
  (let [control {"id" "draft-editor"}
        snapshot (call-tool page "snapshot" {})
        query #(call-tool page "query" control)
        act #(call-tool page "act" (assoc control "action" %))]
    (is (= [{"id" "draft-editor" "label" "Edit" "open" false "actions" ["open" "close"]}] snapshot))
    (is (= (first snapshot) (query)))
    (is (thrown? PlaywrightException (act "press")))
    (is (true? (get (act "open") "open")))
    (let [draft (.locator page "#draft")]
      (.fill draft "agent draft")
      (.press draft "Enter")
      (.waitFor (.getByText (.locator page "sb-modal dialog:modal") "Updated"))
      (is (true? (get (query) "open")))
      (is (= ["close"] (get (query) "actions")))
      (is (thrown? PlaywrightException (act "open")))
      (is (= "agent draft" (.inputValue draft)))
      (is (= "draft" (.evaluate page "document.activeElement.id"))))
    (let [questions (atom [])
          accept? (atom false)]
      (.onDialog page (reify Consumer
                        (accept [_ dialog]
                          (swap! questions conj (.message dialog))
                          (if @accept? (.accept dialog) (.dismiss dialog)))))
      (is (thrown? PlaywrightException (act "close")))
      (is (true? (get (query) "open")))
      (is (= "" (.textContent (.locator page "#receipt"))))
      (reset! accept? true)
      (is (false? (get (act "close") "open")))
      (.waitForFunction page "() => document.querySelector('#receipt').textContent === 'api: agent draft'")
      (is (= ["Close the draft editor?" "Close the draft editor?"] @questions)))))

(deftest native-webmcp-dialog
  (with-editor nil
    (fn [url]
      (with-open [playwright (Playwright/create)
                  browser (.launch (.chromium playwright)
                                   (.setArgs (BrowserType$LaunchOptions.)
                                             ["--enable-features=WebMCPTesting"
                                              "--enable-blink-features=WebMCP,WebMCPTesting"]))
                  page (.newPage browser)]
        (exercise-agent page url)))))

(deftest replace-browser-adapter
  (with-editor
    (reify protocol/BrowserAdapter
      (page-head [_ asset-root] [:meta {:name "alternate-adapter" :content asset-root}]))
    (fn [url]
      (let [html (slurp url)]
        (is (.contains html "alternate-adapter"))
        (is (false? (.contains html "/webmcp.js")))))))

(deftest cross-browser-agent-adapter
  (with-editor nil
    (fn [url]
      (with-open [playwright (Playwright/create)]
        (doseq [engine [(.chromium playwright) (.firefox playwright) (.webkit playwright)]]
          (testing (.name engine)
            (with-open [browser (.launch engine)
                        page (.newPage browser)]
              (.addInitScript page
                              "const registry = new Map();
                               Object.defineProperty(document, 'modelContext', {value: {
                                 async registerTool(tool, {signal}) {
                                   registry.set(tool.name, tool);
                                   signal.addEventListener('abort', () => registry.delete(tool.name));
                                 },
                                 async getTools() { return Array.from(registry.values()); },
                                 async executeTool(tool, input) { return tool.execute(input); }
                               }});")
              (exercise-agent page url))))))))
