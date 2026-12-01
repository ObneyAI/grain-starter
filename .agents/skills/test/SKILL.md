---
name: test
description: Run Statekeeper brick and project tests through Polylith and verify suite selection.
---

Run from the workspace root. Use `clojure -M:poly info` to inspect which bricks and test paths belong to each project. Run `clojure -M:poly test` for changed bricks, or `clojure -M:poly test brick:status-service` to select the example service. Include changed project tests with `:project`. Use `clojure -M:poly test :all` for a complete run, including hook and lint integration tests. Inspect the runner output for both executed suites and their assertion results.
