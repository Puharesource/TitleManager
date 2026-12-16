"""Standard workload commands and completion requirements."""
import os
from pathlib import Path
import shutil
import time


def exercise(run, console, count, phase, retain):
    config = run / "plugins/TitleManager"
    shipped = run / "defaults"
    shutil.copytree(config / "animations", shipped / "animations")
    for path in config.glob("*.yml"):
        shutil.copyfile(path, shipped / path.name)

    def verify(name, command=None):
        phase(run, name)
        deadline = time.monotonic() + 20
        if command:
            # Ensure Paper attributes even a single-tick burst to this phase.
            while (run / "active-phase.txt").read_text() != name:
                if time.monotonic() > deadline:
                    raise RuntimeError(f"No Paper tick for {name}")
                time.sleep(0.005)
            print(command, file=console)
        while f"Checked {name} players={count}" not in (run / "clients.log").read_text().splitlines():
            try:
                os.kill(int((run / "clients.pid").read_text()), 0)
            except ProcessLookupError:
                raise RuntimeError(f"Client verification failed during {name}") from None
            if time.monotonic() > deadline:
                raise RuntimeError(f"Missing HUD verification during {name}")
            time.sleep(0.1)

    phase(run, "warmup")
    time.sleep(2)
    verify("steady")
    retain(run, "steady")
    for workload in ("static", "animated"):
        for path in (Path("fixtures") / workload).glob("*.yml"):
            shutil.copyfile(path, config / path.name)
        verify(f"reload-{workload}", "tm reload")
        verify(workload)
        retain(run, workload)
    verify("broadcast", "tm broadcast -fadein=5 -stay=20 -fadeout=5 Global")
    # Use distinct locations on the bedrock roof to avoid entity cramming.
    verify("world-change", "\n".join(
        f"minecraft:execute in minecraft:the_nether run minecraft:tp TM{i:04} {i % 16} 128 {i // 16}"
        for i in range(1, count // 2 + 1)))
    verify("world-broadcast", "tm abroadcast -world=world_nether Nether")
    phase(run, "diagnostics")
    print("tm diagnostics", file=console)
    deadline = time.monotonic() + 10
    while (run / "console.log").read_text(errors="replace").count("Mode: normal") < 2:
        if time.monotonic() > deadline:
            raise RuntimeError("Missing final TitleManager diagnostics")
        time.sleep(0.1)
    phase(run, "disconnect")


def validate(run, phases, results, count):
    log = (run / "clients.log").read_text().splitlines()
    names = {f"TM{i:04}" for i in range(1, count + 1)}
    joined = {line.split()[1] for line in log if line.startswith("Verified TM")}
    if joined != names or results["join"]["finalPlayers"] != count:
        raise RuntimeError("Incomplete welcome HUD checks")
    results["join"]["verifiedPlayers"] = len(joined)
    console = (run / "console.log").read_text(errors="replace")
    if console.count("TitleManager configuration reload complete") != 2 or "reload failed" in console:
        raise RuntimeError("Missing successful configuration reloads")
    for name in ("steady", "reload-static", "static", "reload-animated", "animated",
                 "broadcast", "world-change", "world-broadcast"):
        if (f"Checked {name} players={count}" not in log or not phases.get(name)
                or any(int(r["players"]) != count for r in phases[name])):
            raise RuntimeError(f"Incomplete workload: {name}")
        results[name]["verifiedPlayers"] = count
        results[name]["recipients"] = count // 2 if name.startswith("world-") else count
