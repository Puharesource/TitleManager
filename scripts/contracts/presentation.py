"""Compare the published presentation engine in a JVM, Chromium and on macOS ARM64."""

import argparse
import difflib
import platform
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
WEBSITE = ROOT / "website"


def check(target, command, work, fixture="presentation", references=HERE):
    result = subprocess.run(command, cwd=work, stdout=subprocess.PIPE, encoding="utf-8", check=False)
    if result.returncode:
        sys.exit(f"{target} failed:\n{result.stdout}")
    reference = references / f"{fixture}.txt"
    expected = reference.read_text(encoding="utf-8")
    if expected != result.stdout:
        sys.exit("".join(difflib.unified_diff(
            expected.splitlines(True), result.stdout.splitlines(True), reference.name, target,
        )))
    print(f"{target} matched all {len(expected.splitlines())} {fixture} frames.", flush=True)


def check_browser(work):
    packages = work / "node_modules/@titlemanager"
    packages.mkdir(parents=True)
    for module in ["animation", "color"]:
        shutil.copytree(ROOT / f"engine/{module}/build/dist/js/productionLibrary", packages / module)
    shutil.copytree(ROOT / "minecraft/sidebar/build/dist/js/productionLibrary", packages / "sidebar")
    shutil.copy(HERE / "presentation.ts", work)
    shutil.copy(HERE / "sidebar.ts", work)
    subprocess.run([
        WEBSITE / "node_modules/.bin/tsc", "--strict", "--target", "es2022",
        "--module", "esnext", "--moduleResolution", "bundler", "presentation.ts", "sidebar.ts",
    ], cwd=work, check=True)
    for fixture in ("presentation", "sidebar"):
        check("Chromium", ["bun", WEBSITE / "verify-presentation.ts", work / f"{fixture}.js"], work, fixture)


def verify(work, native):
    gradle = [ROOT / "gradlew"]
    if native:
        gradle.append("-PverifyMacosArm64")
    repository = work / "repository"
    modules = ["animation", "color", "text", "placeholder", "playback"]
    tasks = [
        f":engine:{module}:publishAllPublicationsToPresentationRepository"
        for module in modules
    ]
    tasks.extend(
        f":minecraft:{module}:publishAllPublicationsToPresentationRepository"
        for module in ["annotations", "platform", "sidebar"]
    )
    tasks.append(":minecraft:sidebar:jsNodeProductionLibraryDistribution")
    tasks.extend(f":engine:{module}:jsNodeProductionLibraryDistribution" for module in ["animation", "color"])
    if native:
        tasks += [":engine:animation:macosArm64Test", ":engine:text:macosArm64Test"]
    subprocess.run([*gradle, f"-PpresentationRepository={repository}", *tasks], cwd=ROOT, check=True)

    consumer = work / "consumer"
    shutil.copytree(
        HERE / "consumer", consumer,
        ignore=shutil.ignore_patterns("build", ".gradle", ".kotlin", "node_modules"),
    )
    versions = [
        f"-P{line}" for line in (ROOT / "gradle.properties").read_text().splitlines()
        if line.startswith(("titleManagerCoreVersion=", "titleManagerJvmVersion="))
    ]
    command = [*gradle, "-q", "-p", consumer, f"-Prepository={repository}", *versions]
    check("JVM", [*command, ":presentation:verifyPortableDependencies", ":presentation:jvmRun"], work)
    if native:
        subprocess.run([*command, ":presentation:linkReleaseExecutableMacosArm64"], cwd=work, check=True)
        executable = consumer / "presentation/build/bin/macosArm64/releaseExecutable/presentation.kexe"
        check("macOS ARM64", [executable], work)
    check("JVM", [*command, ":sidebar:verifyPortableDependencies", ":sidebar:jvmRun"], work, "sidebar")
    check_browser(work)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jvm-browser", action="store_true", help="Run only the Linux CI subset.")
    args = parser.parse_args()
    if args.jvm_browser:
        print("macOS ARM64 excluded by --jvm-browser. Native verification remains required.", flush=True)
    elif (platform.system(), platform.machine()) != ("Darwin", "arm64"):
        sys.exit("macOS ARM64 unavailable. Run on Apple silicon or select --jvm-browser for partial evidence.")
    with tempfile.TemporaryDirectory() as work:
        verify(Path(work), not args.jvm_browser)


if __name__ == "__main__":
    main()
