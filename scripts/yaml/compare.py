"""Compare configuration loads and conversions using two standalone TitleManager JARs."""

import argparse
import json
import statistics
import subprocess
import tempfile
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent


def verify_engine(jar):
    with zipfile.ZipFile(jar) as archive:
        classes = [entry for entry in archive.namelist() if entry.endswith(".class")]
    if not any(
        "it/krzeminski/snakeyaml/engine/kmp/api/Load.class" in c for c in classes
    ):
        raise RuntimeError(f"Missing SnakeYAML Engine KMP in {jar}")
    for path in ["org/snakeyaml/", "org/yaml/snakeyaml/", "com/charleskorn/kaml/"]:
        if any(path in c for c in classes):
            raise RuntimeError(f"Unexpected {path} in {jar}")


def errors(jar, folder):
    folder.mkdir()
    messages = []
    for name, source, expected in [
        ("scoreboard.yml", "title: Hi\nunknown: true", "Unknown setting 'unknown'"),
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
            label = "before" if jar == baseline else "after"
            folder = work / f"{label}-{pair}"
            folder.mkdir()
            command = ["java", "-ea", "-cp", jar, HERE / "Probe.java", folder]
            result = subprocess.run(command, stdout=subprocess.PIPE, check=True)
            files = {
                f.relative_to(folder): f.read_bytes()
                for f in folder.rglob("*")
                if f.is_file()
            }
            if expected is None:
                expected = files
            if files != expected:
                raise RuntimeError(f"Different files from {label} in pair {pair}")
            samples = [
                list(map(int, row.split())) for row in result.stdout.splitlines()
            ]
            if len(samples) != 21:
                raise RuntimeError("Incomplete samples")
            load, preview, load_bytes, preview_bytes = (
                statistics.median(column) for column in zip(*samples)
            )
            print(
                f"{pair + 1} {label}: load {load / 1e6:.3f} ms ({load_bytes} B), "
                f"preview {preview / 1e6:.3f} ms ({preview_bytes} B)",
                flush=True,
            )
    print("All generated files and backups match byte for byte.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    verify_engine(args.candidate)
    print(
        f"JAR bytes: {args.baseline.stat().st_size} -> {args.candidate.stat().st_size}"
    )
    with tempfile.TemporaryDirectory() as temp:
        compare(Path(temp), args.baseline, args.candidate)


if __name__ == "__main__":
    main()
