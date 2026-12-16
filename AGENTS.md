## Agent skills

### Issue tracker

Track issues and specs in GitHub Issues for `Puharesource/TitleManager`. See `docs/agents/issue-tracker.md`.

### Triage labels

Use the five default triage labels. See `docs/agents/triage-labels.md`.

### Domain docs

Use a single-context layout with `GLOSSARY.md` and `docs/adr/` at the root. See `docs/agents/domain.md`.

### Plugin performance

Before designing a runtime change, follow [the performance requirements](docs/agents/performance.md). Add performance coverage for new runtime features or justify an exemption. Before opening any runtime PR, including a draft, run the relevant CPU and memory benchmarks and the 100-player Standard Paper profile. Stop and report failed or unavailable checks. Include before-and-after results or the reason for a non-runtime exemption in PR Evidence.
