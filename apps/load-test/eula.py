"""Minecraft EULA opt-in shared by the Paper launcher and live tests."""

import os
import subprocess
from pathlib import Path


def accepted(directory=Path(__file__).resolve().parent):
    override = os.getenv("ACCEPT_MINECRAFT_EULA")
    if override is not None:
        return override == "true"
    try:
        result = subprocess.run(
            ["git", "config", "--local", "--get", "titlemanager.acceptMinecraftEula"],
            cwd=directory,
            capture_output=True,
            text=True,
        )
    except FileNotFoundError:
        return False
    return result.returncode == 0 and result.stdout.strip() == "true"
