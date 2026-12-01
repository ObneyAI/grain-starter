# Statekeeper

A minimal Clojure Polylith workspace on Grain v2. Its single service registers the in-process `:status/ping` query, its Malli input schema and its Event Model. The query runs without a database or HTTP server.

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

## Tests

Use Polylith from the workspace root for every suite. Put service tests under the owning brick's `test/` and cross-cutting integration tests under `projects/statekeeper/test/`. Project tests exercise the installed Git hook in disposable repositories.

| Command | What runs |
| --- | --- |
| `clojure -M:poly info` | Shows project composition and test selection |
| `clojure -M:poly test` | Changed bricks and affected dependants |
| `clojure -M:poly test :project` | Affected bricks and changed projects |
| `clojure -M:poly test :all` | All brick and project tests |

Use `:all` after changing repository-level tooling such as `scripts/` or `.githooks/`. These paths sit outside Polylith's brick and project change detection.

## Extend the starter

The runnable example is under `components/status-service/`. Its public interface loads the declarations. `projects/statekeeper/deps.edn` composes the library project and exposes the status service. The root `deps.edn` composes the development environment. When adding a brick, include it in the consuming projects and development environment, declare its own library dependencies, and register its test path.

The hook and architecture checks were extracted from aa-workshop at `d44db597`. The framework dependencies, clj-kondo hooks and application-facing skills come from Grain at `f7c42841`. Update those together and preserve the local read-model version policy. See [the contributor instructions](AGENTS.md) and [the Grain workflow](.agents/skills/grain/SKILL.md).

## Allium

The project includes the seven upstream Allium skills and their references under `.agents/skills/`, also visible through `.claude/skills/`. They are pinned to [JUXT Allium revision 7f615cef](https://github.com/juxt/allium/tree/7f615cef94a189bc4153b3f510517a71220d5fe2/skills). The starter specification uses language version 3 and was checked with [Allium CLI 3.7.2](https://github.com/juxt/allium-tools/releases/tag/v3.7.2).

```sh
allium check components/status-service/status-service.allium
allium analyse components/status-service/status-service.allium
```
