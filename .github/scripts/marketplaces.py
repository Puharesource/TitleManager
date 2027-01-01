"""Publish a verified TitleManager release to one enabled destination."""

import hashlib
import json
import os
import re
import sys
from dataclasses import dataclass, replace
from http.client import HTTPException
from pathlib import Path
from urllib.parse import quote

from github_release import GITHUB, REPO, download, public_release
from marketplace_api import (
    HANGAR,
    Receipts,
    Rejected,
    hangar_auth,
    numeric_id,
    request,
    require,
)
from release_notes import bbcode, entry

MODRINTH = "api.modrinth.com"
CURSEFORGE = "minecraft.curseforge.com"
VOXEL = "api.voxel.shop"
PROJECTS = {
    "hangar": "TitleManager",
    "modrinth": "AVDMhFDU",
    "curseforge": "1917511",
    "voxel-shop": "21181",
}
PLATFORMS = ("Bukkit", "Spigot", "Paper")
GUIDE = Path("skills/titlemanager-minecraft-config/references/configuration.md")
SNAPSHOT = re.compile(r"snapshot-[0-9a-f]{7}")
TAG = re.compile(r"v3\.[0-9]+\.[0-9]+(?:-(alpha|beta)\.[0-9]+)?")


def version_key(value):
    return tuple(map(int, value.split(".")))


def minecraft_range(properties):
    bounds = re.search(
        r"^titleManagerSupportedMinecraftVersions=([0-9.]+)-([0-9.]+)$",
        properties,
        re.MULTILINE,
    )
    require(bounds, "Missing release compatibility range.")
    return bounds.groups()


def compatibility(properties, guide):
    # The generated server selector table enumerates real patches, including older
    # versions with partial HUD support. Bound it by the release tag on retries.
    lower, upper = minecraft_range(properties)
    table = guide.partition("## Minecraft compatibility\n")[2]
    rows = table.partition("| Server versions |")[2].split("\n\n", 1)[0].splitlines()
    require(rows, "Missing server selector results.")
    # Older release tags have no support column. Preserve their original version lists.
    classified = rows[0].endswith(" Support |")
    require(
        classified or rows[0].strip() == "Player list | Actionbar | Colour |",
        "Unknown server selector table.",
    )
    versions = {}
    for row in rows[2:]:
        cells = row.strip("| ").split(" | ")
        level = cells[-1] if classified else None
        if classified:
            require(
                level in ("Full", "Partial", "Unsupported"), "Unknown support level."
            )
        for version in cells[0].split(", "):
            require(
                version not in versions, f"Duplicate selector result for {version}."
            )
            versions[version] = level
    require(
        {lower, upper} <= versions.keys(),
        "Compatibility table does not cover the release range.",
    )
    return {
        v: versions[v]
        for v in sorted(versions, key=version_key)
        if version_key(lower) <= version_key(v) <= version_key(upper)
    }


def server_evidence(properties):
    # Historical tags predate packaged verification. Preserve their original metadata.
    return re.search(r"^titleManagerServerEvidence=(.+)$", properties, re.MULTILINE)


def verified_builds(properties, guide, read):
    source = server_evidence(properties)
    if not source:
        return {}
    levels = compatibility(properties, guide)
    verified = {"Spigot": {}, "Paper": {}}
    seen = set()
    for row in json.loads(read(source[1]))["servers"]:
        if row["result"] != "delivered":
            continue
        family, runtime, version = row["server"], row["java"], row["version"]
        key = family, runtime, version
        require(
            family in verified and key not in seen and levels.get(version) in ("Full", "Partial"),
            f"Invalid server verification: {key}",
        )
        seen.add(key)
        group = runtime, row.get("launch", "")
        verified[family].setdefault(group, []).append(version)
    for family, groups in verified.items():
        require(groups, f"No verified {family} builds.")
        for (runtime, launch), versions in groups.items():
            line = f"Verified {family} builds on Java {runtime} for Minecraft {', '.join(versions)}."
            if launch:
                line += " " + launch
            require(line in guide.splitlines(), f"Stale {family} verification.")
    return verified


def supported(properties, guide, read=None):
    # Flat catalogs cannot express per-host versions or nonstandard launch steps.
    verified = verified_builds(properties, guide, read)
    if verified:
        versions = {v for (_, launch), rows in verified["Paper"].items() if not launch for v in rows}
        require(versions, "No verified Paper builds with standard startup.")
        return sorted(versions, key=version_key)
    return [
        v
        for v, level in compatibility(properties, guide).items()
        if level != "Unsupported"
    ]


