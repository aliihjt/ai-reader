""""Who is this character again?": the web app (mentions) and the Android app (Mentions.java) must find the same passages."""
import json
import re
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
HTML = (ROOT / "web/index.html").read_text(encoding="utf-8")
SRC = ROOT / "android/app/src/main/java/io/github/aliihjt/aireader/Mentions.java"


@unittest.skipUnless(shutil.which("node") and shutil.which("javac"), "needs node and javac")
class Mentions(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.dir = tempfile.TemporaryDirectory()
        subprocess.run(["javac", "-encoding", "UTF-8", "-d", cls.dir.name, str(SRC), str(ROOT / "tests/MentionsCheck.java")],
                       check=True, capture_output=True)
        cls.js = (re.search(r"\nconst tidyName = .*", HTML).group(0) + re.search(r"\nfunction mentions\(.*?\n\}", HTML, re.S).group(0))

    @classmethod
    def tearDownClass(cls):
        cls.dir.cleanup()

    def find(self, name, *paragraphs):
        """The result of both apps, which must be the same: name, count, first, last, passages."""
        case = Path(self.dir.name) / "case.txt"
        case.write_text("\n".join([name, *paragraphs]), encoding="utf-8")
        java = subprocess.run(["java", "-cp", self.dir.name, "io.github.aliihjt.aireader.MentionsCheck", str(case)],
                              capture_output=True, check=True).stdout.decode("utf-8").split("\n")
        code = (self.js + "\nconst [n, ...p] = require('fs').readFileSync(" + json.dumps(str(case)) + ", 'utf8').split('\\n');"
                "const m = mentions(tidyName(n), p); process.stdout.write([m.name, m.count, m.first, m.last, ...m.passages].join('\\n'));")
        web = subprocess.run(["node", "-e", code], capture_output=True, check=True).stdout.decode("utf-8").split("\n")
        self.assertEqual(java, web)
        return web[0], int(web[1]), web[2], web[3], web[4:]

    def test_whole_words_only(self):
        name, n, _, _, got = self.find("Ann", "Anna came in.", "Then Ann sat down.", "Annoying, said Joanne.", "ANN", "ann with a small letter")
        self.assertEqual((name, n, got), ("Ann", 2, ["Then Ann sat down.", "ANN"]))

    def test_marks_around_a_selected_name(self):
        self.assertEqual(self.find("“Alice’s ", "It was Alice’s book.", "Alice.")[:2], ("Alice", 2))

    def test_typed_in_small_letters(self):
        self.assertEqual(self.find("mr darcy", "Mr Darcy bowed.", "İ said Mr Darcy")[1], 2)

    def test_picked_from_a_heading(self):
        self.assertEqual(self.find("MARLOW", "MARLOW", "Then Marlow left.")[:2], ("MARLOW", 2))

    def test_persian_with_arabic_letters_and_endings(self):
        got = self.find("کیکاووس", "كيكاووس شاه بود.", "کیکاووس‌شاه رفت.", "کیکاووسیان آمدند.", "کیکاووسِ بزرگ")
        self.assertEqual(got[1], 3)

    def test_long_paragraph_is_cut_around_the_name(self):
        _, n, first, _, got = self.find("Queequeg", "word " * 400 + "Queequeg smiled. " + "more " * 400)
        self.assertEqual((n, len(got)), (1, 1))
        self.assertLess(len(got[0]), 640)
        self.assertIn("Queequeg smiled.", first)

    def test_a_common_name_keeps_the_start_and_the_latest(self):
        paragraphs = [f"Number {i}: Holmes said something. " + "x" * 200 for i in range(300)]
        _, n, _, _, got = self.find("Holmes", *paragraphs)
        self.assertEqual(n, 300)
        self.assertEqual(got[:3], paragraphs[:3])
        self.assertEqual(got[-1], paragraphs[-1])
        self.assertLessEqual(sum(map(len, got)), 6000)

    def test_not_there(self):
        self.assertEqual(self.find("Rochester", "Nobody here.")[1], 0)
        self.assertEqual(self.find("…", "Nobody … here.")[1], 0)
