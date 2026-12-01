# Working in Statekeeper

Use Clojure for the application and its Polylith tests. Use Babashka or shell for tooling. Python and Ruby are prohibited throughout the project, including one-off development commands, generators, test harnesses, hooks and CI.

Write the README for people discovering Statekeeper. Introduce the project and link to task-oriented guides in `docs/`. Put human how-to instructions in those guides and contributor rules in this file or the relevant project skill.

## Behaviour and service ownership

Keep exactly one Allium file in the entire workspace, `statekeeper.allium` at the repository root. Start each change by checking its relevant section. Add new behaviour to that file and use its repository-relative path for every Grain Allium trace link. Use Allium for behavioural obligations and the Grain Event Model for service topology. Validate changes with `allium check statekeeper.allium`, reconcile the delivered behaviour and run the relevant Polylith suites before finishing. For a change with no observable effect, identify the spec inspected and explain why it still holds.

Prefer the service that owns the behaviour. Review new service boundaries with the decide-new-or-existing-service skill and update the service list in `scripts/lint_service_components.bb` when a new boundary is approved. Cross brick boundaries through public interfaces. Bases assemble adapters, transport and lifecycle. Staged base changes follow the reconsider-base-change skill and require review of the exact proposal.

## Foundation components

When a foundation capability can target multiple providers or backends, define its Clojure protocol in a provider-neutral Polylith component. Consumers call that component’s public interface. Each target implements the protocol, and the base supplies the selected implementation. Exercise substitution through the same consumer in the owning Polylith suite. For example, magic-link delivery accepts an `Email` implementation, with Mailpit for local development, SES available for deployments and a recording sender in the HTTP test.

## Runtime and configuration

The `web-api` base owns Grain package coordinates, application lifecycle and HTTP wiring. Pin all Grain packages to the same Git revision in `bases/web-api/deps.edn`. When upgrading Grain, update the matching clj-kondo hooks and project skills with it. Declare each brick’s library dependencies in its own `deps.edn` and include the brick in the development workspace and each project that uses it.

Use `yogthos/config` for application configuration. Put defaults in `bases/web-api/resources/config.edn`. Read `config.core/env` at the application boundary and pass the relevant settings into each resource. In tests, use `config.core/load-env` with explicit overrides. Keep secrets in deployment configuration.

## Grain conventions

- Load the service interface before inspecting or validating its registry declarations. Define a service's named input schemas in `interface/schemas.clj`. Use concrete Malli types. Events own their payload schemas and keyed projections own their state and result schemas.
- Place declarations directly in their service's `core/` directory. Use `commands.clj`, `events.clj`, `read_models.clj`, `queries.clj`, `processors.clj`, `periodic_tasks.clj` and `event_model.clj` as needed.
- Put backend calculations in `core/logic.clj`, Grain runtime access in the matching declaration file, and pure page or fragment rendering in the service's single `views.clj`. Keep interfaces thin.
- **Keep all application read models and their subscriptions at version 1.** Rebuild affected projection caches from event history when reducers, indexes or stored shapes change. Preserve dependency-owned versions.
- Validate command inputs before invoking commands. Inspect emitted events and the resulting projection. Apply authorization to account-scoped reads and writes at the adapter boundary. Carry tenant identity in Grain's context. Live Datastar pages declare the read models they subscribe to.
- Use nREPL MCP for agent interaction with a running system. Reload only the edited application namespaces. Rebuild routes or restart the application when registration or wiring changes.

## Malli schema policy

Declare the contents of each application schema. The banned forms below come from the application’s [Malli 0.17.0 registry](https://github.com/metosin/malli/blob/0.17.0/src/malli/core.cljc#L2604).

- Catch-alls: `:any`, `:some`, `any?`, `some?`.
- Container predicates: `associative?`, `coll?`, `empty?`, `indexed?`, `list?`, `map?`, `seq?`, `seqable?`, `sequential?`, `set?`, `vector?`. The ban includes predicates used as schemas or directly in `:fn`.
- An open `:map` needs a declared entry. Use `[:map {:closed true}]` for exactly `{}`. A `:map-of` needs both key and value schemas. `:vector`, `:set`, `:sequential`, `:seqable` and `:every` each need an element schema. These checks also apply to nested shapes.

Tuples and sequence expressions describe their positions. For example, `[:tuple]` accepts exactly an empty vector. Field names, enum members and equality literals are data and may contain any keyword.

## UI components

Use an existing Starbase component whenever it covers the required interaction. Check both the vendored modules and the [Starbase catalog](https://starbase.zweiundeins.gmbh/). If a suitable component is missing locally, pin and vendor it. Compose components in the owning service’s `views.clj` using their documented attributes, slots and events and Grain’s Datastar bindings.

When updating Starbase or Rocket, preserve the Starbase module’s relative import of the sibling Rocket bundle. Grain emits the runtime module before the custom page head. The UI SDK [build script](components/ui-agent-sdk/build-vendor.sh) reproduces the vendored bundle with Bun 1.3.14.

Build a bespoke component only when the existing components, individually or in combination, cannot deliver a specific requirement. In that change, identify the closest library component and the behaviour it cannot provide.

A Grain view can opt a Starbase dialog into browser-agent actions with `statekeeper.ui-agent.interface/dialog`. Give the control a stable page-unique ID and explicitly declare each permitted action and its confirmation policy. Route agent actions through the existing UI handlers. Keep SDK imports and generated component references inside the browser adapter. Run the native WebMCP project test and the ordinary Chromium, Firefox and WebKit tests when changing this contract.

## Verification

Run every test suite through Polylith. The complete command is `clojure -M:poly test :all`. The [test skill](.agents/skills/test/SKILL.md) covers test placement and suite selection. Run `./scripts/lint.sh` for source checks and `clojure -M:poly check` for workspace structure. Use `clj-kondo --lint bases components projects development` for static Clojure analysis. Prove behavioural changes via the public operation and its acceptance checks.

Use explicit namespace dependencies, define functions before use and preserve event history. The lints reject `requiring-resolve`, `declare`, SQL deletion statements and unconstrained named Malli schemas. Use docstrings or standalone framed section headings for Clojure documentation. Reader discards belong in development code. Install the staged-content checks once per clone with `./scripts/install-hooks.sh`.
