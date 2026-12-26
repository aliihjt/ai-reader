"""The book text sent to the AI: decoding, cleaning and shortening (android Passage.java, plain Java)."""
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "android/app/src/main/java/io/github/aliihjt/aireader/Passage.java"


@unittest.skipUnless(shutil.which("javac"), "needs javac")
class PassageTest(unittest.TestCase):
    def test_text_for_the_ai(self):
        with tempfile.TemporaryDirectory() as d:
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", d, str(SRC), str(ROOT / "tests/PassageCheck.java")], check=True, capture_output=True)
            r = subprocess.run(["java", "-Dfile.encoding=UTF-8", "-cp", d, "io.github.aliihjt.aireader.PassageCheck"], capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stderr)
