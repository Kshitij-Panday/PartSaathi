# Gemini 4 Hydrogen · Stage 3

Work only in the existing PartSaathi clone on `feature/astra-core-development`. Read `docs/astra/progress.md`, verify the branch and inspect current changes first. Preserve unrelated edits, stop on overlapping work, and keep existing endpoints, dependency files and P3 work intact. Do not merge, push, rewrite history, contact live providers or use a production database.

**One task** — keep the active SOS, alternatives and technician controls consistent across slow, failed or reordered requests. Start with `frontend/src/hooks/useSos.js`, `frontend/src/pages/ActiveRequest.jsx` and the wiring in `frontend/src/App.jsx`.

- Reproduce a failed alternatives read after switching from 6205-2RS to B-42 BELT. Never show another request’s alternatives, feedback or confirmation. Surface a retryable error independent of the SOS itself.
- Give one place ownership of alternatives reads. Eliminate duplicate calls on create, restore, approval and acceptance. Guard late poll, restore, lookup and mutation results. Preserve the manual seller console and three-second polling for open requests.
- Run the production frontend against an isolated Spring instance. Count network calls and exercise failed and out-of-order reads, switching during a poll, approval and rejection, closed offers and reload. Re-run Stage 2 and compare bundle size.

Record evidence, changed files, request or resource costs and remaining risks in the progress report. Stay on this task until the checks pass. Release no subsequent prompt if a check fails.
