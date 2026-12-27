"""Reproduce the #800 Standard control in memory, without writing Git objects."""

import hashlib
import os
import re
from pathlib import PurePosixPath

from scope import git

NAMES = {
    "scoreboard.yml": "sidebar.yml",
    "announcer.yml": "announcements.yml",
    "hooks.yml": "integrations.yml",
}
SOURCE = "apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/configuration/ConfigurationFiles.kt"
RESOURCES = "modules/bukkit/defaults/src/main/resources/"


def files(revision, *paths):
    entries = git("ls-tree", "-rz", revision, "--", *paths)
    result = {}
    for entry in entries.split("\0")[:-1]:
        info, path = entry.split("\t", 1)
        result[path] = info
    return result


def blob(revision, path):
    return git("cat-file", "blob", f"{revision}:{path}")


def verify_tree(target, candidate, control):
    if not re.fullmatch("[0-9a-f]{40}", control):
        raise ValueError("Supply the full matched control commit ID")
    if git("show", "-s", "--format=%P", control).strip() != target:
        raise ValueError("The matched control must be a direct child of the target")
    git("merge-base", "--is-ancestor", target, candidate)
    expected = files(target)
    expected.update(files(candidate, "testing/load-test", "testing/hud-client"))

    def edit(revision, path, replacements, suffix=""):
        source = blob(revision, path)
        for old, new in replacements.items():
            if old not in source:
                raise ValueError(f"Expected {old} in {revision}:{path}")
            source = source.replace(old, new)
        digest = git("hash-object", "--stdin", input=os.fsencode(source + suffix))
        expected[path] = expected[path].rsplit(" ", 1)[0] + " " + digest.strip()

    edit(
        candidate,
        "testing/hud-client/build.gradle.kts",
        {":minecraft:core": ":modules:core"},
    )
    edit(
        target,
        "build.gradle.kts",
        {
            ":apps:load-test:installDist": ":testing:load-test:installDist",
            'workingDir("apps/load-test")': 'workingDir("testing/load-test")',
        },
    )
    edit(
        target,
        "settings.gradle.kts",
        {},
        '\ninclude("testing:hud-client")\ninclude("testing:load-test")\n',
    )
    edit(target, SOURCE, NAMES)
    for folder in ("DefaultConfigs/", "LegacyConfigs/"):
        for old, new in NAMES.items():
            if folder == "LegacyConfigs/" and old == "hooks.yml":
                continue
            expected[RESOURCES + folder + new] = expected.pop(RESOURCES + folder + old)
    if expected != files(control):
        raise ValueError("Control tree differs from the approved #800 recipe")


def file_digest(revision, path):
    return hashlib.sha256(os.fsencode(blob(revision, path))).hexdigest()


def verify_inputs(revision, directory, metadata):
    def digest(path):
        return file_digest(revision, directory + path)

    paths = [path.removeprefix(directory) for path in files(revision, directory)]
    scripts = ["run.py", "eula.py", "standard.py", "metrics.py", "build.gradle.kts"]
    scripts.extend(
        p
        for p in paths
        if re.fullmatch(r"(src/main/kotlin/[^/]+\.kt|probe/[^/]+\.java)", p)
    )
    fixtures = {
        path.removeprefix("fixtures/"): digest(path)
        for path in paths
        if path.startswith("fixtures/") and path.endswith(".yml")
    }
    if (
        metadata["workload"] != {path: digest(path) for path in scripts}
        or metadata["fixtures"] != fixtures
        or metadata["launcherSha256"] != digest("AppHost.java")
        or metadata["serverSettingsSha256"] != digest("server.properties")
    ):
        raise ValueError(f"Standard scripts or fixtures do not match {revision}")

    # A fresh install creates a unified Welcome instead of the two split files.
    defaults = RESOURCES + "DefaultConfigs/"
    animations = RESOURCES + "DefaultAnimations/"
    generated = {}
    for path in files(revision, defaults, animations):
        name = PurePosixPath(path).name
        if name in ("welcome-actionbar.yml", "welcome-title.yml"):
            continue
        key = "animations/" + name if path.startswith(animations) else name
        generated[key] = file_digest(revision, path)
    if generated != metadata["config"]:
        raise ValueError(f"Standard generated config does not match {revision}")


def compare_inputs(target, control):
    original = target.copy()
    for section in ("config", "fixtures"):
        renamed = {}
        for file, digest in target[section].items():
            path = PurePosixPath(file)
            mapped = str(path.with_name(NAMES.get(path.name, path.name)))
            if mapped in renamed:
                raise ValueError(f"Duplicate {section} file {mapped}")
            renamed[mapped] = digest
        if renamed != control[section] or renamed == target[section]:
            raise ValueError(f"Expected only filename changes in Standard {section}")
        original[section] = renamed
    if not NAMES.keys() <= target["config"].keys():
        raise ValueError("Missing original Standard configuration files")
    for key in ("revision", "pluginSha256", "workload"):
        original[key] = control[key]
    if original != control:
        raise ValueError("Standard control changed the original environment")
