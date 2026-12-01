# Statekeeper

A minimal Clojure Polylith workspace on Grain v2. The web-api base serves the status service over HTTP. The service registers the `:status/ping` query, its Malli input schema and its Event Model. The same query can also run in-process.

## Start here

Use Git, a JDK (21 recommended), the Clojure CLI and Babashka. The first Clojure run fetches the pinned Grain packages. From the workspace root, run the following commands.

```sh
./scripts/install-hooks.sh
./scripts/lint.sh
clojure -M:poly check
clojure -M:poly test :all
clojure -M:dev -e "(require 'dev) (println (dev/ping))"
```

The last command prints `#:query{:result :pong}`. Install the hook once per clone. It checks the Git index, including partially staged files. Run `./scripts/lint.sh` to check the working tree. For interactive development, `clojure -M:dev:nrepl --port 7888` starts a local nREPL. Require the service interface before inspecting its registered declarations.

## Run the web API

From the workspace root:

```sh
(cd projects/statekeeper && clojure -M:run)
```

The service listens on loopback port 8080 by default. `curl -fsS http://127.0.0.1:8080/healthcheck` returns `OK`. To dispatch the registered query through Grain's HTTP adapter:

```sh
curl -fsS -H 'Content-Type: application/transit+json' \
  --data '["^ ","~:query",["^ ","~:query/name","~:status/ping"]]' \
  http://127.0.0.1:8080/query
```

The base validates the Event Model at startup and wires the event store, a fresh LMDB projection cache, pub/sub, event tailer, tenant context, control plane and periodic tasks before opening HTTP. It mounts Grain command, query and Datastar routes. Ctrl-C stops the runtime. SQLite retains events in `storage/events.sqlite` relative to the launch directory.

**Configuration.** Yogthos/config reads the packaged [defaults](bases/web-api/resources/config.edn). Use `CONFIG=/absolute/path/settings.edn` for an EDN overlay or override individual keys, e.g. `WEBSERVER__HTTP_PORT=8090`, `EVENT_STORE_CONN__DATABASE_FILE=/tmp/statekeeper.sqlite` or `CACHE_MAP_SIZE_MB=128`. For PostgreSQL, set `:event-store-conn/type` to `:postgres` and supply the `:event-store-conn/server-name`, `port-number`, `database-name`, `username` and `password` settings in that namespace.

Set `NREPL_PORT` to start a lifecycle-owned loopback nREPL in the server process. In the default dev environment, Grain code-agent-tools uses the running application's tenant and store. For an existing development nREPL, evaluate `(require '[statekeeper.web-api.core :as web])`, `(def app (web/start))`, and later `(web/stop app)`.

## Browser components

Use the [project’s UI component selection rule](AGENTS.md#ui-components) when adding or changing an interaction.

Grain pages load the self-hosted [Datastar 1.0.5 Rocket bundle](https://github.com/starfederation/datastar/releases/tag/v1.0.5) and the [Starbase modal](https://starbase.zweiundeins.gmbh/components/modal). Service views can render `[:sb-modal ...]` in Hiccup, put Grain-bound inputs in its slots, and handle `:on/sb-close` with a Grain action. The magic-link forms remain usable with JavaScript disabled.

The web base serves both modules under `/assets`. The [vendored modal](bases/web-api/resources/web-api/public/assets/starbase-modal-95880e351cf3.js) comes from [snapshot 95880e351cf3](https://starbase.zweiundeins.gmbh/c/modal@95880e351cf3/modal.bundle.min.js). Its single packaging edit resolves the bare `datastar` import to the sibling Rocket file. Preserve that relative import when updating either pin. Firefox requires import maps to precede the first module, and Grain emits its runtime module before the custom head.

### Browser agent actions

The `ui-agent` component lets a Grain view expose a Starbase dialog to a browser agent. Wrap the existing trigger button and `sb-modal` in the same Hiccup tree.

```clojure
(agent/dialog "draft-editor" {:open :allow :close "Close the draft editor?"}
              trigger-button editor-modal)
