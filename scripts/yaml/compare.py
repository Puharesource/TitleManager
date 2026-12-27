"""Run #773 against an archived commit. Never patch the checkout or publish artifacts."""

import argparse
import json
import runpy
import shutil
import statistics
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
DISTRIBUTION = runpy.run_path(str(ROOT / ".github/scripts/distribution.py"))
JVM_PACKAGE = "org.snakeyaml.engine.v2"
KMP_PACKAGE = "it.krzeminski.snakeyaml.engine.kmp"


def run(*args, cwd=None, **options):
    return subprocess.run(args, cwd=cwd, check=True, **options)


def portable(work, gradle):
    project = work / "portable"
    tests = project / "src/commonTest/kotlin"
    tests.mkdir(parents=True)
    (project / "settings.gradle.kts").touch()
    shutil.copy(HERE / "portable.gradle.kts", project / "build.gradle.kts")
    for source in ["PortableTest.kt", "YamlWriter.kt"]:
        shutil.copy(HERE / source, tests)
    run(*gradle, "jvmTest", "jsNodeTest", cwd=project)


def build(work, revision, shared, gradle):
    work.mkdir()
    with tempfile.TemporaryFile() as archive:
        run("git", "archive", revision, cwd=ROOT, stdout=archive)
        archive.seek(0)
        run("tar", "-xf", "-", cwd=work, stdin=archive)
    plugin = work / "apps/bukkit-plugin"
    if shared:
        kotlin = plugin / "src/main/kotlin"
        for source in kotlin.rglob("*.kt"):
            text = source.read_text()
            if JVM_PACKAGE in text:
                source.write_text(text.replace(JVM_PACKAGE, KMP_PACKAGE))
        shutil.copy(HERE / "YamlWriter.kt", kotlin)
        run("git", "apply", "--no-index", HERE / "shared-engine.patch", cwd=work)
    return verify(work, gradle, shared)


def verify(work, gradle, shared):
    run(
        *gradle,
        "-I",
        ROOT / ".github/scripts/distribution.init.gradle",
        ":apps:bukkit-plugin:distributionInputs",
        ":apps:bukkit-plugin:test",
        ":apps:hud-simulation:test",
        "--tests",
        "*SidebarConversionTest",
        cwd=work,
    )
    (jar,) = (work / "build/release-assets").glob("TitleManager-*.jar")
    graph = json.loads((work / "build/reports/distribution.json").read_text())
    report = DISTRIBUTION["archive_report"](jar)
    jvm = report["packages"].get("org.snakeyaml", 0)
    kmp = any(dep.startswith("it.krzeminski:snakeyaml-") for dep in graph["shipped"])
    if bool(jvm) == shared or not kmp:
        raise RuntimeError(f"Unexpected YAML engines in {jar}")
    return jar, dict(graph, revision=work.name, **report)


def errors(jar, folder):
    folder.mkdir()
    messages = []
    for name, source, expected in [
        ("scoreboard.yml", "title: Hi\nunknown: true", "Unknown property 'unknown'"),
        ("config.yml", "scoreboard: [bad\n", "line 1, column 13"),
        ("config.yml", "scoreboard: true\nscoreboard: false\n", "duplicate key"),
    ]:
        file = folder / name
        file.write_text(source)
        command = ["java", "-jar", jar, folder, "--json"]
        result = subprocess.run(command, capture_output=True, check=False)
        errors = json.loads(result.stdout)["errors"]
        if (
            result.returncode != 1
            or expected not in str(errors)
            or file.read_text() != source
        ):
            raise RuntimeError(f"Unexpected validation result for {source}: {result}")
        messages.append(errors)
        file.unlink()
        if any(folder.iterdir()):
            raise RuntimeError("Validation wrote to the source directory")
    return messages


def compare(work, baseline, candidate):
    if errors(baseline, work / "before") != errors(candidate, work / "after"):
        raise RuntimeError("Validation messages differ")

    expected = None
    for pair in range(4):
        order = [baseline, candidate] if pair % 2 == 0 else [candidate, baseline]
        for jar in order:
            label = "current" if jar == baseline else "shared"
            folder = work / f"{label}-{pair}"
            folder.mkdir()
            command = ["java", "-ea", "-cp", jar, HERE / "Probe.java", folder]
            result = run(*command, stdout=subprocess.PIPE)
            files = {
                f.relative_to(folder): f.read_bytes()
                for f in folder.rglob("*")
                if f.is_file()
            }
            if expected is None:
                expected = files
                print(files[Path("defaults/scoreboard.yml")].decode())
            if files != expected:
                raise RuntimeError(f"Different files from {label} in pair {pair}")
            samples = [
                list(map(int, row.split())) for row in result.stdout.splitlines()
            ]
            if len(samples) != 21:
                raise RuntimeError("Incomplete samples")
            load, preview = (
                statistics.median(column) / 1e6 for column in zip(*samples)
            )
            print(
                f"{pair + 1} {label}: load {load:.3f} ms, preview {preview:.3f} ms",
                flush=True,
            )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("revision", nargs="?", default="HEAD")
    parser.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    command = ["git", "rev-parse", "--verify", args.revision + "^{commit}"]
    revision = run(*command, cwd=ROOT, stdout=subprocess.PIPE, text=True).stdout.strip()
    print("Comparing", revision, flush=True)
    with tempfile.TemporaryDirectory() as temp:
        work = Path(temp)
        gradle = [ROOT / "gradlew", "--max-workers=3"]
        if args.offline:
            gradle.append("--offline")
        portable(work, gradle)
        current, before = build(work / "current", revision, False, gradle)
        shared, after = build(work / "shared", revision, True, gradle)
        print(DISTRIBUTION["comparison"](before, after))
        compare(work, current, shared)


if __name__ == "__main__":
    main()