@dataclass(frozen=True)
class Release:
    tag: str
    channel: str
    notes: str
    digest: str
    jar: bytes
    versions: list[str]
    snapshot_version: str = ""
    platforms: tuple[str, ...] = PLATFORMS

    @property
    def version(self):
        if self.channel == "snapshot":
            return f"{self.snapshot_version}+{self.tag.removeprefix('snapshot-')}"
        return self.tag[1:]

    @property
    def filename(self):
        return f"TitleManager-{self.snapshot_version or self.version}.jar"

    @property
    def url(self):
        return f"{GITHUB}/releases/download/{self.tag}/{self.filename}"

    @property
    def title(self):
        return f"TitleManager {self.version}"

    def compatible(self, catalog):
        omitted = [v for v in self.versions if v not in catalog]
        if omitted:
            print("Unavailable Minecraft versions: " + ", ".join(omitted))
        included = [catalog[v] for v in self.versions if v in catalog]
        require(included, "No supported Minecraft versions in the destination catalog.")
        return included


def read_release(tag, preview=False, allow_snapshot=False):
    match = TAG.fullmatch(tag)
    snapshot = allow_snapshot and SNAPSHOT.fullmatch(tag)
    require(match or snapshot, "Expected a numbered 3.x tag or a Hangar snapshot.")
    channel = "snapshot" if snapshot else match[1] or "release"

    def read(path):
        if preview:
            return Path(path).read_text(encoding="utf-8")
        return download(
            f"https://raw.githubusercontent.com/{REPO}/{tag}/{path}"
        ).decode()

    properties = read("gradle.properties")
    version = tag[1:]
    if snapshot:
        declared = re.search(
            r"^titleManagerJvmVersion=(3\.\d+\.\d+-SNAPSHOT)$", properties, re.MULTILINE
        )
        require(declared, "Missing snapshot version at tag.")
        version = declared[1]
    if preview:
        notes = "Snapshot preview" if snapshot else entry(read("CHANGELOG.md"), version)
        digest, jar = "", b""
    else:
        url = f"{GITHUB}/releases/download/{tag}/TitleManager-{version}.jar"
        notes, digest, jar = public_release(tag, url, prerelease=channel != "release")
    return Release(
        tag,
        channel,
        notes,
        digest,
        jar,
        supported(properties, read(GUIDE), read),
        version if snapshot else "",
        ("Paper",) if server_evidence(properties) else PLATFORMS,
    )


def hangar_metadata(release, catalog):
    file = {"platforms": ["PAPER"]}
    if len(release.jar) > 10_000_000:
        file["externalUrl"] = release.url
    dependencies = [
        {
            "name": name,
            "platform": "PAPER",
            "required": False,
            "externalUrl": f"https://www.spigotmc.org/resources/{slug}/",
        }
        for name, slug in [
            ("PlaceholderAPI", "placeholderapi.6245"),
            ("Vault", "vault.34315"),
        ]
    ]
    return {
        "version": release.version,
        "channel": release.channel.capitalize(),
        "description": release.notes,
        "files": [file],
        "platformDependencies": {"PAPER": release.compatible(catalog)},
        "pluginDependencies": {"PAPER": dependencies},
    }


def hangar(project, token, release):
    auth = hangar_auth(token)
    base = f"/api/v1/projects/{project}"
    path = f"{base}/versions/{quote(release.version, safe='')}"
    existing = request(HANGAR, path, auth, allow_missing=True)

    def verify(row):
        paper = row["downloads"]["PAPER"]
        info = paper["fileInfo"]
        require(
            row["name"] == release.version
            and row["channel"]["name"] == release.channel.capitalize()
            and (
                (not info and paper["externalUrl"] == release.url)
                or (
                    not paper["externalUrl"]
                    and info
                    and info["sha256Hash"].lower() == release.digest
                )
            ),
            "Hangar channel or file conflict. Review the existing version.",
        )

    if existing is not None:
        verify(existing)
        return "Skipped verified Hangar version " + release.version
    rows = request(HANGAR, "/api/v1/platforms/PAPER/versions")
    catalog = {v: v for row in rows for v in [row["version"], *row["subVersions"]]}
    payload = hangar_metadata(release, catalog)
    linked = "externalUrl" in payload["files"][0]
    upload = (
        {"versionUpload": json.dumps(payload)},
        release.filename,
        None if linked else release.jar,
        "files",
    )
    request(HANGAR, base + "/upload", auth, upload=upload)
    verify(request(HANGAR, path, auth))
    return "Verified Hangar " + (
        "GitHub link (JAR exceeds 10 MB)" if linked else "hosted JAR"
    )


