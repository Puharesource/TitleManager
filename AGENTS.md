## Agent skills

### Issue tracker

Track issues and specs in GitHub Issues for `Puharesource/TitleManager`. See `docs/agents/issue-tracker.md`.

### Triage labels

Use the five default triage labels. See `docs/agents/triage-labels.md`.

### Domain docs

Use a single-context layout with `GLOSSARY.md` and `docs/adr/` at the root. See `docs/agents/domain.md`.

### Plugin performance

Before designing a runtime change, follow [the performance requirements](docs/agents/performance.md). Add performance coverage for new runtime features or justify an exemption. Before opening any runtime PR, including a draft, run the relevant CPU and memory benchmarks and the 100-player Standard Paper profile. Stop and report failed or unavailable checks. Include before-and-after results or the reason for a non-runtime exemption in PR Evidence.

### Pull requests

Use the [TitleManager Doctor skill](.agents/skills/titlemanager-doctor/SKILL.md) before opening a PR, including drafts. Run one scoped fix pass, inspect the diff and verify the final candidate read-only. Keep later updates read-only. No automatic Doctor run on commits, pushes or ready-to-commit handoffs.
