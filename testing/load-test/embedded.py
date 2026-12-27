"""Opt-in live check of the external Arena example, alone and alongside TitleManager."""

import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

import run
from eula import accepted


def verify(server, arena, installed):
    port = run.prepare(server, installed)
    plugins = server / "plugins"
    shutil.copyfile(arena, plugins / "Arena.jar")
    console = server / "console.log"
    command = ["java", "-Xmx2G", "-jar", "paper.jar", "--nogui", "--nojline"]
    with (
        console.open("w") as log,
        subprocess.Popen(
            command,
            cwd=server,
            stdin=subprocess.PIPE,
            stdout=log,
            stderr=subprocess.STDOUT,
        ) as paper,
    ):
        (server / "paper.pid").write_text(str(paper.pid))
        try:
            run.await_output(server, 'For help, type "help"', 120)
            if installed:
                paper.stdin.write(b"tm diagnostics\n")
                paper.stdin.flush()
                run.await_output(server, "Mode: normal", 10)
            libraries = "build/install/load-test/lib/*"
            client = ["java", "-cp", libraries, "EmbeddedKt", str(port)]
            subprocess.run(client, check=True, timeout=20)
        finally:
            if paper.poll() is None:
                try:
                    paper.communicate(b"stop\n", timeout=45)
                except subprocess.TimeoutExpired:
                    paper.kill()
                    raise
    output = console.read_text(errors="replace")
    if paper.returncode or "Error occurred while" in output:
        raise RuntimeError("Paper plugin lifecycle failure")
    if (plugins / "Arena").exists() or (
        not installed and (plugins / "TitleManager").exists()
    ):
        raise RuntimeError("Unexpected plugin data directory")


def main():
    if len(sys.argv) != 3:
        sys.exit("Usage: python3 embedded.py ARENA_JAR TITLEMANAGER_JAR")
    if not accepted():
        sys.exit("See README.md for the Minecraft EULA prerequisite.")
    os.environ.update(LOAD_TEST_PROFILE="", LOAD_TEST_PLAYERS="", LOAD_TEST_JFR="false")
    for installed in (None, sys.argv[2]):
        with tempfile.TemporaryDirectory(dir=run.BUILD, prefix="arena-") as directory:
            server = Path(directory)
            log = server.with_suffix(".log")
            print(f"Installed TitleManager: {bool(installed)}, log: {log}")
            try:
                verify(server, sys.argv[1], installed)
            finally:
                if (server / "console.log").exists():
                    shutil.copyfile(server / "console.log", log)


if __name__ == "__main__":
    main()