def metadata(site, project, release, catalog):
    if site == "hangar":
        return hangar_metadata(release, catalog)
    if site == "voxel-shop":
        # postUpdate accepts no game version fields. Compatibility is listing metadata.
        fields = {
            "resource_id": project,
            "version": release.version,
            "title": release.title,
            "message": bbcode(release.notes),
        }
        if release.channel != "release":
            fields["beta"] = "1"
        return fields
    versions = release.compatible(catalog)
    if site == "modrinth":
        return {
            "data": json.dumps(
                {
                    "project_id": project,
                    "name": release.title,
                    "version_number": release.version,
                    "version_type": release.channel,
                    "changelog": release.notes,
                    "game_versions": versions,
                    "loaders": [platform.lower() for platform in release.platforms],
                    "dependencies": [],
                    "featured": False,
                    "file_parts": ["file"],
                    "primary_file": "file",
                }
            )
        }
    return {
        "metadata": json.dumps(
            {
                "displayName": release.title,
                "releaseType": release.channel,
                "changelog": release.notes,
                "changelogType": "markdown",
                "gameVersions": versions,
            }
        )
    }


def modrinth(project, token, release):
    auth = {"Authorization": token}
    rows = request(MODRINTH, f"/v2/project/{project}/version", auth)
    require(isinstance(rows, list), "Missing Modrinth version history.")

    def verify(row):
        require(
            row["project_id"] == project
            and row["version_number"] == release.version
            and row["version_type"] == release.channel
            and len(row["files"]) == 1
            and row["files"][0]["primary"] is True
            and row["files"][0]["hashes"]["sha512"]
            == hashlib.sha512(release.jar).hexdigest(),
            "Modrinth version or checksum conflict. Review before retrying.",
        )
        require(
            re.fullmatch(r"[a-zA-Z0-9]+", row["id"]), "Invalid Modrinth version ID."
        )
        return row["id"]

    matches = [row for row in rows if row["version_number"] == release.version]
    require(len(matches) <= 1, "Multiple Modrinth versions with the same number.")
    if matches:
        return "Skipped verified Modrinth version " + verify(matches[0])
    catalog = {
        row["version"]: row["version"]
        for row in request(MODRINTH, "/v2/tag/game_version")
        if row["version_type"] == "release"
    }
    fields = metadata("modrinth", project, release, catalog)
    result = request(
        MODRINTH, "/v2/version", auth, upload=(fields, release.filename, release.jar)
    )
    return "Uploaded Modrinth version " + verify(result)


def curseforge(project, token, release, receipts):
    previous = receipts.previous()
    if previous:
        return "Skipped recorded CurseForge file " + previous
    auth = {"X-Api-Token": token}
    rows = request(CURSEFORGE, "/api/game/versions", auth)
    catalog = {row["name"]: int(numeric_id(row["id"])) for row in rows}
    fields = metadata("curseforge", project, release, catalog)

    def send():
        result = request(
            CURSEFORGE,
            f"/api/projects/{project}/upload-file",
            auth,
            upload=(fields, release.filename, release.jar),
        )
        return result["id"]

    return "Submitted CurseForge file " + receipts.submit(send)


def voxel_history(project, version):
    start = 0
    for _ in range(100):
        page = request(
            VOXEL,
            f"/v1/getResourceUpdates?resource_id={project}&stringify=0&limit=50&start={start}",
        )["response"]
        require(
            page["success"] is True and str(page["resource"]["id"]) == project,
            "Voxel Shop history unavailable. Check draft approval and resource ID.",
        )
        require(
            len(page["updates"]) == page["result_count"],
            "Incomplete Voxel Shop history.",
        )
        for row in page["updates"]:
            if row["version"] == version:
                return row
        if page["remaining"] == 0:
            return None
        require(
            page["remaining"] > 0
            and page["next_start"] == start + len(page["updates"]) > start,
            "Incomplete Voxel Shop history.",
        )
        start = page["next_start"]
    raise SystemExit("Voxel Shop history exceeds pagination limit.")


