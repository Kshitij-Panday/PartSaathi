# Gemini 4 Hydrogen · Stage 5

Work only in the existing PartSaathi clone on `feature/astra-core-development`. Read `docs/astra/progress.md`, verify the branch and inspect current changes first. Preserve unrelated edits, stop on overlapping work, and keep existing endpoints, dependency files and P3 work intact. Do not merge, push, rewrite history, contact live providers or use a production database.

**One task** — validate seller quotes and database field lengths. Match the existing frontend’s finite positive Yes quotes and zero No replies. Keep valid clients working and prevent invalid updates in both storage profiles. Reject oversized parsed parts, raw and normalized inventory codes, manufacturer, description and decision notes using existing column limits. Return HTTP 400 with detail. Preserve optional field behavior. Add memory regression tests and exercise PostgreSQL over HTTP. Avoid schema, dependencies and route changes.

Record files, test outcomes and resource cost in the progress report before moving on. Stay on this stage until its checks pass.