```

Require `statekeeper.ui-agent.interface` as `agent`. The ID must be unique on the page and stable across Datastar patches. An omitted action is unavailable. A prompt requires human acceptance. Opening uses the existing trigger and closing emits the usual Starbase event, so the same Grain handlers and server authorization apply.

In browsers with WebMCP, `snapshot` lists opted-in controls, `query` reads one by ID, and `act` takes that ID and one declared action. The page loads the self-hosted UI SDK only when the registration API is present. The `ui-agent-sdk` component supplies the default adapter. To replace it, pass a `BrowserAdapter` implementation under `:ui/agent-adapter` when starting the app. The pinned SDK module was built using Bun 1.3.14. Regenerate it with `components/ui-agent-sdk/build-vendor.sh`.

The Polylith project tests exercise keyboard interaction in Chromium, Firefox and WebKit and tool discovery and execution in Chromium with the WebMCP preview enabled.

## Tests


Use Polylith from the workspace root for every suite. Put service tests under the owning brick's `test/` and cross-cutting integration tests under `projects/statekeeper/test/`. Project tests exercise the installed Git hook and the Grain dialog flow in Chromium, Firefox and WebKit. To provision the pinned test browsers on a new machine, run this once before the suite.

```sh
(cd projects/statekeeper && clojure -M:test -e '(com.microsoft.playwright.CLI/main (into-array String ["install" "chromium" "firefox" "webkit"]))')
```

| Command | What runs |
| --- | --- |
| `clojure -M:poly info` | Shows project composition and test selection |
| `clojure -M:poly test` | Changed bricks and affected dependants |
| `clojure -M:poly test :project` | Affected bricks and changed projects |
| `clojure -M:poly test :all` | All brick and project tests |

Use `:all` after changing repository-level tooling such as `scripts/` or `.githooks/`. These paths sit outside Polylith's brick and project change detection.

## Extend the starter

The runnable example is under `components/status-service/`. Its public interface loads the declarations. `projects/statekeeper/deps.edn` composes the web-api base and the status service. Grain packages are pinned together in `bases/web-api/deps.edn`. The root `deps.edn` composes the development environment. When adding a brick, include it in the consuming projects and development environment, declare its own library dependencies, and register its test path.

The hook and architecture checks were extracted from aa-workshop at `d44db597`. The framework dependencies, clj-kondo hooks and application-facing skills come from Grain at `f7c42841`. Update those together and preserve the local read-model version policy. See [the contributor instructions](AGENTS.md) and [the Grain workflow](.agents/skills/grain/SKILL.md).

## Allium

The project includes the seven upstream Allium skills and their references under `.agents/skills/`, also visible through `.claude/skills/`. They are pinned to [JUXT Allium revision 7f615cef](https://github.com/juxt/allium/tree/7f615cef94a189bc4153b3f510517a71220d5fe2/skills). The single workspace specification, [statekeeper.allium](statekeeper.allium), contains all service and runtime behaviour. Add new sections there. The repository lint and pre-commit hook enforce exactly one Allium file. The specification uses language version 3 and was checked with [Allium CLI 3.7.2](https://github.com/juxt/allium-tools/releases/tag/v3.7.2).

```sh
allium check statekeeper.allium
allium analyse statekeeper.allium
```

## Magic-link sign-in

Visit `/auth/sign-in` to request a link for a provisioned mailbox. The page gives the same acknowledgement for registered and unregistered addresses. Each link expires after 30 minutes and can establish one session. The HTTP-only session cookie lasts 24 hours. Signing out revokes the account's current sessions, and disabling the account also prevents pending links from working.

### Local development inbox

From the repository root, run `docker compose up -d mailpit`, then start the Clojure app as described above. Provision a test address using the command below and request a link at `http://127.0.0.1:8080/auth/sign-in`. Open the message at `http://127.0.0.1:8025` and follow the link. The Compose service exposes the inbox and send API on loopback. Development selects Mailpit automatically and requires no AWS credentials. Run `docker compose down` to remove the local inbox and its messages.

### Delivery configuration

The Grain processor delivers through the `Email` protocol. To use another delivery target, implement `statekeeper.email.interface.protocol/Email` and pass the instance under `:email/sender` in the settings map for `statekeeper.web-api.core/start`. Its `send!` method receives `{:to address :subject subject :text body}` and throws on delivery failure.

Set these values through yogthos/config before enabling delivery:

| Setting | Value |
| --- | --- |
| `AUTH__PUBLIC_ORIGIN` | The application's HTTPS origin, used to build email links. Development also accepts HTTP on loopback. |
| `AUTH__SIGNING_SECRET` | A stable, randomly generated secret of at least 32 characters. Development generates a temporary key when omitted. |
| `EMAIL__PROVIDER` | Defaults to `mailpit` in development and `ses` elsewhere. Mailpit is available only in development. |
| `EMAIL__MAILPIT_URL` | Mailpit origin, default `http://127.0.0.1:8025`. |
| `EMAIL__FROM` | Sender address. Mailpit defaults to `sign-in@statekeeper.test`. SES requires an explicitly configured, verified sender. |
| `EMAIL__REGION` | AWS region of the sender, or use the AWS default region. Supply SES credentials through the AWS credential chain. |

From a trusted development nREPL attached to the running application, provision an account once. Use the deactivation command below to withdraw access.

```clojure
(require '[ai.obney.grain.code-agent-tools.interface :as tools])
(tools/invoke-command! {:command/name :user/provision :email-address "you@example.org"})
```

The trusted deactivation command is `:user/deactivate` with the same email field. Browser login uses `POST /auth/magic-link`, `GET /auth/verify` and `POST /auth/logout`. Authenticated Grain handlers receive the current identity in `:auth-claims`. The public sign-in flow cannot create accounts. The Polylith integration suite captures delivery in-process and exercises the complete HTTP flow.
