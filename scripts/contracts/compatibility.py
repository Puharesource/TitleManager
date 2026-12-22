"""Record external JVM fixtures or replay a trusted archive against a new staged build."""

import argparse
import hashlib
import json
import shutil
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
PROPERTIES = dict(
    line.split("=", 1)
    for line in (ROOT / "gradle.properties").read_text().splitlines()
    if line.startswith("titleManager")
)


class Release:
    def __init__(self, gradle, root, version):
        self.root = root
        self.version = version
        self.plugin = root / f"build/release-assets/TitleManager-{version}.jar"
        self.gradle = [
            *gradle, f"-PtitleManagerJvmVersion={version}", f"-PtitleManagerCoreVersion={version}",
        ]
        self.external = [
            *self.gradle, f"-PtitleManagerPaperApiVersion={PROPERTIES['titleManagerPaperApiVersion']}",
            f"-Prepository={root / 'build/maven-repository'}", f"-PpluginJar={self.plugin}",
        ]

    def stage(self):
        # Only the two deliberately modified builds diverge from the reviewed API.
        abi = ["checkKotlinAbi"] if self.root == ROOT else []
        print("Staging", self.version, flush=True)
        subprocess.run([
            *self.gradle, "-p", self.root, *abi, "syncPublicMavenRepository", "preparePluginReleaseJar",
        ], check=True)

    def compile_examples(self, source, work):
        copy_sources(source, work)
        command = [*self.external, "--no-build-cache"]
        subprocess.run([
            *command, "-p", work / "consumer", ":animation:jvmJar", ":animation:jvmRun",
            ":conformance:jvmJar", ":conformance:jvmRun", ":bukkit:runPackaged",
        ], check=True)
        subprocess.run([
            *command, "-p", work / "embedded", "jar", "verifyArena", "verifyCoexistence",
        ], check=True)

    def replay_command(self, fixture, work):
        manifest = json.loads((fixture / "manifest.json").read_text())
        if manifest["files"] != fingerprints(fixture):
            raise SystemExit("Fixture contents changed")
        print(f"Replaying {manifest['version']} on {self.version}", flush=True)
        replay = work / "replay"
        shutil.copytree(HERE / "replay", replay, ignore=shutil.ignore_patterns("build", ".gradle"))
        return [*self.external, "-p", replay, f"-Pbinaries={fixture / 'jars'}"]

    def compare(self, fixture, work):
        subprocess.run([*self.replay_command(fixture, work), "check"], check=True)
        print("Unchanged binaries passed, recompiling original sources", flush=True)
        self.compile_examples(fixture, work / "recompiled")
        print("Original sources passed", flush=True)


def fingerprints(directory):
    return {
        str(path.relative_to(directory)): hashlib.sha256(path.read_bytes()).hexdigest()
        for path in sorted(directory.rglob("*"))
        if path.is_file() and path != directory / "manifest.json"
    }


def copy_sources(source, destination):
    for name in ("consumer", "embedded"):
        shutil.copytree(
            source / name, destination / name,
            ignore=shutil.ignore_patterns("build", ".gradle", ".kotlin", "node_modules"),
        )


def copy_signatures(source, destination):
    tracked = subprocess.check_output(
        ["git", "ls-files", "-z", "--", ":(glob)**/api/*.api"], cwd=source,
    )
    if not tracked:
        raise ValueError(f"No tracked API signatures in {source}")
    for path in tracked.decode().rstrip("\0").split("\0"):
        target = destination / path
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source / path, target)


