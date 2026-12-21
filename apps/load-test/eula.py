"""Minecraft EULA opt-in shared by the Paper launcher and live tests."""

import os
import subprocess
from pathlib import Path

LOAD_TEST_DIR = Path(__file__).resolve().parent


def accepted(directory=LOAD_TEST_DIR):
    override = os.getenv("ACCEPT_MINECRAFT_EULA")
    if override is not None:
        return override == "true"
    try:
        result = subprocess.run(
            ["git", "config", "--local", "--get", "titlemanager.acceptMinecraftEula"],
            check=False,
            cwd=directory,
            capture_output=True,
            text=True,
        )
    except FileNotFoundError:
        return False
    return result.returncode == 0 and result.stdout.strip() == "true"
