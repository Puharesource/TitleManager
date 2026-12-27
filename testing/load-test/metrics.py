"""Collect server and client measurements for isolated load-test runs."""

import csv
import hashlib
import json
import math
import os
import platform
import re
import shutil
import statistics
import subprocess
import time
from pathlib import Path

import standard


def enabled():
    return bool(os.environ.get("LOAD_TEST_PLAYERS"))


def prepare(run):
    (run / "server.args").write_text("")
    if os.environ["LOAD_TEST_JFR"] == "true" and not enabled():
        raise ValueError("Specify -PloadTestPlayers with -PloadTestJfr")
    if not enabled():
        return
    if not 0 <= int(os.environ["LOAD_TEST_PLAYERS"]) <= 1000:
        raise ValueError("loadTestPlayers must be in 0..1000")
    subprocess.run(
        ["javac", "-d", run / "classes", *Path("probe").glob("*.java")], check=True
    )
    (run / "manifest").write_text(
        "Premain-Class: loadtest.Agent\nBoot-Class-Path: probe.jar\n"
    )
    subprocess.run(
        ["jar", "cfm", "probe.jar", "manifest", "-C", "classes", "."],
        cwd=run,
        check=True,
    )
    args = "-javaagent:probe.jar\n-Xlog:gc:file=gc.log:uptimemillis\n"
    if os.environ["LOAD_TEST_PROFILE"] == "soak":
        args += "-Dloadtest.soak=true\n"
    if os.environ["LOAD_TEST_PROFILE"] == "stress":
        args += "-Xmx5G\n"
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


def measure(run, port, clients, console):
    def verified():
        phase(run, "warmup")
        time.sleep(2)
        phase(run, "steady")
        time.sleep(6)
        retain(run, "steady")
        phase(run, "disconnect")

    if os.environ["LOAD_TEST_PROFILE"] == "stress":
        print("minecraft:gamerule minecraft:respawn_radius 128", file=console)
    time.sleep(4)
    phase(run, "idle")
    time.sleep(6)
    retain(run, "idle")
    count = int(os.environ["LOAD_TEST_PLAYERS"])
    if count:
        profile = os.environ["LOAD_TEST_PROFILE"]
        phase(run, "1-join" if profile == "soak" else "join")
        if profile:
            clients(
                run,
                port,
                count,
                hold=240,
                verified=lambda: standard.exercise(run, console, count, phase, retain),
            )
        else:
            clients(run, port, count, hold=9, verified=verified)
        if profile != "soak":
            time.sleep(1)
            retain(run, "disconnect")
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
        "finalPlayers": int(rows[-1]["players"]),
        "server": {
            "tickMeanMs": statistics.mean(tick),
            "tickP99Ms": tick[p99],
            "cpuMs": total("serverCpuNs") / 1e6,
            "allocatedBytes": total("serverBytes"),
            "gcPauses": len(gc),
            "gcPauseMs": sum(gc),
            "gcPauseMaxMs": max(gc, default=0),
            "retainedBytes": int(retained.read_text()) if retained.exists() else None,
        },
        "plugin": {
            "mainMeanMs": statistics.mean(main),
            "mainP99Ms": main[p99],
            "mainCalls": total("mainCalls"),
            "mainCpuMs": total("mainCpuNs") / 1e6,
            "mainAllocatedBytes": total("mainBytes"),
            "asyncMs": total("asyncNs") / 1e6,
            "asyncCalls": total("asyncCalls"),
            "pendingMax": max(int(r["pending"]) for r in rows),
            "pendingFinal": int(rows[-1]["pending"]),
        },
    }


