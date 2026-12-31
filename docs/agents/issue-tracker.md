# GitHub Issues

Use `gh` from this clone. Before the first issue creation each session, run `gh repo view --json nameWithOwner`. If the result differs from `Puharesource/TitleManager`, confirm the target with the user.

**PRs as a request surface: no.** Exclude external PRs from triage. For an ambiguous number, try `gh pr view <n>` first, then `gh issue view <n>`.

## Issues and specs

- Publish with `gh issue create --title "..." --body-file -` and supply the body on stdin.
- Fetch with `gh issue view <n> --json number,title,body,milestone,labels,comments,author,createdAt,updatedAt`.
- List with `gh issue list --state open`. Combine `--milestone` and `--label` to find work by target and readiness.
- Change labels with `gh issue edit <n> --add-label` or `--remove-label` followed by the label.
- Explain the resolution with `gh issue comment <n> --body "..."` before running `gh issue close <n>`.

## Milestones and triage

Use a milestone for the planned release or area of work. Use a [triage label](triage-labels.md) for readiness. A proposal can have a release target while it still needs review. Moving it to another milestone leaves its triage status unchanged.

- Use a plugin version such as `3.2.0` or an independent editor milestone such as `Editor Support 1.0`. Use `Testing & Infrastructure` for testing, simulation and developer tooling across releases.
- Set the target with `--milestone "<name>"` on `gh issue create` or `gh issue edit <n>`. Leave work unscheduled until a target is agreed. Find it with `gh issue list --state open --search 'no:milestone'`.
- Start proposals with `needs-triage`. When the spec is ready, create implementation tickets with the same milestone unless they target a different release. Choose each ticket's triage label independently.

## HUD feature planning

Group work by area and give each independently deliverable spec its own issue. Describe the motivation, proposed capabilities, an example and known dependencies.

For each HUD feature, cover the applicable parts of the simulated client, independent packet verification, [website previews and automated rendering](../adr/0029-use-the-website-for-hud-previews-and-automate-verification.md), offline configuration validation, HUD Designer guidance, documentation and examples, and performance regression checks. Specify how existing configurations keep their behaviour and how unsupported features are handled under [ADR 0003](../adr/0003-group-minecraft-versions-by-behavior.md).

## Relationships

Create with `--parent <parent>` and `--blocked-by <n>,<n>` as needed. For existing issues use `gh issue edit <parent> --add-sub-issue <child>` or `gh issue edit <child> --add-blocked-by <blocker>`.

If unavailable, list children in the parent's task list and start each child body with `Part of #<parent>` and any `Blocked by: #<n>` references. All blockers must be closed before work starts.

## Wayfinding

Use one `wayfinder:map` issue with Notes, Decisions so far, and Fog. Label children `wayfinder:<type>` using `research`, `prototype`, `grilling`, or `task`.

In map order, pick the first open, unassigned child with no open blockers. Claim it with `gh issue edit <n> --add-assignee @me` as the first write. Comment and close, then add a summary and link under Decisions so far.
