---
name: reconsider-base-change
description: Reconsider any proposed change under bases/ or resolve the base-change pre-commit lint. Move obvious component-owned work out of the base; obtain human approval for necessary base changes or unclear ownership.
---

# Reconsider a base change

The base's purpose is **wiring and infrastructure**: assemble component capabilities,
configure infrastructure adapters, manage application lifecycle, and connect transport
boundaries. It is not a place for:

1. Resolving circular dependencies by moving behavior into the base, adding callbacks
   there merely to break a cycle, or introducing dynamic lookup. Fix the component
   interfaces and ownership; genuine composition wiring still needs review.
2. Domain rules, calculations, validation, authorization policy or business decisions.
3. Service workflows, cross-service orchestration, transactions or provider synchronization.
4. Reading or writing domain state on behalf of a service, including projections,
   event-store access, commands or queries that belong to that service.
5. Service page rendering, presentation helpers or feature-specific browser behavior.
6. A shared helper dumping ground, test-location workaround or escape from placement,
   dependency or other repository lints.

Existing code in the base does not establish that it belongs there. This review covers
**every file under `bases/`**, including tests, dependencies, generated CSS, vendored
assets, deletions, moves and mode changes; there are no automatic file-type exemptions.

## Reconsider ownership

Inspect `git diff --cached -- bases/` and relevant unstaged work separately. Read the
affected Allium obligations and likely owning components' public interfaces. Identify
what observable behavior is changing and whether the base only connects capabilities.

- If an obvious existing component can own the change, move the work there within the
  user's task scope and remove only your unnecessary base edits. Preserve other work.
  Do not ask for approval merely to make that straightforward correction.
- If ownership cannot be resolved easily, ask a human which component should own it.
  Explain the alternatives and uncertainty; pause ownership-dependent work.
- If a base change remains necessary, prepare the smallest concrete proposal and its
  verification before asking the human to approve it. Explain why it is wiring or
  infrastructure, what alternatives were considered, and each affected base path.
  Do not expand this into unrelated cleanup or invent a new service to evade the gate.

Follow the repository's Allium workflow. The lint is a decision checkpoint, not an
instruction to preserve bad design or move files mechanically until the check passes.

## Approval and retry

Stage the intended reviewed proposal, respecting the user's existing staging choices,
then run:

```sh
bb scripts/lint_base_changes.bb
git diff --cached -- bases/
```

The lint prints affected paths and a review fingerprint. Include that fingerprint and
the concrete diff or a link to it in the human approval request. Explicit approval
already given for this exact reviewed proposal remains valid; general permission to
implement a feature or the agent's belief that a base edit is necessary does not count.

**Never self-approve, invent a reviewer or rationale, write a receipt before a human
approves, disable the lint, or use `--no-verify` to bypass this decision.** After the
human explicitly approves the displayed proposal, record their name and rationale:

```sh
bb scripts/lint_base_changes.bb approve FINGERPRINT 'Human reviewer' 'Approved rationale'
bb scripts/lint_base_changes.bb
```

The command refuses a stale fingerprint. The receipt is stored at the worktree-local
Git path returned by `git rev-parse --git-path statekeeper-base-review.edn`, outside tracked
source. It binds the current parent and exact staged base paths, modes and content.
Further staged base edits or a changed parent require fresh review. Unstaged edits do
not change the staged proposal; restaging them does. Changes outside `bases/` do not
invalidate approval while the parent is unchanged.

An unchanged proposal may retry after another lint fails; approval waives no other
check. Rerun the gate after recording approval. This local receipt is a workflow
record, not independently authenticated proof of a human decision, and is not used
as a CI credential.

When asking for approval, identify this skill's explicit requirement and the lint
failure so the human knows why the agent stopped. See
[developer checks](../../../spec/developer-checks.allium) for the acceptance contract
and [the lint](../../../scripts/lint_base_changes.bb) for the fingerprint mechanism.
