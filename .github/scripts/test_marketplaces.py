"""Simulate the public GitHub release, deployments and all four multipart APIs."""

import hashlib
import io
import json
import tempfile
import unittest
from contextlib import redirect_stdout
from email import policy
from email.parser import BytesParser
from pathlib import Path
from unittest.mock import Mock, patch
from urllib.parse import parse_qs, unquote, urlsplit

import github_release
import marketplace_api
import marketplaces as sites

JAR = b"PK\x03\x04\xff\x00release bytes\r\n"
SHA = hashlib.sha256(JAR).hexdigest()
NOTES = "### Fixed\n- Keep `playerinfo.sqlite`.\n- Migrate safely."
GH = "api.github.com"
HANGAR = "hangar.papermc.io"
MOD = "api.modrinth.com"
CF = "minecraft.curseforge.com"
VOXEL = "api.voxel.shop"


def unpack(body, content_type):
    message = BytesParser(policy=policy.default).parsebytes(
        f"Content-Type: {content_type}\r\n\r\n".encode() + body
    )
    fields = {}
    for part in message.iter_parts():
        name = part.get_param("name", header="content-disposition")
        if name in ("file", "files"):
            fields[name] = (part.get_filename(), part.get_payload(decode=True))
        else:
            fields[name] = part.get_payload(decode=True).decode()
    return fields


