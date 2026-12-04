"""The Persian interface: one word list (i18n/fa.json) for the Android app and the web app."""
import json
import re
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import i18n  # noqa: E402

PERSIAN = re.compile("[\u0600-\u06ff]")


class PersianWords(unittest.TestCase):
    def setUp(self):
        self.fa = i18n.load()

    def test_every_interface_text_has_persian(self):
        missing = sorted((i18n.java_strings() | i18n.web_strings()) - set(self.fa))
        self.assertEqual(missing, [], "add these to i18n/fa.json, then run python3 tools/i18n.py")

    def test_templates_and_fixed_text_used_in_code_exist(self):
        web = re.sub(r"(?m)^\s*//.*", "", i18n.web_script())
        keys = set(re.findall(r'\b(?:t|tr)\("((?:[^"\\]|\\.)*)"(?!\.equals)', web))
        for f in i18n.JAVA.glob("*.java"):
            keys |= set(re.findall(r'\bL\.(?:t|tr)\("((?:[^"\\]|\\.)*)"(?!\.equals)', f.read_text(encoding="utf-8")))
        keys = {json.loads('"' + k + '"') for k in keys}
        self.assertEqual(sorted(keys - set(self.fa)), [])

    def test_web_app_has_the_same_list(self):
        html = i18n.WEB.read_text(encoding="utf-8")
        block = html[html.index(i18n.START) + len(i18n.START):html.index(i18n.END)]
        inline = json.loads(block.strip()[len("const FA = "):].rstrip(";"))
        self.assertEqual(inline, self.fa, "run python3 tools/i18n.py")

    def test_placeholders_match(self):
        for k, v in self.fa.items():
            self.assertEqual(sorted(re.findall(r"\{\d\}", k)), sorted(re.findall(r"\{\d\}", v)), k)

    def test_persian_spelling(self):
        for k, v in self.fa.items():
            self.assertNotRegex(v, "[يكة٤٥٦]", f"Arabic letters or digits in {k!r}")
            self.assertNotIn("—", v, f"no em dash in Persian: {k!r}")
            self.assertNotRegex(v, r"(^|\s)(ها|های|ای|تر|ترین)\s", f"use a half-space (ZWNJ) in {k!r}")
            self.assertNotRegex(v, r"(^|\s)(می|نمی) ", f"use a half-space after می in {k!r}")
            if PERSIAN.search(v):
                first = re.search(r"[A-Za-z{\u0600-\u06ff]", v.lstrip("\u200f"))
                if first and not PERSIAN.match(first.group(0)):
                    self.assertTrue(v.startswith("\u200f"), f"a line starting with Latin needs a right-to-left mark: {k!r}")


if __name__ == "__main__":
    unittest.main()
