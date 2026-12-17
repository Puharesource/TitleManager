# GitHub Issues

Use `gh` from this clone. Before the first issue creation each session, run `gh repo view --json nameWithOwner`. If the result differs from `Puharesource/TitleManager`, confirm the target with the user.

**PRs as a request surface: no.** Exclude external PRs from triage. For an ambiguous number, try `gh pr view <n>` first, then `gh issue view <n>`.

## Issues and specs

- Publish with `gh issue create --title "..." --body-file -` and supply the body on stdin.
- Fetch with `gh issue view <n> --json number,title,body,labels,comments,author,createdAt,updatedAt`.
- List with `gh issue list --state open`. Filter with `--label` as needed.
- Change labels with `gh issue edit <n> --add-label` or `--remove-label` followed by the label.
- Explain the resolution with `gh issue comment <n> --body "..."` before running `gh issue close <n>`.

## HUD feature planning

Group work by area and give each independently deliverable spec its own issue. Use `Now` for current design work and `Later` for proposals. Track release targets and triage separately. A Later proposal records the motivation, capabilities, an example and known dependencies. Add implementation tickets when the spec is ready.

For each HUD feature, cover the applicable parts of the simulated client and Viewer, independent packet verification, offline configuration validation, HUD Designer guidance, documentation and examples, and performance regression checks. Specify how existing configurations keep their behaviour and how unsupported features are handled under [ADR 0003](../adr/0003-group-minecraft-versions-by-behavior.md).

## Relationships

Create with `--parent <parent>` and `--blocked-by <n>,<n>` as needed. For existing issues use `gh issue edit <parent> --add-sub-issue <child>` or `gh issue edit <child> --add-blocked-by <blocker>`.

If unavailable, list children in the parent's task list and start each child body with `Part of #<parent>` and any `Blocked by: #<n>` references. All blockers must be closed before work starts.

## Wayfinding

Use one `wayfinder:map` issue with Notes, Decisions so far, and Fog. Label children `wayfinder:<type>` using `research`, `prototype`, `grilling`, or `task`.

In map order, pick the first open, unassigned child with no open blockers. Claim it with `gh issue edit <n> --add-assignee @me` as the first write. Comment and close, then add a summary and link under Decisions so far.