def record(fixture, work, version):
    fixture.mkdir()
    copy_sources(HERE, fixture)
    copy_signatures(ROOT, fixture / "signatures")
    jars = fixture / "jars"
    jars.mkdir()
    for module in ("animation", "conformance", "bukkit"):
        (jar,) = (work / "consumer" / module / "build/libs").glob("*.jar")
        shutil.copy(jar, jars / f"{module}.jar")
    for jar in ("Arena.jar", "Arena-all.jar"):
        shutil.copy(work / "embedded/build/libs" / jar, jars)
    for project, runner in (("consumer/bukkit", "runner"), ("embedded", "verification")):
        subprocess.run([
            "jar", "cf", jars / f"{runner}.jar", "-C", work / project / "build/classes/java" / runner, ".",
        ], check=True)
    manifest = {"version": version, "files": fingerprints(fixture)}
    (fixture / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print("Recorded", version, fixture, flush=True)


def rehearse(gradle, work, reject):
    fixture = work / "fixture"
    record(fixture, work, PROPERTIES["titleManagerJvmVersion"])
    root = work / "candidate"
    # Change real sources only in the scratch build. Keep the staged distribution untouched.
    tracked = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT).decode()
    for path in tracked.split("\0"):
        if path and (ROOT / path).is_file():
            (root / path).parent.mkdir(parents=True, exist_ok=True)
            shutil.copy(ROOT / path, root / path)
    (titles,) = (root / "platforms/bukkit/titles/src/main").rglob("BukkitTitles.kt")
    (engine,) = (root / "engine/animation/src/commonMain").rglob("AnimationEngine.kt")
    show = "fun show(title: Title, tick: Long)"
    define = "fun define(name: String, content: RichText, stepMillis: Long)"
    titles.write_text(titles.read_text().replace(show, "fun show(title: Title) = show(title, 0)\n    " + show))
    engine.write_text(engine.read_text().replace(
        define, "fun define(name: String, content: RichText) = define(name, content, 50)\n    " + define,
    ))
    additive = Release(gradle, root, "3.0.0-compat-additive")
    additive.stage()
    for name, signature in (
        ("bukkit.titles.BukkitTitles", " show(dev.tarkan.titlemanager.minecraft.hud.title.Title);"),
        ("engine.animation.AnimationEngine", " define(java.lang.String, dev.tarkan.titlemanager.engine.text.RichText);"),
    ):
        output = subprocess.check_output([
            "javap", "-classpath", additive.plugin, f"dev.tarkan.titlemanager.{name}",
        ], text=True)
        if signature not in output:
            raise SystemExit(f"Missing packaged additive overload: {signature}")
    additive.compare(fixture, work / "additive")

    # Break the consumer's JVM descriptor and the engine's call into old providers.
    titles.write_text(titles.read_text().replace(show, '@JvmName("showAt") ' + show))
    engine.write_text(engine.read_text().replace("fun create(", "fun build(").replace(".provider.create(", ".provider.build("))
    broken = Release(gradle, root, "3.0.0-compat-incompatible")
    broken.stage()
    reject(
        [*broken.replay_command(fixture, work / "broken"), "--continue", "runEffects", "runInstalled", "runEmbedded"],
        "java.lang.AbstractMethodError", "AnimationEffect", "build",
        "java.lang.NoSuchMethodError", "BukkitTitles.show",
        ":runEffects FAILED", ":runInstalled FAILED", ":runEmbedded FAILED",
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true")
    parser.add_argument("--version", default=PROPERTIES["titleManagerJvmVersion"])
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--record", type=Path)
    mode.add_argument("--against", type=Path)
    args = parser.parse_args()
    gradle = [ROOT / "gradlew"]
    if args.offline:
        gradle.append("--offline")
    release = Release(gradle, ROOT, args.version)
    release.stage()
    with tempfile.TemporaryDirectory() as directory:
        work = Path(directory)
        if args.record:
            release.compile_examples(HERE, work)
            record(args.record.resolve(), work, release.version)
        else:
            fixture = args.against.resolve()
            release.compare(fixture, work)
            copy_signatures(ROOT, work / "signatures")
            result = subprocess.run([
                "git", "diff", "--no-index", fixture / "signatures", work / "signatures",
            ], check=False)
            if result.returncode:
                raise SystemExit("Review the release signature differences above. No reference was updated.")


if __name__ == "__main__":
    main()