def voxel_shop(project, token, release, receipts):
    require(
        release.version != "3.0.0-alpha.1",
        "The first alpha is reserved for the private draft.",
    )
    previous = receipts.previous()
    existing = voxel_history(project, release.version)
    beta = release.channel != "release"

    def verify(update):
        require(
            update["version"] == release.version
            and update["beta"] is beta
            and update["snapshot"] is False,
            "Unexpected Voxel Shop version or release channel.",
        )
        return numeric_id(update["id"])

    if existing or previous:
        require(
            existing and verify(existing) == previous,
            "Cannot verify Voxel Shop update against the upload record. Review before retrying.",
        )
        return "Skipped recorded Voxel Shop update " + previous

    def send():
        fields = metadata("voxel-shop", project, release, {})
        fields["api_key"] = token
        result = request(
            VOXEL,
            "/v1/postUpdate?stringify=0",
            upload=(fields, release.filename, release.jar),
        )["response"]
        if result["success"] is False:
            raise Rejected(
                "Voxel Shop rejected the update. Check resource access and release data."
            )
        require(
            result["success"] is True and str(result["resource"]["id"]) == project,
            "Unconfirmed Voxel Shop submission.",
        )
        return verify(result["update"])

    return "Uploaded Voxel Shop update " + receipts.submit(send)


def publish(site, tag, env):
    require(site in PROJECTS, "Unknown destination.")
    enabled = env.get("ENABLED") or ("true" if site == "hangar" else "false")
    if enabled != "true":
        message = f"Skipped {site} because publishing is disabled."
        require(env.get("OPERATION") != "retry-marketplace", message)
        return message
    project = env.get("PROJECT_ID")
    token = env.get("SITE_TOKEN")
    require(project == PROJECTS[site], "Missing or unexpected TitleManager project ID.")
    require(token, "Missing marketplace upload credential.")
    release = read_release(tag, allow_snapshot=site == "hangar")
    print(f"{site} {release.version} · SHA-256 `{release.digest}`")
    if site == "hangar":
        return hangar(project, token, release)
    if site == "modrinth":
        return modrinth(project, token, release)
    receipts = Receipts(site, project, release, env.get("GH_TOKEN"))
    if site == "curseforge":
        return curseforge(project, token, release, receipts)
    return voxel_shop(project, token, release, receipts)


def preview(tag, output, jar_path=None):
    release = read_release(tag, preview=True)
    if jar_path:
        jar = jar_path.read_bytes()
        require(jar.startswith(b"PK\x03\x04"), "Expected the packaged plugin JAR.")
        release = replace(release, jar=jar, digest=hashlib.sha256(jar).hexdigest())
        print(
            f"Preview using {jar_path.name} for size and checksum only · SHA-256 `{release.digest}`"
        )
    output.mkdir(parents=True, exist_ok=True)
    print(
        "Offline preview with declared Minecraft versions. CurseForge IDs are resolved at upload."
    )
    for site, project in PROJECTS.items():
        fields = metadata(site, project, release, {v: v for v in release.versions})
        content = fields
        if site == "modrinth":
            content = json.loads(fields["data"])
        elif site == "curseforge":
            content = json.loads(fields["metadata"])
            content["gameVersionNames"] = content.pop("gameVersions")
        (output / f"{site}.json").write_text(
            json.dumps(content, indent=2) + "\n", encoding="utf-8"
        )
        print(
            f"{site} · {release.version} · {('beta' if 'beta' in fields else release.channel)}"
        )


if __name__ == "__main__":
    if sys.argv[1] == "--preview":
        require(len(sys.argv) in (4, 5), "Expected at most one packaged JAR.")
        preview(
            sys.argv[2],
            Path(sys.argv[3]),
            Path(sys.argv[4]) if len(sys.argv) == 5 else None,
        )
    else:
        try:
            print(publish(sys.argv[1], sys.argv[2], os.environ))
        except Rejected as exc:
            sys.exit(str(exc))
        except (
            HTTPException,
            OSError,
            ValueError,
            LookupError,
            TypeError,
            AttributeError,
        ):
            sys.exit(
                "Network error or invalid response. Check destination and upload records before retrying."
            )
