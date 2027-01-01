"""Check supplied reports. Doctor never runs a Minecraft server."""

import json
import math
import sys
from pathlib import Path

import control as controls

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "testing/load-test"))
from compare_standard import PHASES, checked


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


def hud_comparisons(reports, revisions, control, matched):
    validate_hud(reports, revisions)
    if control != controls.SKYHAVEN_CONTROL:
        if matched is not None:
            raise ValueError("--matched-reports requires the Skyhaven control")
        return [reports]
    if matched is None:
        raise ValueError("Skyhaven requires --matched-reports for relative shipped limits")
    validate_hud(matched, dict(revisions, target=control))
    for index in range(1, 7):
        name = f"candidate-{index}.json"
        if (reports / name).read_bytes() != (matched / name).read_bytes():
            raise ValueError(f"{name} must be the same candidate run in both comparisons")
        for path in (matched / name, matched / f"target-{index}.json"):
            if json.loads(path.read_text())["shipped"]["configuration"] != controls.SKYHAVEN_CONFIG:
                raise ValueError(f"{path} requires the measured Skyhaven defaults")
    return [reports, matched]


def require_measurements(path, report):
    # The original observations must be usable even when only matched pairs
    # reach the Standard comparator.
    for phase in PHASES:
        sample = report["phases"][phase]
        plugin = ("mainMeanMs", "mainP99Ms", "mainCpuMs", "mainAllocatedBytes")
        server = ("tickP99Ms", "cpuMs", "allocatedBytes")
        if phase in ("idle", "steady", "static", "animated", "disconnect"):
            server += ("retainedBytes",)
        for group, keys in (("plugin", plugin), ("server", server)):
            for key in keys:
                value = sample.get(group, {}).get(key)
                if type(value) not in (int, float) or not math.isfinite(value) or value < 0:
                    raise ValueError(f"{path}: invalid or missing {phase}.{group}.{key}")


def series(pairs, revisions, conditions, seen):
    if len(pairs) < 2:
        raise ValueError("Supply at least two alternating Standard pairs")
    for pair in pairs:
        for path, (role, sha) in zip(pair, revisions.items(), strict=True):
            report = checked(path)
            require_measurements(path, report)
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


def validate_standard(pairs, revisions, *, control="", matched=()):
    """Keep original observations and require distinct HEAD runs in both series."""
    conditions = {}
    seen = set()
    series(pairs, revisions, conditions, seen)
    if not control and not matched:
        return pairs

    target = revisions["target"]
    candidate = revisions["candidate"]
    skyhaven = control == controls.SKYHAVEN_CONTROL
    if not skyhaven:
        controls.verify_tree(target, candidate, control)
    series(matched, {"control": control, "candidate": candidate}, conditions, seen)
    if len({jfr for _, jfr in conditions.values()}) != 1:
        raise ValueError("Mismatched JFR setting")
    before = conditions["target"][0]
    after = conditions["control"][0]
    if skyhaven:
        controls.verify_skyhaven(before, after, conditions["candidate"][0])
    else:
        controls.compare_inputs(before, after)
        controls.verify_inputs(target, "apps/load-test/", before)
        controls.verify_inputs(control, "testing/load-test/", after)
    print(f"Original target {target} observations verified. Matched control {control}.")
    return matched
