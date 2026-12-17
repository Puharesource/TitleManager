#!/usr/bin/env python3
from pathlib import Path
import argparse
import json
from statistics import median
import sys


METRICS = ("mainThreadCpuNanos", "totalCpuNanos", "allocatedBytes", "retainedBytes")
WORKLOADS = ["idle", "static", "default", "heavy", "placeholders"]


def load_runs(path, role, conditions):
    values = {}
    for i in range(1, 7):
        file = path / f"{role}-{i}.json"
        report = json.loads(file.read_text())
        if [work["name"] for work in report["workloads"]] != WORKLOADS:
            raise ValueError(f"{file.name}: missing or unexpected workloads")
        metadata = {k: report[k] for k in ("jvm", "hardware", "server", "warmups", "ticks")}
        metadata[role] = report["revision"]
        for workload in report["workloads"]:
            name = workload["name"]
            samples = len(workload["samples"])
            if samples < 2 or not workload["configuration"]:
                raise ValueError(f"{file.name}: invalid workload {name}")
            metadata[name] = (workload["players"], workload["configuration"], samples)
        for key, value in metadata.items():
            if conditions.setdefault(key, value) != value:
                raise ValueError(f"{file.name}: mismatched {key}")
        for workload in report["workloads"]:
            for sample in workload["samples"]:
                if any(type(sample.get(k)) is not int or
                       (sample[k] < 0 and k != "retainedBytes") for k in METRICS):
                    raise ValueError(f"{file.name}: invalid sample for {workload['name']}")
            for metric in METRICS:
                samples = [sample[metric] for sample in workload["samples"]]
                values.setdefault((workload["name"], metric), []).append(samples)
    return values


def compare(path, limits, bootstrap):
    conditions = {}
    target = {} if bootstrap else load_runs(path, "target", conditions)
    candidate = load_runs(path, "candidate", conditions)
    for key, limit in limits.items():
        if tuple(key.split(".")) not in candidate or type(limit) is not int or limit < 0:
            raise ValueError(f"Invalid absolute limit {key} = {limit}")
    print("## HUD benchmark")
    if bootstrap:
        print("The target predates hudBenchmark. Only absolute limits apply.")
    else:
        print(f"Target `{conditions['target']}`")
    print(f"Candidate `{conditions['candidate']}`")
    print(f"\n{conditions['default'][0]} players, {conditions['ticks']} ticks per sample. Medians of six JVM medians.\n")
    print("| Workload | Metric | Target | Candidate | Change | Result |")
    print("|---|---|---:|---:|---:|---|")
    blocked = False
    for (name, metric), measurements in candidate.items():
        baseline = target.get((name, metric), [])
        reference = list(map(median, baseline))
        runs = list(map(median, measurements))
        before = median(reference) if target else 0
        after = median(runs)
        upper = max(reference) if target else 0
        lower = min(runs)
        change = f"{after / before - 1:+.1%}" if before > 0 else "n/a"
        if bootstrap:
            status = "NO BASELINE"
        elif metric == "allocatedBytes" and not any(map(any, baseline)):
            status = "BLOCK (nonzero sample)" if any(map(any, measurements)) else "PASS"
        elif before <= 0:
            status = "INCONCLUSIVE"
        elif 100 * lower > 110 * upper:
            status = "BLOCK"
        elif 100 * lower > 105 * upper:
            status = "WARN"
        elif 100 * after > 105 * before:
            status = "INCONCLUSIVE"
        else:
            status = "PASS"
        limit = limits.get(f"{name}.{metric}")
        if limit is not None and after > limit:
            status = f"BLOCK (limit {limit})"
        blocked |= status.startswith("BLOCK")
        previous = f"{before:.15g}" if target else "n/a"
        print(f"| {name} | {metric} | {previous} | {after:.15g} | {change} | {status} |")
    return int(blocked)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("reports", type=Path)
    parser.add_argument("limits", type=Path)
    parser.add_argument("--bootstrap", action="store_true")
    args = parser.parse_args()
    try:
        sys.exit(compare(args.reports, json.loads(args.limits.read_text()), args.bootstrap))
    except (OSError, KeyError, TypeError, ValueError) as error:
        print(f"Invalid HUD comparison: {error}", file=sys.stderr)
        sys.exit(2)
