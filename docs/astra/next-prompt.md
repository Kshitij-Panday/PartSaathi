# Gemini 4 Hydrogen · Stage 2

Work only on the local `feature/astra-core-development` branch in the existing PartSaathi clone. Read `docs/astra/progress.md` and check `git status -sb`. Preserve unrelated edits and stop if your target has overlapping changes. Leave the backend, API, P3, dependency files and Git history alone.

**One task** — prevent inventory and actions from crossing supplier boundaries in `frontend/src/pages/InventoryPage.jsx`. Reproduce it by loading supplier 1, selecting supplier 2 and failing the second GET. Supplier 1’s rows currently remain editable under supplier 2.

- Scope displayed inventory, counts, form state, dialogs, refreshes and success/error messages to the current supplier. A failed switch must leave no old rows or actions. Clear the old form and pending deactivation when the supplier changes.
- Ignore stale responses, including late failures and completions of mutations or refreshes after switching. Prevent stale changes to loading flags. Reuse the current inventory client and existing controls. Keep the filter, retry, CRUD and mobile layouts. Avoid new dependencies, timers, repeated requests or unbounded caching.
- Verify in a production build with an isolated API. Exercise failed 1 → 2, delayed 1 → 2 → 1, switching during a write, changing the inactive filter and retry. Inspect rendered rows, action targets and request counts. Recheck create, edit, deactivate and reactivate. Compare JS size and HTTP counts with the baseline.
- Record files changed, evidence, residual risks and resource cost in the progress log. Report failures honestly. Stop after this task. Do not release another prompt until correctness and efficiency checks pass.
