---
name: titlemanager-doctor
description: Prepare a TitleManager pull request or draft, verify an update, or run an explicitly requested Doctor mode.
---

Follow [Doctor](../../../scripts/doctor/README.md) from the repository root.
Resolve and fetch the actual target first. Never guess a missing base.

- For ordinary commits, pushes and ready-to-commit handoffs, skip automatic Doctor runs.
- Immediately before opening a PR or draft, preview the scope, select intended pending paths with `--include`, then run `python3 scripts/doctor/main.py fix --target "$target"` once with the same selections. Inspect both patches, preserve unrelated work and review any remaining manual changes separately.
- Verify the final candidate with `check` or, for runtime changes, `runtime` with the required [performance evidence](../../../docs/agents/performance.md). Repeat read-only verification on updates. Never accept the Minecraft EULA for the user.
- Use `deep` for explicitly requested read-only repository-wide analysis. For an explicit fix request outside PR preparation, keep the same target, preview and file restrictions.
- Report new findings, existing debt, failed checks and unavailable evidence separately. Stop before opening if verification fails or evidence is missing. Never suppress findings, change thresholds or regenerate baselines. Include the commands, outcomes and comparisons or exemption in PR Evidence.
