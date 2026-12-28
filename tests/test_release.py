"""Release and backup checks: the version has release notes, and both apps share one backup format."""
import json
import os
import re
import sys
import unittest

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
sys.path.insert(0, os.path.join(ROOT, "tools"))
import notes  # noqa: E402


JAVA = "android/app/src/main/java/io/github/aliihjt/aireader/"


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

    def test_sibapp_limits(self):
        """What SibApp's panel accepts: names up to 30 characters, summaries up to 50, descriptions up to 4000."""
        for name, limit in {"title": 30, "short_description": 50, "full_description": 4000}.items():
            for file in (name + ".txt", name + "_en.txt"):
                self.assertLessEqual(len(read("store", "sibapp", file).strip()), limit, file)
        self.assertIn("AI Reader", read("store", "sibapp", "title.txt"))
        self.assertRegex(read("store", "sibapp", "title_en.txt").strip(), r"^[A-Za-z0-9 ]+$")


class SameOnBoth(unittest.TestCase):
    """Lists that both apps have must stay the same."""

    def test_badges(self):
        java = re.findall(r'new Badge\("(\w+)", "([^"]+)", "([^"]+)", "([^"]+)", "(\w+)", (\d+)\)', read(JAVA + "Achievements.java"))
        web = re.search(r"const BADGES = (\[.*?\n?\]);\n", read("web/index.html"), re.S).group(1)
        self.assertEqual([[*b[:5], int(b[5])] for b in java], json.loads(web))
        self.assertEqual(len({b[0] for b in java}), len(java))

    def test_famous_books(self):
        lists = [re.findall(r'"(\d+\|[^"]+\|[^"]+)"', read(f)) for f in (JAVA + "GetBooksActivity.java", "web/index.html")]
        self.assertGreater(len(lists[0]), 12)
        self.assertEqual(*lists)


class BackupFormatTest(unittest.TestCase):
    def test_same_keys_on_android_and_web(self):
        web = re.search(r"const BACKUP_KEYS = \[(.*?)\]", read("web", "index.html")).group(1)
        web_keys = set(re.findall(r'"(\w+)"', web))
        java = read("android", "app", "src", "main", "java", "io", "github", "aliihjt", "aireader", "Backup.java")
        java_keys = set(re.findall(r'\{"(\w+)", "\w+"\}', java)) | {"minutes", "goal"}
        self.assertEqual(web_keys, java_keys)


if __name__ == "__main__":
    unittest.main()
