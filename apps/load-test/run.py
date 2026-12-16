"""Run from Gradle after the Minecraft EULA opt-in."""
import metrics
import hashlib
import os
from pathlib import Path
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import time
import urllib.request
import zipfile


BUILD = Path("build").resolve()
PAPER_SHA = "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1"
PAPER_URL = f"https://fill-data.papermc.io/v1/objects/{PAPER_SHA}/paper-1.21.11-133.jar"


def download(name, url, sha):
    cached = BUILD / name
    with tempfile.TemporaryDirectory(dir=BUILD) as directory:
        candidate = cached if cached.exists() else Path(directory) / name
        if candidate != cached:
            print(f"Downloading {name}")
            request = urllib.request.Request(url, headers={
                "User-Agent": "TitleManager/3.0 (https://github.com/Puharesource/TitleManager)"
            })
            with urllib.request.urlopen(request, timeout=60) as source, candidate.open("wb") as target:
                shutil.copyfileobj(source, target)
        with candidate.open("rb") as file:
            if hashlib.file_digest(file, "sha256").hexdigest() != sha:
                raise RuntimeError(f"SHA-256 mismatch for {name}. Remove any cached copy from {BUILD} and retry.")
        if candidate != cached:
            candidate.replace(cached)
    return cached


def prepare(run, plugin, config=None):
    paper = download("paper.jar", PAPER_URL, PAPER_SHA)
    with zipfile.ZipFile(paper) as archive:
        sha, url, name = archive.read("META-INF/download-context").decode().strip().split()
    (run / "cache").mkdir()
    shutil.copyfile(download(name, url, sha), run / "cache" / name)
    shutil.copyfile(paper, run / "paper.jar")
    (run / "plugins").mkdir()
    shutil.copyfile(plugin, run / "plugins/TitleManager.jar")
    if config:
        shutil.copytree(config, run / "plugins/TitleManager")
    for path in ["AppHost.java", "aspire.config.json"]:
        shutil.copyfile(path, run / path)
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    properties = Path("server.properties").read_text().replace("@PORT@", str(port))
    (run / "server.properties").write_text(properties)
    (run / "eula.txt").write_text("eula=true\n")
    os.mkfifo(run / "commands")
    metrics.prepare(run)
    return port


def await_output(run, marker, timeout):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        console = run / "console.log"
        if console.exists():
            log = console.read_text(errors="replace")
            if "started in safe mode" in log or "Error occurred while enabling TitleManager" in log:
                raise RuntimeError("TitleManager startup failed")
            if marker in log:
                return
            try:
                os.kill(int((run / "paper.pid").read_text()), 0)
            except ProcessLookupError:
                raise RuntimeError("Paper exited unexpectedly") from None
        time.sleep(0.25)
    raise RuntimeError(f"Timed out waiting for {marker!r}")


def clients(run, port, count, hold=0, verified=None):
    # Publish only once diagnostics have confirmed normal mode.
    request = run / "clients.tmp"
    profile = os.environ["LOAD_TEST_PROFILE"]
    request.write_text(f"{port}\n{count}\n{hold}\n{profile}\n")
    request.rename(run / "clients.start")
    log = run / "clients.log"
    deadline = time.monotonic() + 40 + hold
    try:
        while time.monotonic() < deadline:
            if log.exists():
                if verified and "All clients verified" in log.read_text(errors="replace").splitlines():
                    verified()
                    verified = None
                try:
                    os.kill(int((run / "clients.pid").read_text()), 0)
                except ProcessLookupError:
                    if "Clients complete" in log.read_text(errors="replace").splitlines():
                        return
                    raise RuntimeError("Client verification failed") from None
            time.sleep(0.1)
        raise RuntimeError(f"Timed out waiting for {count} clients")
    finally:
        if log.exists():
            print(log.read_text(errors="replace"))


def smoke(run, port):
    def aspire(*args, timeout=180):
        command = ["aspire", *args, "--non-interactive", "--apphost", "AppHost.java"]
        result = subprocess.run(command, cwd=run, timeout=timeout, capture_output=True, text=True)
        if result.returncode:
            sys.stderr.write(result.stdout + result.stderr)
            result.check_returncode()

    with open(os.open(run / "commands", os.O_RDWR), "w", buffering=1) as console:
        try:
            print("Starting isolated Aspire AppHost and Paper")
            aspire("start", "--isolated")
            aspire("wait", "paper", "--status", "up", "--timeout", "30")
            aspire("wait", "clients", "--status", "up", "--timeout", "30")
            await_output(run, 'For help, type "help"', 120)
            print("tm diagnostics", file=console)
            await_output(run, "Mode: normal", 10)
            print(f"Paper ready on 127.0.0.1:{port}, TitleManager active")
            if metrics.enabled():
                metrics.measure(run, port, clients, console)
            else:
                clients(run, port, 10)
        finally:
            try:
                if (run / "paper.pid").exists():
                    print("stop", file=console)
                    aspire("wait", "paper", "--status", "down", "--timeout", "45")
            finally:
                aspire("stop", timeout=60)


def main():
    if len(sys.argv) not in (3, 4) or sys.argv[2] != "true":
        sys.exit("Read https://aka.ms/MinecraftEULA and pass -PacceptMinecraftEula=true only if you accept.")
    profile = os.environ["LOAD_TEST_PROFILE"]
    if profile == "standard":
        if os.environ["LOAD_TEST_PLAYERS"] or len(sys.argv) == 4:
            sys.exit("Standard requires 100 players and shipped defaults. Omit loadTestPlayers and loadTestConfig.")
        os.environ["LOAD_TEST_PLAYERS"] = "100"
    elif profile:
        sys.exit(f"Unknown loadTestProfile: {profile}")
    BUILD.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=BUILD, prefix="run-") as directory:
        run = Path(directory)
        print(f"Isolated run: {run}")
        port = prepare(run, sys.argv[1], *sys.argv[3:])
        try:
            smoke(run, port)
            if metrics.enabled():
                metrics.report(run)
        finally:
            if (run / "console.log").exists():
                log = run.with_suffix(".log")
                shutil.copyfile(run / "console.log", log)
                print(f"Paper console: {log}")
                if sys.exc_info()[0]:
                    print(log.read_text(errors="replace")[-6000:])


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, signal.default_int_handler)
    main()
