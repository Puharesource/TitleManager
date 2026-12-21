"""Live workload commands and Standard completion requirements."""

import os
import shutil
import time
from pathlib import Path


def exercise(run, console, count, phase, retain):
    config = run / "plugins/TitleManager"
    shipped = run / "defaults"
    shutil.copytree(config / "animations", shipped / "animations")
    for path in config.glob("*.yml"):
        shutil.copyfile(path, shipped / path.name)

    # Each client checkpoint has a unique name. Read only new output on long runs.
    position = 0

    def wait_for(marker):
        nonlocal position
        deadline = time.monotonic() + 40
        with (run / "clients.log").open("rb") as log:
            log.seek(position)
            while True:
                line = log.readline()
                if line.endswith(b"\n"):
                    position = log.tell()
                    if line.startswith(marker.encode()):
                        return
                    continue
                log.seek(position)
                try:
                    os.kill(int((run / "clients.pid").read_text()), 0)
                except ProcessLookupError:
                    raise RuntimeError(
                        f"Client verification failed waiting for {marker}"
                    ) from None
                if time.monotonic() > deadline:
                    raise RuntimeError(f"Missing HUD verification for {marker}")
                time.sleep(0.1)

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
        wait_for(f"Checked {name} players={count} ")

    def change_world(name, offset):
        # Use distinct locations on the bedrock roof to avoid entity cramming.
        verify(
            name,
            "\n".join(
                f"minecraft:execute in minecraft:the_nether run minecraft:tp TM{offset + i:04} {i % 16} 128 {i // 16}"
                for i in range(1, count // 2 + 1)
            ),
        )

    def replace(name, source):
        for file in ("player-list.yml", "scoreboard.yml"):
            shutil.copyfile(source / file, config / file)
        verify(name, "tm reload")

    if os.environ["LOAD_TEST_PROFILE"] == "soak":
        for cycle in range(1, int(os.environ["LOAD_TEST_CYCLES"]) + 1):
            prefix = f"{cycle}-"
            phase(run, prefix + "join")
            wait_for(f"Ready {prefix}")
            phase(run, prefix + "warmup")
            time.sleep(2)
            verify(prefix + "steady")
            retain(run, prefix + "steady")
            replace(prefix + "reload-animated", Path("fixtures/animated"))
            change_world(prefix + "world-change", (cycle - 1) * count)
            replace(prefix + "reload-steady", shipped)
            phase(run, prefix + "disconnect")
            wait_for(f"Closed {prefix}")
            time.sleep(1)
            phase(run, prefix + "cleanup")
            time.sleep(3)
            retain(run, prefix + "cleanup")
        return

    phase(run, "warmup")
    time.sleep(2)
    verify("steady")
    retain(run, "steady")
    if os.environ["LOAD_TEST_PROFILE"] == "stress":
        phase(run, "disconnect")
        return
    for workload in ("static", "animated"):
        replace(f"reload-{workload}", Path("fixtures") / workload)
        verify(workload)
        retain(run, workload)
    verify("broadcast", "tm broadcast -fadein=5 -stay=20 -fadeout=5 Global")
    change_world("world-change", 0)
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
    if (
        console.count("TitleManager configuration reload complete") != 2
        or "reload failed" in console
    ):
        raise RuntimeError("Missing successful configuration reloads")
    for name in (
        "steady",
        "reload-static",
        "static",
        "reload-animated",
        "animated",
        "broadcast",
        "world-change",
        "world-broadcast",
    ):
        if (
            not any(line.startswith(f"Checked {name} players={count} ") for line in log)
            or not phases.get(name)
            or any(int(r["players"]) != count for r in phases[name])
        ):
            raise RuntimeError(f"Incomplete workload: {name}")
        results[name]["verifiedPlayers"] = count
        results[name]["recipients"] = count // 2 if name.startswith("world-") else count
