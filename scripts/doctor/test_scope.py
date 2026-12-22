"""Exercise the Doctor preview against real, isolated Git histories."""

import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCOPE = Path(__file__).with_name("scope.py").resolve()


class ScopeTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.env = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}
        self.env.update(GIT_CONFIG_GLOBAL=os.devnull, GIT_CONFIG_NOSYSTEM="1")
        self.git("init", "-b", "release/3")
        self.git("config", "user.name", "Contributor")
        self.git("config", "user.email", "contributor@example.invalid")
        self.write("Restored.kt")
        self.write("Edit.kt")
        self.commit("Release")
        self.base = self.git("rev-parse", "HEAD").strip()
        self.git("switch", "-c", "candidate")

    def git(self, *args):
        return subprocess.run(
            ["git", *args],
            cwd=self.root,
            env=self.env,
            check=True,
            text=True,
            capture_output=True,
        ).stdout

    def write(self, name, text="original"):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def commit(self, title):
        self.git("add", "-A")
        self.git("commit", "-m", title)

    def preview(self, *args, target="release/3", expected=0, cwd=None):
        result = subprocess.run(
            [sys.executable, SCOPE, "--target", target, *args],
            check=False,
            cwd=cwd or self.root,
            env=self.env,
            text=True,
            capture_output=True,
        )
        self.assertEqual(result.returncode, expected, result.stderr or result.stdout)
        return json.loads(result.stdout)

    def test_only_net_changes_since_branching_from_release(self):
        self.write("Restored.kt", "temporary")
        self.write("Added.kt")
        self.commit("First change")
        self.write("Restored.kt")
        self.write("Edit.kt", "new")
        self.commit("Second change")
        self.git("switch", "release/3")
        self.write("Hotfix.kt")
        self.commit("Target advanced")
        self.git("switch", "candidate")

        scope = self.preview()
        self.assertEqual(scope["merge_base"], self.base)
        self.assertEqual(scope["head"], self.git("rev-parse", "HEAD").strip())
        self.assertEqual(
            scope["changes"],
            [
                {"status": "A", "path": "Added.kt"},
                {"status": "M", "path": "Edit.kt"},
            ],
        )
        self.assertEqual(scope["writable"], ["Added.kt", "Edit.kt"])

    def test_only_rename_destination_is_writable_but_deleted_inputs_still_need_checks(
        self,
    ):
        old = "testing/load-test/src/Old.kt"
        new = "testing/load-test/src/Moved\tfile.kt"
        removed = "testing/hud-simulation/src/Removed.kt"
        self.write(old, "class Moved")
        self.write(removed, "class Removed")
        self.commit("Include both apps")
        self.git("branch", "-f", "release/3")
        self.git("mv", old, new)
        self.git("rm", removed)
        self.commit("Move and remove")

        scope = self.preview()
        self.assertCountEqual(
            scope["changes"],
            [
                {"status": "R", "previous_path": old, "path": new},
                {"status": "D", "path": removed},
            ],
        )
        self.assertEqual(scope["writable"], [new])
        self.assertEqual(
            scope["verify_projects"], ["testing/hud-simulation", "testing/load-test"]
        )

    def test_overlap_with_unselected_local_edits_is_protected(self):
        self.write("Edit.kt", "proposed")
        self.commit("Proposed edit")
        self.write("Edit.kt", "unrelated staged")
        self.git("add", "Edit.kt")
        self.write("Edit.kt", "unrelated unstaged")
        self.write("Restored.kt", "unrelated")
        self.write("Notes.kt")
        scope = self.preview()
        self.assertEqual(scope["changes"], [{"status": "M", "path": "Edit.kt"}])
        self.assertEqual(scope["protected"], ["Edit.kt"])
        self.assertEqual(scope["writable"], [])

    def test_selected_pending_paths_change_the_net_diff_without_changing_the_checkout(
        self,
    ):
        self.write("Restored.kt", "temporary")
        self.commit("First change")
        self.write("Restored.kt")
        self.write("Edit.kt", "unstaged")
        self.write("New.kt")
        self.git("add", "New.kt")
        self.write("Scratch.kt", "unrelated")
        self.git("add", "Scratch.kt")
        self.write("Untracked\n[1].kt", "wanted")
        self.write("Untracked\n1.kt", "unrelated")

        def checkout():
            return (
                self.git("diff", "--cached"),
                self.git("diff"),
                self.git("status", "--porcelain"),
                {path.name: path.read_bytes() for path in self.root.glob("*.kt")},
            )

        before = checkout()
        scope = self.preview(
            "--include",
            "Restored.kt",
            "--include",
            "Edit.kt",
            "--include",
            "New.kt",
            "--include",
            "Untracked\n[1].kt",
        )
        self.assertEqual(checkout(), before)
        self.assertEqual(scope["writable"], ["Edit.kt", "New.kt", "Untracked\n[1].kt"])
        self.assertEqual(
            scope["changes"],
            [
                {"status": "M", "path": "Edit.kt"},
                {"status": "A", "path": "New.kt"},
                {"status": "A", "path": "Untracked\n[1].kt"},
            ],
        )

    def test_empty_diff_succeeds_while_missing_base_fails_closed(self):
        self.write("Edit.kt", "pending")
        clean = self.preview()
        self.assertEqual(clean["changes"], [])
        self.assertEqual(clean["writable"], [])
        missing = self.preview(
            "--include", "Edit.kt", target="release/missing", expected=2
        )
        self.assertIn("release/missing", missing["error"])
        self.assertNotIn("changes", missing)
        self.assertEqual(missing["writable"], [])
        self.assertEqual((self.root / "Edit.kt").read_text(), "pending")

    def test_shared_contract_expands_verification_only(self):
        for project in (
            "platforms/bukkit/api",
            "apps/bukkit-plugin",
            "testing/hud-simulation",
        ):
            self.write(f"{project}/build.gradle.kts")
        self.write("website/package.json", "{}")
        self.write("apps/bukkit-plugin/src/Consumer.kt")
        self.commit("Include projects")
        self.git("branch", "-f", "release/3")

        contract = "platforms/bukkit/api/src/Contract.kt"
        self.write(contract, "interface Contract")
        self.commit("Change API")
        scope = self.preview()
        self.assertEqual(
            scope["verify_projects"],
            [
                "apps/bukkit-plugin",
                "platforms/bukkit/api",
                "testing/hud-simulation",
                "website",
            ],
        )
        self.assertEqual(scope["writable"], [contract])

    def test_write_scope_only_includes_maintained_regular_kotlin_sources(self):
        for path in (
            "src/Good.kt",
            "build.gradle.kts",
            "generated/Bad.kt",
            "testing/hud-simulation/src/legacy/CraftPlayer.kt",
            "fixtures/Bad.kt",
            "vendor/Bad.kt",
            "gradle/wrapper/Bad.kt",
            "source.yaml",
            "Notes.md",
            "local.kts",
        ):
            self.write(path)
        (self.root / "Link.kt").symlink_to("Restored.kt")
        os.link(self.root / "Edit.kt", self.root / "Other.kt")
        self.commit("Include excluded files")
        scope = self.preview()
        self.assertEqual(scope["writable"], ["build.gradle.kts", "src/Good.kt"])
        self.assertEqual(len(scope["changes"]), 12)

    def test_web_writes_exclude_protected_and_generated_files(self):
        for name in ("Page.astro", "other.ts", "generated/output.js"):
            self.write("website/" + name)
        self.commit("Include web files")
        self.write("website/other.ts", "unrelated")
        scope = self.preview()
        self.assertEqual(["website/Page.astro"], scope["web_writable"])
        self.assertEqual(["website/other.ts"], scope["protected"])

    def test_application_changes_select_consumers_and_web_projects(self):
        for path in (
            "apps/bukkit-plugin/src/Plugin.kt",
            "docs/site/page.md",
            "website/src/Page.astro",
        ):
            self.write(path)
        self.commit("Update plugin and web guides")
        scope = self.preview()
        self.assertEqual(
            scope["verify_projects"],
            ["apps/bukkit-plugin", "docs/site", "testing/hud-simulation", "website"],
        )
        self.assertEqual(scope["writable"], ["apps/bukkit-plugin/src/Plugin.kt"])

    def test_local_edit_hidden_from_status_cannot_be_formatted(self):
        self.write("Edit.kt", "proposed")
        self.commit("Include edit")
        self.git("update-index", "--assume-unchanged", "Edit.kt")
        self.write("Edit.kt", "private change")
        scope = self.preview()
        self.assertEqual(scope["protected"], ["Edit.kt"])
        self.assertEqual(scope["writable"], [])

    def test_subdirectory_cannot_redirect_formatting_to_an_unrelated_path(self):
        self.write("Edit.kt", "proposed")
        self.commit("Include edit")
        self.write("nested/Edit.kt", "unrelated")
        scope = self.preview(cwd=self.root / "nested", expected=2)
        self.assertIn("root", scope["error"])
        self.assertEqual(scope["writable"], [])

    def test_paths_rejected_by_the_formatter_still_appear_in_changes(self):
        name = "src/file\\name.kt"
        self.write(name)
        self.commit("Include non-portable path")
        scope = self.preview()
        self.assertEqual(scope["changes"], [{"status": "A", "path": name}])
        self.assertEqual(scope["writable"], [])


if __name__ == "__main__":
    unittest.main()