def digest(path):
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def metadata(run):
    def git(*args):
        return subprocess.check_output(["git", *args], text=True).strip()

    config = (
        run / "defaults"
        if (run / "defaults").exists()
        else run / "plugins/TitleManager"
    )
    workload = [
        Path(name)
        for name in (
            "run.py",
            "eula.py",
            "metrics.py",
            "standard.py",
            "build.gradle.kts",
        )
    ]
    workload.extend(sorted(Path("src/main/kotlin").glob("*.kt")))
    workload.extend(sorted(Path("probe").glob("*.java")))
    cpu = platform.processor()
    if platform.system() == "Darwin":
        cpu = subprocess.check_output(
            ["sysctl", "-n", "machdep.cpu.brand_string"], text=True
        ).strip()
    elif Path("/proc/cpuinfo").exists():
        cpu = next(
            (
                line.split(":")[-1].strip()
                for line in Path("/proc/cpuinfo").read_text().splitlines()
                if line.startswith("model name")
            ),
            cpu,
        )
    log = (run / "console.log").read_text(errors="replace")
    probes = sorted(set(re.findall(r"Probe installed (\S+)", log)))
    if len(probes) != 6:
        raise RuntimeError(
            f"Missing Paper or TitleManager instrumentation. Active probes: {probes}"
        )
    return {
        "probes": probes,
        "revision": git("rev-parse", "HEAD"),
        "dirty": bool(git("status", "--porcelain")),
        "pluginSha256": digest(run / "plugins/TitleManager.jar"),
        "paperSha256": digest(run / "paper.jar"),
        "bootstrap": [
            line.split("[bootstrap] ")[1]
            for line in log.splitlines()
            if "[bootstrap] " in line
        ],
        "hostSha256": hashlib.sha256(platform.node().encode()).hexdigest(),
        "physicalMemoryBytes": os.sysconf("SC_PHYS_PAGES") * os.sysconf("SC_PAGE_SIZE"),
        "workload": {str(p): digest(p) for p in workload},
        "platform": platform.platform(),
        "cpu": cpu,
        "logicalCpus": os.cpu_count(),
        "launcherSha256": digest(run / "AppHost.java"),
        "serverSettingsSha256": digest(Path("server.properties")),
        "config": {
            str(p.relative_to(config)): digest(p)
            for p in sorted(config.rglob("*"))
            if p.suffix in (".yml", ".txt")
        },
        "fixtures": {
            str(p.relative_to("fixtures")): digest(p)
            for p in sorted(Path("fixtures").rglob("*.yml"))
        }
        if os.environ["LOAD_TEST_PROFILE"]
        else {},
        "profile": os.environ["LOAD_TEST_PROFILE"] or "measured",
        "players": int(os.environ["LOAD_TEST_PLAYERS"]),
    }


def client_summary(run, count):
    if not count:
        return {"hudPackets": 0, "hudBytes": 0}
    log = (run / "clients.log").read_text(errors="replace")
    hud = re.findall(r"HUD received \w+ packets=(\d+) bytes=(\d+)", log)
    usage = re.search(
        r"Client JVM cpuNs=(\d+) allocatedBytes=(\d+) heapBytes=(\d+)", log
    )
    if len(hud) != count or not usage or "Clients complete" not in log:
        raise RuntimeError("Incomplete client measurements")
    return {
        "hudPackets": sum(int(n) for n, _ in hud),
        "hudBytes": sum(int(size) for _, size in hud),
        "cpuMs": int(usage[1]) / 1e6,
        "allocatedBytes": int(usage[2]),
        "heapBytes": int(usage[3]),
    }


def report(run):
    phases = {}
    with (run / "ticks.csv").open() as ticks:
        for row in csv.DictReader(ticks):
            if not row["phase"].startswith("retain-"):
                phases.setdefault(row["phase"], []).append(row)
    count = int(os.environ["LOAD_TEST_PLAYERS"])
    cycles = int(os.environ["LOAD_TEST_CYCLES"] or "1")
    if (
        count
        and cycles == 1
        and (
            "steady" not in phases
            or any(int(r["players"]) != count for r in phases["steady"])
        )
    ):
        raise RuntimeError("Unexpected player count during steady state")
    if "idle" not in phases or not any(int(row["mainNs"]) for row in phases["setup"]):
        raise RuntimeError("Missing complete tick or diagnostics observations")
    gc = (run / "gc.log").read_text()
    pauses = [
        (int(at), float(duration))
        for at, duration in re.findall(r"\[(\d+)ms\].*Pause .* ([\d.]+)ms", gc)
    ]
    if (
        count
        and cycles == 1
        and (
            "disconnect" not in phases or int(phases["disconnect"][-1]["players"]) != 0
        )
    ):
        raise RuntimeError("Missing complete disconnect observations")
    if gc.count("Pause Full (System.gc())") < len(list(run.glob("retain-*"))):
        raise RuntimeError(
            "Missing explicit full collection for retained heap measurement"
        )
    ticks = run.with_suffix(".csv")
    shutil.copyfile(run / "ticks.csv", ticks)
    result = {
        "metadata": metadata(run),
        "clients": client_summary(run, count * cycles),
        "ticksFile": str(ticks),
        "phases": {
            name: summary(run, name, rows, pauses) for name, rows in phases.items()
        },
    }
    if os.environ["LOAD_TEST_PROFILE"] in ("stress", "soak"):
        scale_report(run, result, phases, count, cycles)
    if os.environ["LOAD_TEST_PROFILE"] == "standard":
        standard.validate(run, phases, result["phases"], count)
    if os.environ["LOAD_TEST_JFR"] == "true":
        jfr = run.with_suffix(".jfr")
        shutil.copyfile(run / "server.jfr", jfr)
        subprocess.run(["jfr", "summary", jfr], check=True, stdout=subprocess.DEVNULL)
        result["jfr"] = str(jfr)
    path = run.with_suffix(".json")
    path.write_text(json.dumps(result, indent=2) + "\n")
    print(f"Performance report: {path}")


