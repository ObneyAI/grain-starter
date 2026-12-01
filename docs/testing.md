# Set up and run the tests

Use Git, a JDK (21 recommended), the Clojure CLI and Babashka. From the repository root, install the Git hook once per clone.

```sh
./scripts/install-hooks.sh
```

On a new machine, install the versions of Chromium, Firefox and WebKit used by the browser tests.

```sh
(cd projects/statekeeper && clojure -M:test -e '(com.microsoft.playwright.CLI/main (into-array String ["install" "chromium" "firefox" "webkit"]))')
```

Run the full suite from the repository root.

```sh
clojure -M:poly test :all
```

For a smaller run while editing, `clojure -M:poly test` selects changed bricks and their dependants. Add `:project` to include affected project tests. Use `clojure -M:poly info` to inspect the workspace.

The [contributor instructions](../AGENTS.md#verification) cover linting and verification. The [behaviour specification](../statekeeper.allium) describes what the application should do.
