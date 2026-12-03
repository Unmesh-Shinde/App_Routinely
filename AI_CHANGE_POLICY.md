# Change Policy for Human and AI Contributors

This project is edited by multiple tools and AI coding assistants. The changelog is the shared memory between them.

## Current meal-data and AI-quota decisions

- Meal and workout plans, templates, and entries are user data. Room on the device is their source of truth; the Cloudflare backend must not persist or synchronize those records. Google Drive backup is an explicit user action and is separate from Android Auto Backup.
- Cloudflare remains responsible for authenticated AI requests and authoritative manual request quotas. The fixed meal-estimate allowance is 9 requests per meal date and category: 2 additions, 6 edits (two per meal across two original meals and one replacement), and 1 replacement estimate. Deleting a meal uses no AI request and restores no allowance. Automatic retry allowances remain separate and date-keyed.
- Fixed date/category quota buckets are the only supported meal-estimate allowances.
- Health Connect data is device sourced and retained in Room for the app's 180-day history. Include persisted Room health rows in the user's explicit Drive archive; do not rely on app-owned cloud synchronization for these metrics.
- Heart Points are not an active dashboard or calorie-estimation input. Keep no Health Connect permission, ingestion, backup, or user-facing behavior for Heart Points. If a future Android health metric is evaluated for that dashboard slot, add it as a separately reviewed metric with its source, permissions, data model, and migration documented.

## Required before editing

1. Read `CHANGELOG.md`.
2. Read the relevant existing code and tests.
3. Check `git status` and preserve changes that were already present.

## Required after editing

Any person or AI system that changes source code, tests, build configuration, manifests, resources, backend code, scripts, or project configuration must update `CHANGELOG.md` in the same change.

The entry must be newest first and contain:

- Date in `YYYY-MM-DD` format.
- `By:` identifying the human, model, tool, or integration. Examples: `Codex (GPT-5)`, `Claude Code (Claude)`, `Gemini in Android Studio`, `GitHub Copilot`, or a person's name.
- A concise summary of what changed and why.
- Verification performed, including tests, build commands, or `Not run` with a reason.

Do not rewrite or remove earlier entries. If several agents work on the project on the same day, add separate entries so ownership remains clear. If an existing entry is inaccurate, append a correction rather than silently changing history.

## Enforcement

Run `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` before handing off a code change. The script checks that tracked project changes are accompanied by a new changelog entry containing a date and `By:` line.

This policy is intentionally tool-agnostic. `AGENTS.md`, `CLAUDE.md`, `GEMINI.md`, and `.github/copilot-instructions.md` point here so commonly used assistants discover the same rule. A model can still ignore a repository file, so teams should also run the validator in their review or CI process.
