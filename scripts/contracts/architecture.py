"""Check the production project graph supplied by Gradle against ADR 0020."""

import argparse
import re
import subprocess
import sys
from collections import defaultdict
from graphlib import CycleError, TopologicalSorter
from pathlib import Path
from zipfile import ZipFile


def area(module):
    if module == ":modules:core":
        return "minecraft"  # Legacy Core exposes Minecraft text and animation conventions.
    if module.startswith((":modules:bukkit:", ":modules:nms:")):
        return "platforms:bukkit"
    if module.startswith((":modules:hud-", ":apps:hud-simulation", ":apps:load-test")):
        return "testing"
    parts = module.split(":")
    if parts[1] == "platforms":
        return ":".join(parts[1:3])
    if parts[1] in {"engine", "minecraft", "apps", "testing"}:
        return parts[1]
    sys.exit(f"Unclassified module {module}")


def allowed(source, target):
    if source == "testing":
        return True
    if source == "apps":
        return target not in {"apps", "testing"}
    return target in {source, "engine"} or (
        source.startswith("platforms:") and target == "minecraft"
    )


# Existing owners only. Remove entries as the four legacy splits are resolved.
LEGACY_SPLITS = {
    "dev.tarkan.titlemanager.bukkit.api": {":apps:bukkit-plugin", ":modules:bukkit:api"},
    "dev.tarkan.titlemanager.bukkit.diagnostics": {
        ":apps:bukkit-plugin", ":modules:bukkit:runtime-contracts",
    },
    "dev.tarkan.titlemanager.simulation": {
        ":apps:hud-simulation", ":modules:hud-paper", ":modules:hud-paper-json",
    },
    "dev.tarkan.titlemanager.nms.legacy": {
        ":modules:nms:legacy-common",
        *(
            f":modules:nms:legacy:v{version}"
            for version in (
                "1-8-r1", "1-8-r2", "1-8-r3", "1-9-r1", "1-9-r2", "1-10-r1",
                "1-11-r1", "1-12-r1", "1-13-r1", "1-13-r2", "1-14-r1", "1-15-r1", "1-16-r1",
            )
        ),
    },
}


def check_packages(graph):
    owners = defaultdict(set)
    for module in graph:
        root = Path(*module.split(":")[1:]) / "src"
        for source in root.rglob("*"):
            if source.suffix not in {".java", ".kt"}:
                continue
            if source.relative_to(root).parts[0].lower().endswith("test"):
                continue
            match = re.search(r"(?m)^\s*package\s+([\w.`]+)", source.read_text(encoding="utf-8"))
            if match:
                owners[match[1].replace("`", "")].add(module)
    for package, modules in owners.items():
        if len(modules) > 1 and not modules <= LEGACY_SPLITS.get(package, set()):
            sys.exit(f"Split package {package} in {sorted(modules)}")


def check_signatures(artifact):
    # Include dependencies within the same JAR, including generic bounds.
    result = subprocess.run(
        ["jdeps", "--api-only", "-verbose:class", "-filter:none", artifact],
        capture_output=True, text=True, check=True,
    )
    signatures = re.findall(r"(?m)^ +([\w.$]+) +-> +([\w.$]+)", result.stdout)
    if not signatures:
        sys.exit(f"No JVM API signatures found in {artifact}")
    for source, target in signatures:
        if ".internal." in source or not target.startswith("dev.tarkan.titlemanager."):
            continue
        if ".internal." in target:
            sys.exit(f"Internal type {target} in public signature of {source}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--module", action="append", nargs="+", required=True)
    parser.add_argument("--public", action="append", nargs=2, default=[])
    args = parser.parse_args()
    public = dict(args.public)
    graph = {module: deps for module, *deps in args.module}
    check_packages(graph)
    try:
        TopologicalSorter(graph).prepare()
    except CycleError as error:
        sys.exit("Dependency cycle " + " -> ".join(error.args[1]))
    for module, dependencies in graph.items():
        source = area(module)
        for target in dependencies:
            if not allowed(source, area(target)):
                sys.exit(f"Forbidden dependency {module} -> {target}")
            if module in public and target not in public:
                sys.exit(f"Unpublished dependency {target} of {module}")
    for module, artifact in public.items():
        if module == ":engine":
            with ZipFile(artifact) as archive:
                if any(name.endswith(".class") for name in archive.namelist()):
                    sys.exit(f"Aggregate must not contain JVM classes in {artifact}")
        else:
            check_signatures(artifact)


if __name__ == "__main__":
    main()