class MarketplaceTest(unittest.TestCase):
    def setUp(self):
        self.tag = "v3.0.0-alpha.2"
        self.release = {"draft": False, "prerelease": True, "body": NOTES}
        self.jar = JAR
        self.calls = []
        self.uploads = []
        self.records = []
        self.statuses = {}
        self.hangar_versions = {}
        self.mod_versions = []
        self.updates = []
        self.catalog = ["1.8", "1.8.8", "1.9", "26.4"]
        self.history_available = True
        self.reject = {}
        self.console = self.enterContext(redirect_stdout(io.StringIO()))
        self.enterContext(patch.object(github_release, "urlopen", self.public))
        self.enterContext(
            patch.object(marketplace_api, "HTTPSConnection", self.connection)
        )

    def public(self, url, timeout):
        self.calls.append(url)
        filename = (
            "TitleManager-3.0.0-SNAPSHOT.jar"
            if self.tag.startswith("snapshot-")
            else f"TitleManager-{self.tag[1:]}.jar"
        )
        asset = f"https://github.com/Puharesource/TitleManager/releases/download/{self.tag}/{filename}"
        return io.BytesIO(
            {
                f"https://api.github.com/repos/Puharesource/TitleManager/releases/tags/{self.tag}": json.dumps(
                    {"tag_name": self.tag, **self.release}
                ).encode(),
                asset: self.jar,
                asset + ".sha256": f"{SHA}  {filename}\n".encode(),
                f"https://raw.githubusercontent.com/Puharesource/TitleManager/{self.tag}/gradle.properties": b"titleManagerSupportedMinecraftVersions=1.8-1.8.8\ntitleManagerJvmVersion=3.0.0-SNAPSHOT\n",
                f"https://raw.githubusercontent.com/Puharesource/TitleManager/{self.tag}/{sites.GUIDE}": sites.GUIDE.read_bytes(),
            }[url]
        )

    def connection(self, host, timeout):
        client = Mock()

        def receive(method, path, body, headers):
            if host == HANGAR and path.startswith("/api/v1/authenticate?"):
                self.assertEqual(method, "POST")
                self.assertEqual(
                    parse_qs(urlsplit(path).query), {"apiKey": ["hangar-secret"]}
                )
                path = "/api/v1/authenticate"
            self.calls.append((host, method, path))
            self.assertIn("Puharesource/TitleManager", headers["User-Agent"])
            self.assertNotIn("secret", path)
            response = client.getresponse.return_value
            response.status = self.reject.get((host, method), 200)
            if response.status != 200:
                response.read.return_value = b"secret"
                return
            if host == HANGAR:
                if path == "/api/v1/authenticate":
                    result = {"token": "jwt"}
                elif path == "/api/v1/platforms/PAPER/versions":
                    result = [
                        {"version": self.catalog[0], "subVersions": self.catalog[1:]}
                    ]
                else:
                    self.assertEqual(headers["Authorization"], "HangarAuth jwt")
                    if method == "GET":
                        self.assertTrue(
                            path.startswith("/api/v1/projects/TitleManager/versions/")
                        )
                        result = self.hangar_versions.get(unquote(path.split("/")[-1]))
                        if result is None:
                            response.status = 404
                    else:
                        self.assertEqual(
                            (method, path),
                            ("POST", "/api/v1/projects/TitleManager/upload"),
                        )
                        fields = unpack(body, headers["Content-Type"])
                        self.assertIn(b"Content-Type: application/json", body)
                        payload = json.loads(fields["versionUpload"])
                        version = payload["version"]
                        self.assertNotIn(version, self.hangar_versions)
                        url = payload["files"][0].get("externalUrl")
                        if url:
                            self.assertNotIn("files", fields)
                        else:
                            self.assertEqual(
                                fields["files"],
                                (f"TitleManager-{version.split('+')[0]}.jar", JAR),
                            )
                        self.uploads.append((host, path, payload))
                        self.hangar_versions[version] = {
                            "name": version,
                            "channel": {"name": payload["channel"]},
                            "downloads": {
                                "PAPER": {
                                    "fileInfo": None if url else {"sha256Hash": SHA},
                                    "externalUrl": url,
                                }
                            },
                        }
                        result = {
                            "url": "https://hangar.papermc.io/Puharesource/TitleManager/versions/"
                            + version
                        }
            elif host == GH:
                self.assertEqual(headers["Authorization"], "Bearer deployment-secret")
                result = self.deploy(method, path, body)
            elif method == "POST":
                fields = unpack(body, headers["Content-Type"])
                self.assertEqual(
                    fields.pop("file"), (f"TitleManager-{self.tag[1:]}.jar", JAR)
                )
                self.uploads.append((host, path, fields))
                result = self.upload(host, path, headers, fields)
            else:
                result = self.lookup(host, path, headers)
            response.read.return_value = json.dumps(result).encode()

        client.request.side_effect = receive
        return client

    def deploy(self, method, path, body):
        url = urlsplit(path)
        root = "/repos/Puharesource/TitleManager/deployments"
        if url.path == root:
            if method == "GET":
                task = parse_qs(url.query)["task"][0]
                return [r for r in reversed(self.records) if r["task"] == task][:1]
            record = json.loads(body)
            self.assertFalse(record["auto_merge"])
            self.assertTrue(record["production_environment"])
            self.assertEqual(record["ref"], self.tag)
            self.assertEqual(record["payload"]["sha256"], SHA)
            self.assertNotIn("secret", str(record))
            record["id"] = len(self.records) + 1
            self.records.append(record)
            return record
        self.assertRegex(url.path, root + r"/[0-9]+/statuses$")
        statuses = self.statuses.setdefault(url.path, [])
        if method == "POST":
            statuses.insert(0, json.loads(body))
            return statuses[0]
        return statuses

    def lookup(self, host, path, headers):
        if host == MOD:
            if path == "/v2/tag/game_version":
                return [{"version": v, "version_type": "release"} for v in self.catalog]
            self.assertEqual(path, "/v2/project/AVDMhFDU/version")
            self.assertEqual(headers["Authorization"], "modrinth-secret")
            return self.mod_versions
        if host == CF:
            self.assertEqual(path, "/api/game/versions")
            self.assertEqual(headers["X-Api-Token"], "curseforge-secret")
            return [{"name": v, "id": n} for n, v in enumerate(self.catalog, 1)]
        self.assertEqual(host, VOXEL)
        self.assertTrue(path.startswith("/v1/getResourceUpdates?resource_id=21181&"))
        self.assertNotIn("Authorization", headers)
        if not self.history_available:
            return {"response": {"success": False}}
        start = int(parse_qs(urlsplit(path).query)["start"][0])
        rows = self.updates[start : start + 50]
        return {
            "response": {
                "success": True,
                "updates": rows,
                "resource": {"id": 21181},
                "remaining": len(self.updates) - start - len(rows),
                "next_start": start + len(rows),
                "result_count": len(rows),
            }
        }

    def upload(self, host, path, headers, fields):
        if host == MOD:
            self.assertEqual(path, "/v2/version")
            self.assertEqual(headers["Authorization"], "modrinth-secret")
            version = {
                **json.loads(fields["data"]),
                "id": "v123",
                "files": [
                    {
                        "primary": True,
                        "hashes": {"sha512": hashlib.sha512(JAR).hexdigest()},
                    }
                ],
            }
            self.mod_versions.append(version)
            return version
        if host == CF:
            self.assertEqual(path, "/api/projects/1917511/upload-file")
            self.assertEqual(headers["X-Api-Token"], "curseforge-secret")
            return {"id": 35}
        self.assertEqual((host, path), (VOXEL, "/v1/postUpdate?stringify=0"))
        self.assertEqual(fields.pop("api_key"), "voxel-shop-secret")
        self.assertEqual(fields["resource_id"], "21181")
        update = {
            "version": fields["version"],
            "id": 75,
            "beta": fields.get("beta") == "1",
            "snapshot": False,
        }
        self.updates.append(update)
        return {
            "response": {"resource": {"id": 21181}, "success": True, "update": update}
        }

    def publish(self, site, **overrides):
        env = {
            "ENABLED": "true",
            "PROJECT_ID": sites.PROJECTS[site],
            "SITE_TOKEN": site + "-secret",
            "GH_TOKEN": "deployment-secret",
            **overrides,
        }
        return sites.publish(site, self.tag, env)

    def test_catalogs_do_not_combine_spigot_and_paper_ranges(self):
        release = sites.read_release("v3.0.0", preview=True)
        self.assertEqual(len(release.versions), 41)
        self.assertEqual(release.versions[:3], ["1.12", "1.12.1", "1.13.1"])
        self.assertEqual(release.versions[-1], "26.3")
        self.assertNotIn("1.21.2", release.versions)
        self.assertNotIn("26.1", release.versions)
        catalog = {v: v for v in release.versions + ["1.8", "1.17.1", "1.21.2"]}
        payload = sites.metadata("modrinth", "project", release, catalog)
        data = json.loads(payload["data"])
        self.assertEqual(data["loaders"], ["paper"])
        self.assertEqual(data["game_versions"], release.versions)

    def test_only_maintained_paths_reach_marketplace_catalogs(self):
        properties = "titleManagerSupportedMinecraftVersions=1.8-1.9"
        guide = (
            "## Minecraft compatibility\n"
            "| Server versions | Support |\n| --- | --- |\n"
            "| 1.8, 1.9 | Full |\n| 1.8.1 | Partial |\n| 1.8.2 | Unsupported |\n"
        )
        self.assertEqual(sites.supported(properties, guide), ["1.8", "1.8.1", "1.9"])
        for bad in ("Unclassified", "Support level"):
            with self.assertRaises(SystemExit):
                sites.supported(properties, guide.replace(" Support |", f" {bad} |"))
        legacy = (
            "## Minecraft compatibility\n"
            "| Server versions | Player list | Actionbar | Colour |\n"
            "| --- | --- | --- | --- |\n| 1.8, 1.9 | yes | yes | legacy |\n"
        )
        self.assertEqual(sites.supported(properties, legacy), ["1.8", "1.9"])

    def test_disabled_sites_require_no_credentials_or_requests(self):
        for site in sites.PROJECTS:
            disabled = {"ENABLED": "false"}
            self.assertIn("Skipped", sites.publish(site, self.tag, disabled))
            with self.assertRaisesRegex(SystemExit, "disabled"):
                sites.publish(
                    site, self.tag, {**disabled, "OPERATION": "retry-marketplace"}
                )
            if site != "hangar":
                self.assertIn("Skipped", sites.publish(site, self.tag, {}))
        self.assertFalse(self.calls)
        self.publish("hangar", ENABLED="")
        self.assertEqual([u[0] for u in self.uploads], [HANGAR])

    def test_channels_original_bytes_and_retries(self):
        for suffix, channel in [
            ("-alpha.2", "alpha"),
            ("-beta.1", "beta"),
            ("", "release"),
        ]:
            self.tag = "v3.0.0" + suffix
            self.release["prerelease"] = bool(suffix)
            for site in sites.PROJECTS:
                count = len(self.uploads)
                self.publish(site)
                self.assertTrue(self.publish(site).startswith("Skipped"))
                self.assertEqual(len(self.uploads), count + 1)
            hangar = self.uploads[-4][2]
            self.assertEqual(hangar["channel"], channel.capitalize())
            self.assertEqual(hangar["description"], NOTES)
            self.assertEqual(hangar["files"], [{"platforms": ["PAPER"]}])
            self.assertEqual(
                {
                    dep["name"]: dep["required"]
                    for dep in hangar["pluginDependencies"]["PAPER"]
                },
                {"PlaceholderAPI": False, "Vault": False},
            )
            self.assertEqual(
                hangar["platformDependencies"], {"PAPER": ["1.8", "1.8.8"]}
            )
            mod = json.loads(self.uploads[-3][2]["data"])
            cf = json.loads(self.uploads[-2][2]["metadata"])
            voxel = self.uploads[-1][2]
            self.assertEqual(mod["project_id"], "AVDMhFDU")
            self.assertEqual(mod["version_number"], self.tag[1:])
            self.assertEqual(mod["version_type"], channel)
            self.assertEqual(mod["game_versions"], ["1.8", "1.8.8"])
            self.assertEqual(mod["file_parts"], ["file"])
            self.assertEqual(mod["loaders"], ["bukkit", "spigot", "paper"])
            self.assertEqual(mod["changelog"], NOTES)
            self.assertEqual(cf["gameVersions"], [1, 2])
            self.assertEqual(cf["releaseType"], channel)
            self.assertEqual(cf["displayName"], "TitleManager " + self.tag[1:])
            self.assertEqual(cf["changelog"], NOTES)
            self.assertEqual(voxel["version"], self.tag[1:])
            self.assertIn("[B]Fixed[/B]", voxel["message"])
            self.assertEqual(voxel.get("beta"), "1" if suffix else None)
        self.assertIn("1.8.7", self.console.getvalue())
        self.assertNotIn("secret", self.console.getvalue())
        self.assertTrue(all(isinstance(url, str) for url in self.calls[:4]))

    def test_ineligible_tags_credentials_and_project_guards(self):
        for tag in ("snapshot-abc1234", "v2.3.6", "3.1.0", "v3.0.0-rc.1", "v3.1.0/../"):
            self.tag = tag
            with self.assertRaises(SystemExit):
                self.publish("modrinth")
        self.tag = "v3.1.0"
        for site in sites.PROJECTS:
            for env in [{"SITE_TOKEN": ""}, {"PROJECT_ID": "70607"}]:
                with self.assertRaises(SystemExit):
                    self.publish(site, **env)
        self.assertEqual(self.calls, [])

    def test_github_errors_block_all_destination_traffic(self):
        for changes in (
            {"body": " "},
            {"prerelease": False},
            {"draft": True},
            {"tag_name": "v3.0.1"},
        ):
            with patch.dict(self.release, changes), self.assertRaises(SystemExit):
                self.publish("modrinth")
        self.jar = b"corrupt"
        with self.assertRaises(SystemExit):
            self.publish("curseforge")
        for corrupt in (b"corrupt", bytes(10_000_001)):
            self.jar = corrupt
            with self.assertRaises(SystemExit):
                self.publish("hangar")
        self.assertTrue(all(isinstance(url, str) for url in self.calls))

    def test_no_catalog_intersection_or_unapproved_draft(self):
        self.catalog = ["26.4"]
        self.history_available = False
        for site in sites.PROJECTS:
            with self.assertRaises(SystemExit):
                self.publish(site)
        self.assertFalse(self.records)
        self.assertFalse(self.uploads)

    def test_isolated_rejection_and_single_site_retry(self):
        self.reject[(CF, "POST")] = 401
        self.publish("modrinth")
        with self.assertRaises(marketplace_api.Rejected):
            self.publish("curseforge")
        self.publish("voxel-shop")
        self.reject.clear()
        self.publish("curseforge")
        self.assertEqual([u[0] for u in self.uploads], [MOD, VOXEL, CF])

    def test_uncertain_submission_stops_replay_even_when_history_is_empty(self):
        for site, host in [("curseforge", CF), ("voxel-shop", VOXEL)]:
            self.reject[(host, "POST")] = 503
            with self.assertRaises(SystemExit):
                self.publish(site)
            self.reject.clear()
            with self.assertRaisesRegex(SystemExit, "Unconfirmed"):
                self.publish(site)
        self.assertEqual(self.uploads, [])

    def test_existing_unverified_or_conflicting_uploads(self):
        self.publish("modrinth")
        self.mod_versions[0]["files"][0]["hashes"]["sha512"] = "changed"
        with self.assertRaisesRegex(SystemExit, "conflict"):
            self.publish("modrinth")
        self.publish("curseforge")
        self.records[0]["payload"]["sha256"] = "changed"
        with self.assertRaisesRegex(SystemExit, "conflict"):
            self.publish("curseforge")
        self.updates = [{"version": "earlier"}] * 50 + [
            {"version": self.tag[1:], "id": 13, "beta": True, "snapshot": False}
        ]
        with self.assertRaisesRegex(SystemExit, "Cannot verify"):
            self.publish("voxel-shop")
        self.tag = "v3.0.0-alpha.1"
        with self.assertRaisesRegex(SystemExit, "private draft"):
            self.publish("voxel-shop")
        self.assertEqual(len(self.uploads), 2)

    def test_older_release_retry_does_not_change_other_versions(self):
        self.release["prerelease"] = False
        for tag in ("v3.0.0", "v3.1.0", "v3.0.0"):
            self.tag = tag
            for site in sites.PROJECTS:
                self.publish(site)
        self.assertEqual(len(self.uploads), 8)
        self.assertEqual(len(self.records), 4)
        self.assertEqual(
            [v["version_number"] for v in self.mod_versions], ["3.0.0", "3.1.0"]
        )

    def test_missing_receipt_permission_stops_before_upload(self):
        self.reject[(GH, "POST")] = 403
        with self.assertRaises(marketplace_api.Rejected):
            self.publish("curseforge")
        self.assertFalse(self.uploads)

    def test_wrong_voxel_channel_cannot_be_recorded_as_success(self):
        with (
            patch.object(
                self,
                "upload",
                return_value={
                    "response": {
                        "resource": {"id": 21181},
                        "success": True,
                        "update": {
                            "id": 1,
                            "version": self.tag[1:],
                            "beta": False,
                            "snapshot": False,
                        },
                    }
                },
            ),
            self.assertRaisesRegex(SystemExit, "channel"),
        ):
            self.publish("voxel-shop")
        with self.assertRaisesRegex(SystemExit, "Unconfirmed"):
            self.publish("voxel-shop")
        self.assertEqual(len(self.uploads), 1)

    def test_snapshot_and_conflicting_hangar_download(self):
        self.tag = "snapshot-abcdef0"
        self.publish("hangar")
        self.assertIn("Skipped", self.publish("hangar"))
        for site in ("modrinth", "curseforge", "voxel-shop"):
            with self.assertRaises(SystemExit):
                self.publish(site)
        row = self.hangar_versions["3.0.0-SNAPSHOT+abcdef0"]
        self.assertEqual(row["channel"]["name"], "Snapshot")
        row["downloads"]["PAPER"]["fileInfo"]["sha256Hash"] = "different"
        with self.assertRaisesRegex(SystemExit, "conflict"):
            self.publish("hangar")
        self.assertEqual(len(self.uploads), 1)

    def test_large_hangar_file_uses_only_the_exact_github_download(self):
        self.jar = b"x" * 10_000_001
        with patch(__name__ + ".SHA", hashlib.sha256(self.jar).hexdigest()):
            self.publish("hangar")
            self.assertIn("Skipped", self.publish("hangar"))
            file = self.hangar_versions["3.0.0-alpha.2"]["downloads"]["PAPER"]
            self.assertEqual(
                file["externalUrl"],
                "https://github.com/Puharesource/TitleManager/releases/download/v3.0.0-alpha.2/TitleManager-3.0.0-alpha.2.jar",
            )
            file["externalUrl"] = "https://example.org/latest"
            with self.assertRaisesRegex(SystemExit, "conflict"):
                self.publish("hangar")

    def test_hangar_outage_is_not_evidence_of_a_missing_version(self):
        self.reject[(HANGAR, "GET")] = 503
        with self.assertRaises(SystemExit):
            self.publish("hangar")
        self.assertFalse(self.uploads)

    def test_package_preview_uses_the_built_jar_size(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory)
            jar = output / "TitleManager-3.0.0-SNAPSHOT.jar"
            jar.write_bytes(JAR + bytes(10_000_000))
            sites.preview("v3.0.0", output, jar)
            self.assertIn(
                "externalUrl",
                json.loads((output / "hangar.json").read_text())["files"][0],
            )
            self.assertIn(
                hashlib.sha256(jar.read_bytes()).hexdigest(), self.console.getvalue()
            )
        self.assertFalse(self.calls)

    def test_preview_offline(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory)
            sites.preview("v3.0.0", output)
            self.assertEqual({p.stem for p in output.iterdir()}, set(sites.PROJECTS))
            self.assertNotIn("api_key", (output / "voxel-shop.json").read_text())
        self.assertFalse(self.calls)


if __name__ == "__main__":
    unittest.main()
