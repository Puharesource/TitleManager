"""Render one matched Standard pair for a PR. No statistical inference."""

import argparse
import hashlib
import json
from pathlib import Path

PHASES = (
    "idle",
    "join",
    "steady",
    "reload-static",
    "static",
    "reload-animated",
    "animated",
    "broadcast",
    "world-change",
    "world-broadcast",
    "disconnect",
)


def checked(path):
    report = json.loads(path.read_text())
    meta = report["metadata"]
    if meta["dirty"]:
        raise ValueError(f"{path} requires a clean checkout")
    if meta["profile"] != "standard" or meta["players"] != 100:
        raise ValueError(f"{path} requires a Standard run")
    for name in PHASES:
        sample = report["phases"][name]
        idle = name in ("idle", "disconnect")
        if (
            sample["ticks"] < 1
            or sample["finalPlayers"] != (0 if idle else 100)
            or (not idle and sample["verifiedPlayers"] != 100)
        ):
            raise ValueError(f"{path} has incomplete {name} measurements")
    return report


def render(before, after):
    left, right = before["metadata"], after["metadata"]
    for key in (
        "hostSha256",
        "platform",
        "cpu",
        "logicalCpus",
        "physicalMemoryBytes",
        "bootstrap",
        "paperSha256",
        "launcherSha256",
        "serverSettingsSha256",
        "workload",
        "config",
        "fixtures",
        "probes",
    ):
        if not left[key] or left[key] != right[key]:
            raise ValueError(f"Mismatched or missing {key}")
    if ("jfr" in before) != ("jfr" in after):
        raise ValueError("Mismatched JFR setting")
    print(
        f"Standard, 100 players. Target `{left['revision']}` and candidate `{right['revision']}`."
    )
    print(
        f"{left['cpu']}, {left['logicalCpus']} logical CPUs, {left['physicalMemoryBytes'] / 2**30:.1f} GiB, "
        f"{left['platform']}. JFR {'on' if 'jfr' in before else 'off'}."
    )
    for line in left["bootstrap"]:
        print(line)
    settings = {
        key: left[key]
        for key in (
            "config",
            "fixtures",
            "workload",
            "serverSettingsSha256",
            "launcherSha256",
        )
    }
    digest = hashlib.sha256(json.dumps(settings, sort_keys=True).encode()).hexdigest()
    print(f"Matching configuration and workload SHA-256 `{digest}`.")
    print(
        "\nOne pair is inconclusive. CPU and allocations are phase totals for Paper. Retained heap follows full GC.\n"
    )
    print(
        "| Phase | Build | Ticks | Plugin mean/p99 ms | Paper p99 ms | CPU ms | Alloc MiB | Retained MiB |"
    )
    print("| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |")
    for name in PHASES:
        for label, report in (("Target", before), ("Candidate", after)):
            sample = report["phases"][name]
            plugin, server = sample["plugin"], sample["server"]
            heap = server["retainedBytes"]
            retained = "—" if heap is None else f"{heap / 2**20:.1f}"
            print(
                f"| {name} | {label} | {sample['ticks']} | {plugin['mainMeanMs']:.3f}/{plugin['mainP99Ms']:.3f} "
                f"| {server['tickP99Ms']:.3f} | {server['cpuMs']:.1f} | {server['allocatedBytes'] / 2**20:.1f} | {retained} |"
            )


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", type=Path)
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    try:
        render(checked(args.target), checked(args.candidate))
    except (OSError, KeyError, ValueError) as error:
        parser.error(str(error))
