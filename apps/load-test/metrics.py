"""Instrument only the isolated Paper process launched for a measured run."""
import csv
import hashlib
import json
import math
import os
from pathlib import Path
import platform
import re
import shutil
import statistics
import subprocess
import time


def enabled():
    return bool(os.environ.get("LOAD_TEST_PLAYERS"))


def prepare(run):
    (run / "server.args").write_text("")
    if os.environ["LOAD_TEST_JFR"] == "true" and not enabled():
        raise ValueError("Specify -PloadTestPlayers with -PloadTestJfr")
    if not enabled():
        return
    subprocess.run(["javac", "-d", run / "classes", *Path("probe").glob("*.java")], check=True)
    (run / "manifest").write_text("Premain-Class: loadtest.Agent\nBoot-Class-Path: probe.jar\n")
    subprocess.run(["jar", "cfm", "probe.jar", "manifest", "-C", "classes", "."], cwd=run, check=True)
    args = "-javaagent:probe.jar\n-Xlog:gc:file=gc.log:uptimemillis\n"
    if os.environ["LOAD_TEST_JFR"] == "true":
        args += "-XX:StartFlightRecording=settings=profile,filename=server.jfr,dumponexit=true,maxsize=512m\n"
    (run / "server.args").write_text(args)
    phase(run, "setup")


def phase(run, name):
    marker = run / "phase.tmp"
    marker.write_text(name)
    marker.replace(run / "phase.txt")


def retain(run, name):
    marker = f"retain-{name}"
    phase(run, marker)
    deadline = time.monotonic() + 10
    while not (run / marker).exists():
        if time.monotonic() > deadline:
            raise RuntimeError(f"No post-GC sample for {name}")
        time.sleep(0.05)


def measure(run):
    phase(run, "idle")
    time.sleep(6)
    retain(run, "idle")
    phase(run, "shutdown")


def summary(run, name, rows, pauses):
    tick = sorted(int(r["tickNs"]) / 1e6 for r in rows)
    main = sorted(int(r["mainNs"]) / 1e6 for r in rows)
    p99 = math.ceil(len(tick) * 0.99) - 1
    start, end = int(rows[0]["fromMs"]), int(rows[-1]["toMs"])
    gc = [duration for at, duration in pauses if start < at <= end]
    retained = run / f"retain-{name}"

    def total(column):
        return sum(int(r[column]) for r in rows)

    return {
        "ticks": len(rows),
        "durationMs": end - start,
        "maxPlayers": max(int(r["players"]) for r in rows),
        "server": {
            "tickMeanMs": statistics.mean(tick), "tickP99Ms": tick[p99],
            "cpuMs": total("serverCpuNs") / 1e6, "allocatedBytes": total("serverBytes"),
            "gcPauses": len(gc), "gcPauseMs": sum(gc), "gcPauseMaxMs": max(gc, default=0),
            "retainedBytes": int(retained.read_text()) if retained.exists() else None,
        },
        "plugin": {
            "mainMeanMs": statistics.mean(main), "mainP99Ms": main[p99],
            "mainCalls": total("mainCalls"), "mainCpuMs": total("mainCpuNs") / 1e6,
            "mainAllocatedBytes": total("mainBytes"),
            "asyncMs": total("asyncNs") / 1e6, "asyncCalls": total("asyncCalls"),
            "pendingMax": max(int(r["pending"]) for r in rows),
        },
    }


def digest(path):
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def metadata(run):
    def git(*args):
        return subprocess.check_output(["git", *args], text=True).strip()

    cpu = platform.processor()
    if platform.system() == "Darwin":
        cpu = subprocess.check_output(["sysctl", "-n", "machdep.cpu.brand_string"], text=True).strip()
    elif Path("/proc/cpuinfo").exists():
        cpu = next((line.split(":")[-1].strip() for line in Path("/proc/cpuinfo").read_text().splitlines()
                    if line.startswith("model name")), cpu)
    return {
        "revision": git("rev-parse", "HEAD"), "dirty": bool(git("status", "--porcelain")),
        "pluginSha256": digest(run / "plugins/TitleManager.jar"),
        "paperSha256": digest(run / "paper.jar"),
        "bootstrap": [line.split("[bootstrap] ")[1] for line in (run / "console.log").read_text(
            errors="replace").splitlines() if "[bootstrap] " in line],
        "platform": platform.platform(), "cpu": cpu, "logicalCpus": os.cpu_count(),
        "launcherSha256": digest(run / "AppHost.java"),
        "serverSettingsSha256": digest(Path("server.properties")),
        "config": {p.name: digest(p) for p in (run / "plugins/TitleManager").glob("*.yml")},
        "players": int(os.environ["LOAD_TEST_PLAYERS"]),
    }


def report(run):
    phases = {}
    with (run / "ticks.csv").open() as ticks:
        for row in csv.DictReader(ticks):
            if not row["phase"].startswith("retain-"):
                phases.setdefault(row["phase"], []).append(row)
    if "idle" not in phases or not any(int(row["mainNs"]) for row in phases["setup"]):
        raise RuntimeError("Missing complete tick or diagnostics observations")
    gc = (run / "gc.log").read_text()
    pauses = [(int(at), float(duration)) for at, duration in
              re.findall(r"\[(\d+)ms\].*Pause .* ([\d.]+)ms", gc)]
    if "Pause Full (System.gc())" not in gc:
        raise RuntimeError("Missing explicit full collection for retained heap measurement")
    ticks = run.with_suffix(".csv")
    shutil.copyfile(run / "ticks.csv", ticks)
    result = {
        "metadata": metadata(run),
        "ticksFile": str(ticks),
        "phases": {name: summary(run, name, rows, pauses) for name, rows in phases.items()},
    }
    if os.environ["LOAD_TEST_JFR"] == "true":
        jfr = run.with_suffix(".jfr")
        shutil.copyfile(run / "server.jfr", jfr)
        subprocess.run(["jfr", "summary", jfr], check=True, stdout=subprocess.DEVNULL)
        result["jfr"] = str(jfr)
    path = run.with_suffix(".json")
    path.write_text(json.dumps(result, indent=2) + "\n")
    print(f"Performance report: {path}")
