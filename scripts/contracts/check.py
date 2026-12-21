"""Run ABI and architecture checks and test the distributions as an external build."""

import argparse
import json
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
        *gradle, "-p", consumer,
        f"-PtitleManagerJvmVersion={version}",
        f"-PtitleManagerCoreVersion={properties['titleManagerCoreVersion']}",
    ]
    # Standalone consumers must configure and run without Paper or the plugin JAR.
    subprocess.run(
        [
            *command, f"-Prepository={repository}", ":compileKotlinJs", ":jvmRun",
            ":animation:compileKotlinJs", ":animation:jvmRun", ":animation:verifyPortableDependencies",
            ":color:compileKotlinJs", ":color:jvmRun", ":color:verifyPortableDependencies",
            ":conformance:compileKotlinJs", ":conformance:jvmRun", ":conformance:verifyPortableDependencies",
            ":expressions:compileKotlinJs", ":expressions:jvmRun", ":expressions:verifyPortableDependencies",
            ":formatting:compileKotlinJs", ":formatting:jvmRun", ":formatting:verifyPortableDependencies",
            ":placeholder:compileKotlinJs", ":placeholder:jvmRun", ":placeholder:verifyPortableDependencies",
            ":playback:compileKotlinJs", ":playback:jvmRun", ":playback:verifyPortableDependencies",
            ":text:compileKotlinJs", ":text:jvmRun", ":text:verifyPortableDependencies",
            ":platform:compileKotlinJs", ":platform:jvmRun", ":platform:verifyPortableDependencies",
            ":sidebar:compileKotlinJs", ":sidebar:jvmRun", ":sidebar:verifyPortableDependencies",
            ":yaml:compileKotlinJs", ":yaml:jvmRun",
        ],
        cwd=ROOT, check=True,
    )
    bukkit = [
        *command, f"-PpluginJar={plugin}",
        f"-PtitleManagerPaperApiVersion={properties['titleManagerPaperApiVersion']}",
    ]
    subprocess.run([*bukkit, f"-Prepository={repository}", ":bukkit:runPackaged"], cwd=ROOT, check=True)

    embedded = work / "embedded"
    shutil.copytree(
        HERE / "embedded", embedded,
        ignore=shutil.ignore_patterns("build", ".gradle"),
    )
    subprocess.run(
        [
            *gradle, "-p", embedded, f"-Prepository={repository}",
            f"-PtitleManagerJvmVersion={version}",
            f"-PtitleManagerPaperApiVersion={properties['titleManagerPaperApiVersion']}",
            f"-PpluginJar={plugin}", "verifyArena", "verifyCoexistence",
        ],
        cwd=ROOT, check=True,
    )

    broken = work / "missing-core"
    shutil.copytree(repository, broken)
    shutil.rmtree(broken / GROUP / "titlemanager-core-jvm")
    reject(
        [*bukkit, f"-Prepository={broken}", ":bukkit:compileKotlin"],
        "Could not find dev.tarkan.titlemanager:titlemanager-core-jvm",
    )


def check_package(feature, exported_class, area="engine"):
    package = ROOT / f"{area}/{feature}/build/dist/js/productionLibrary"
    metadata = json.loads((package / "package.json").read_text())
    if metadata["name"] != f"@titlemanager/{feature}" or metadata["main"] != f"TitleManager-{area}-{feature}.mjs":
        sys.exit(f"Unexpected {feature} package entry point")
    if f"export declare class {exported_class} {{" not in (package / metadata["types"]).read_text():
        sys.exit(f"Missing TypeScript declarations for {exported_class}")
    for key in ("dependencies", "peerDependencies", "optionalDependencies", "bundledDependencies"):
        if metadata.get(key):
            sys.exit(f"Unexpected {feature} {key}: {metadata[key]}")
    subprocess.run(["node", HERE / f"{feature}.mjs"], cwd=ROOT, check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    gradle = [ROOT / "gradlew"]
    if args.offline:
        gradle.append("--offline")
    subprocess.run([sys.executable, HERE / "test_architecture.py"], check=True)
    subprocess.run(
        [
            *gradle, "checkArchitecture", "checkKotlinAbi", "syncPublicMavenRepository",
            ":engine:animation:jsNodeProductionLibraryDistribution",
            "preparePluginReleaseJar", ":engine:color:jsNodeProductionLibraryDistribution",
            ":engine:placeholder:jsNodeProductionLibraryDistribution",
            ":engine:playback:jsNodeProductionLibraryDistribution",
            ":minecraft:sidebar:allTests", ":minecraft:sidebar:jsNodeProductionLibraryDistribution",
            ":minecraft:yaml:allTests",
            ":minecraft:formatting:allTests", ":minecraft:formatting:jsNodeProductionLibraryDistribution",
            ":engine:text:jsNodeProductionLibraryDistribution", ":modules:core:verifyJsPackageMetadata",
        ],
        cwd=ROOT, check=True,
    )
    subprocess.run(["node", HERE / "minecraft-animations.mjs"], cwd=ROOT, check=True)
    check_package("animation", "Animation")
    check_package("color", "Gradient")
    check_package("text", "RichText")
    check_package("placeholder", "Evaluation")
    check_package("playback", "Content")
    check_package("sidebar", "SidebarDefinition", area="minecraft")
    check_package("formatting", "RichText", area="minecraft")
    with tempfile.TemporaryDirectory() as work:
        check_abi_failure(gradle, Path(work))
        check_consumer(gradle, Path(work))


if __name__ == "__main__":
    main()
