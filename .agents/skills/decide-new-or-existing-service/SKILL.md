---
name: decide-new-or-existing-service
description: Decide which permitted application service owns behaviour before proposing a new service or resolving an unapproved *-service component lint failure. Report unclear ownership as blocked and ask a human.
---

# Decide new or existing service

Use this skill whenever `lint_service_components.bb` reports an unapproved component,
or before proposing a new service component. This is an ownership decision, not
permission to migrate unrelated code.

1. Ask yourself: **Is there an obvious existing allowed service that this code should go in?**
   Run `bb scripts/lint_service_components.bb` to obtain the exact allowlist and
   offending paths. Read the relevant Allium specification and the affected
   component's public interface, then inspect the likely allowed owner's spec and
   interface. Decide from the behaviour, commands, events and lifecycle it owns;
   a shared word in the component name is insufficient evidence.
2. If one allowed existing service clearly owns the behaviour, name that service
   and cite the spec and interface evidence. Put new work there. For an existing
   violation, describe the required consolidation and its wiring/callers; perform
   that migration only if the current task authorizes it. Follow the repository's
   Allium and verification workflows for any implementation change.
3. **If you cannot identify an obvious existing owner, report `BLOCKED` and ask a
   human which allowed service should own the behaviour or whether they intend to
   change the service boundary policy.** Include the offending component, what it
   does, the plausible owners and why the evidence does not resolve the choice.
   Stop ownership-dependent implementation until the human answers; independent
   authorized work may continue.

The lint's `allowed-services` in `scripts/lint_service_components.bb` is authoritative.
Existing violations are not grandfathered. Invoking this skill or recording a
decision does not waive a failure. Do not add an exception, suppress the lint,
create another service, or remove the `-service` suffix merely to make it pass.
A human must explicitly authorize any change to the allowlist; unresolved ownership
does not constitute authorization.
