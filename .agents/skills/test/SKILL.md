---
name: test
description: Run Statekeeper brick and project tests through Polylith and verify suite selection.
---

Run from the workspace root. Use `clojure -M:poly info` to inspect which bricks and test paths belong to each project. Run `clojure -M:poly test` for changed bricks, or `clojure -M:poly test brick:status-service` to select the example service. Include changed project tests with `:project`. Use `clojure -M:poly test :all` for a complete run, including hook and lint integration tests. Inspect the runner output for both executed suites and their assertion results.

Put brick tests in the owning brick’s `test/` directory and register the path in its test alias and the development workspace’s test paths. Put cross-brick integration tests in `projects/statekeeper/test/`. Run the full suite after editing repository tooling such as `scripts/` or `.githooks/`, which Polylith’s brick change detection does not cover.

On a new machine, run the following command from the repository root to install the browsers pinned by the application project.

```sh
(cd projects/statekeeper && clojure -M:test -e '(com.microsoft.playwright.CLI/main (into-array String ["install" "chromium" "firefox" "webkit"]))')
```