def scale_report(run, result, phases, count, cycles):
    log = (run / "clients.log").read_text()
    result["clients"].update(generator_health(log))
    if result["clients"]["maxLagMs"] is None:
        raise RuntimeError("Missing generator measurements")
    volumes = {
        name: (int(players), int(packets), int(size))
        for name, players, packets, size in re.findall(
            r"Checked ([\w-]+) players=(\d+) packets=(\d+) bytes=(\d+)", log
        )
    }
    results = result["phases"]
    if result["clients"]["verifiedSessions"] != count * cycles:
        raise RuntimeError("Incomplete welcome HUD checks")
    for cycle in range(1, cycles + 1):
        prefix = f"{cycle}-" if cycles > 1 else ""
        join = results[prefix + "join"]
        if join["finalPlayers"] != count:
            raise RuntimeError(f"Incomplete join: {prefix}")
        join["verifiedPlayers"] = count
        checks = ["steady"]
        if prefix:
            checks.extend(["reload-animated", "world-change", "reload-steady"])
        for check in checks:
            name = prefix + check
            if (
                not phases.get(name)
                or name not in volumes
                or volumes[name][0] != count
                or any(int(r["players"]) != count for r in phases[name])
            ):
                raise RuntimeError(f"Incomplete workload: {name}")
            results[name].update(
                verifiedPlayers=count,
                hudPackets=volumes[name][1],
                hudBytes=volumes[name][2],
            )
        if results[prefix + "disconnect"]["finalPlayers"] != 0:
            raise RuntimeError(f"Incomplete disconnect: {prefix}")
    if cycles == 1:
        return
    console = (run / "console.log").read_text(errors="replace")
    if (
        console.count("TitleManager configuration reload complete") != 2 * cycles
        or "reload failed" in console
    ):
        raise RuntimeError("Missing successful configuration reloads")
    result["metadata"]["cycles"] = cycles
    result["growth"] = {}
    for population in ("steady", "cleanup"):
        for cycle in range(1, cycles + 1):
            name = f"{cycle}-{population}"
            sample = results[name]
            if population == "cleanup" and sample["maxPlayers"]:
                raise RuntimeError(f"Unexpected players during {name}")
            sample["resources"] = json.loads(
                (run / f"resources-{name}.json").read_text()
            )
            sample["resources"]["retainedBytes"] = sample["server"]["retainedBytes"]
            if population == "cleanup":
                sample["resources"]["retainedPlayerCount"] = len(
                    sample["resources"]["retainedPlayers"]
                )
        first = results[f"1-{population}"]["resources"]
        last = results[f"{cycles}-{population}"]["resources"]
        result["growth"][population] = {
            key: last[key] - first[key] for key in first if isinstance(first[key], int)
        }


def generator_health(log):
    lag = max(map(int, re.findall(r"Generator lagMs=(\d+)", log)), default=None)
    return {
        "maxLagMs": lag,
        "saturated": lag > 500 if lag is not None else None,
        "verifiedSessions": log.count("Verified TM"),
    }


def incomplete(run, error):
    log = run / "clients.log"
    path = run.with_suffix(".incomplete.json")
    result = {
        "status": "incomplete",
        "error": str(error),
        "profile": os.environ["LOAD_TEST_PROFILE"],
        "players": int(os.environ["LOAD_TEST_PLAYERS"]),
        "cycles": int(os.environ["LOAD_TEST_CYCLES"] or "1"),
        "clients": generator_health(
            log.read_text(errors="replace") if log.exists() else ""
        ),
    }
    if (run / "ticks.csv").exists():
        ticks = run.with_suffix(".csv")
        shutil.copyfile(run / "ticks.csv", ticks)
        result["ticksFile"] = str(ticks)
    path.write_text(json.dumps(result, indent=2) + "\n")
    print(f"Incomplete workload: {path}")
