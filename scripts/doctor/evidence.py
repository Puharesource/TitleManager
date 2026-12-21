"""Check supplied reports. Doctor never runs a Minecraft server."""

import json


def validate_hud(directory, revisions):
    order = (directory / "order.txt").read_text().splitlines()
    runs = {f"{role}-{i}": sha for role, sha in revisions.items() for i in range(1, 7)}
    if sorted(order) != sorted(runs):
        raise ValueError("Record all twelve shuffled HUD runs in order.txt")
    for run in order:
        path = directory / f"{run}.json"
        data = json.loads(path.read_text())
        if (
            data["revision"] != runs[run]
            or data["warmups"] != 3
            or data["ticks"] != 60
            or "shipped" not in data
            or any(
                len(work["samples"]) != 3
                or work["players"] != (0 if work["name"] == "idle" else 100)
                for work in data["workloads"]
            )
        ):
            raise ValueError(f"{path} requires the right revision and full HUD matrix")


def validate_standard(pairs, revisions):
    if len(pairs) < 2:
        raise ValueError("Supply at least two alternating Standard pairs")
    conditions = {}
    seen = set()
    for pair in pairs:
        for path, (role, sha) in zip(pair, revisions.items(), strict=True):
            report = json.loads(path.read_text())
            meta = report["metadata"]
            identity = (role, json.dumps(report["phases"], sort_keys=True))
            if meta["revision"] != sha or identity in seen:
                raise ValueError(f"Stale or repeated {role} Standard report: {path}")
            seen.add(identity)
            # compare_standard checks the two environments within each pair.
            # Ensure repeated pairs also used the same conditions for each role.
            settings = (meta, "jfr" in report)
            if conditions.setdefault(role, settings) != settings:
                raise ValueError(f"Inconsistent {role} Standard conditions: {path}")
