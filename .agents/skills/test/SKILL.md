---
name: test
description: Run Statekeeper brick and project tests through Polylith and verify suite selection.
---

Use the [test guide](../../../docs/testing.md) for browser installation and Polylith commands. For a single brick, use a selector such as `brick:status-service`. Inspect the runner output for the selected suites and their assertion results.

Put brick tests in the owning brick’s `test/` directory and register the path in its test alias and the development workspace’s test paths. Put cross-brick integration tests in `projects/statekeeper/test/`. Run the full suite after editing repository tooling such as `scripts/` or `.githooks/`, which Polylith’s brick change detection does not cover.
