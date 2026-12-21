"""Run ABI and architecture checks and test the distributions as an external build."""

import argparse
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
GROUP = Path("dev/tarkan/titlemanager")


def reject(command, *messages):
    result = subprocess.run(command, cwd=ROOT, capture_output=True, text=True, check=False)
    log = result.stdout + result.stderr
    if not result.returncode or not all(message in log for message in messages):
        sys.exit(f"Expected failure containing {messages}, got:\n{log}")
    print("Detected:", *messages, flush=True)


def check_abi_failure(gradle, work):
    # Compare production binaries with a disposable reference containing a removed type.
    reference = (ROOT / "modules/bukkit/api/api/api.api").read_text()
    (work / "api.api").write_text(
        reference + "public final class dev/tarkan/titlemanager/RemovedContract {\n}\n"
    )
    init = work / "probe.gradle"
    init.write_text("""gradle.beforeProject { project ->
    if (project.path == ":modules:bukkit:api") {
        project.afterEvaluate {
            project.kotlin.abiValidation.referenceDumpDir.set(project.file(project.probeDir))
        }
    }
}
""")
    reject(
        [*gradle, "-I", init, f"-PprobeDir={work}", ":modules:bukkit:api:checkKotlinAbi"],
        "ABI check failed", "RemovedContract",
    )


def check_consumer(gradle, work):
    consumer = work / "consumer"
    shutil.copytree(
        HERE / "consumer", consumer,
        ignore=shutil.ignore_patterns("build", ".gradle", ".kotlin", "node_modules"),
    )
    properties = dict(
        line.split("=", 1)
        for line in (ROOT / "gradle.properties").read_text().splitlines()
        if line.startswith("titleManager")
    )
    version = properties["titleManagerJvmVersion"]
    plugin = ROOT / f"build/release-assets/TitleManager-{version}.jar"
    repository = ROOT / "build/maven-repository"
    command = [
        *gradle, "-p", consumer, f"-PpluginJar={plugin}",
        f"-PtitleManagerJvmVersion={version}",
        f"-PtitleManagerCoreVersion={properties['titleManagerCoreVersion']}",
    ]
    subprocess.run(
        [*command, f"-Prepository={repository}", "compileKotlinJs", "jvmRun", ":bukkit:runPackaged"],
        cwd=ROOT, check=True,
    )

    broken = work / "missing-core"
    shutil.copytree(repository, broken)
    shutil.rmtree(broken / GROUP / "titlemanager-core-jvm")
    reject(
        [*command, f"-Prepository={broken}", ":bukkit:compileKotlin"],
        "Could not find dev.tarkan.titlemanager:titlemanager-core-jvm",
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    gradle = [ROOT / "gradlew"]
    if args.offline:
        gradle.append("--offline")
    subprocess.run([sys.executable, HERE / "test_architecture.py"], check=True)
    subprocess.run(
        [*gradle, "checkArchitecture", "checkKotlinAbi", "syncPublicMavenRepository", "preparePluginReleaseJar"],
        cwd=ROOT, check=True,
    )
    with tempfile.TemporaryDirectory() as work:
        check_abi_failure(gradle, Path(work))
        check_consumer(gradle, Path(work))


if __name__ == "__main__":
    main()
