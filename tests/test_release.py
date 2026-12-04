"""Release and backup checks: the version has release notes, and both apps share one backup format."""
import os
import re
import sys
import unittest

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
sys.path.insert(0, os.path.join(ROOT, "tools"))
import notes  # noqa: E402


def read(*path):
    with open(os.path.join(ROOT, *path), encoding="utf-8") as f:
        return f.read()


class ReleaseTest(unittest.TestCase):
    def test_version_has_notes(self):
        version = read("VERSION").strip()
        self.assertRegex(version, r"^\d+\.\d+\.\d+$")
        self.assertTrue(notes.notes(version, read("CHANGELOG.md")), "add a ## " + version + " section to CHANGELOG.md")

    def test_notes_stop_at_next_version(self):
        text = "# Changelog\n\n## 1.1.0\n\n- new\n\n## 1.0.0\n\n- old\n"
        self.assertEqual(notes.notes("1.1.0", text), "- new")
        self.assertEqual(notes.notes("1.0.0", text), "- old")
        self.assertEqual(notes.notes("2.0.0", text), "")

    def test_license_and_privacy(self):
        self.assertIn("GNU GENERAL PUBLIC LICENSE", read("LICENSE"))
        self.assertIn("collects nothing", read("PRIVACY.md"))


class BackupFormatTest(unittest.TestCase):
    def test_same_keys_on_android_and_web(self):
        web = re.search(r"const BACKUP_KEYS = \[(.*?)\]", read("web", "index.html")).group(1)
        web_keys = set(re.findall(r'"(\w+)"', web))
        java = read("android", "app", "src", "main", "java", "io", "github", "aliihjt", "aireader", "Backup.java")
        java_keys = set(re.findall(r'\{"(\w+)", "\w+"\}', java)) | {"minutes", "goal"}
        self.assertEqual(web_keys, java_keys)


if __name__ == "__main__":
    unittest.main()
