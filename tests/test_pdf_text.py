"""Persian PDFs in the web app: pdf.js gives single letters from left to right; pdfText puts them in reading order."""
import json
import re
import shutil
import subprocess
import unittest
from pathlib import Path

HTML = (Path(__file__).resolve().parent.parent / "web" / "index.html").read_text(encoding="utf-8")


def letters(visual, y=700, size=10):
    """One item per letter, as they stand on the page from left to right; a space is only a gap."""
    out, x = [], 50
    for ch in visual:
        if ch != " ":
            out.append({"str": ch, "transform": [size, 0, 0, size, x, y], "width": 5})
        x += 3 if ch == " " else 5
    return out


@unittest.skipUnless(shutil.which("node"), "needs node")
class PdfText(unittest.TestCase):
    def text(self, items):
        fn = re.search(r"\nfunction pdfText\(.*?\n\}", HTML, re.S).group(0)
        js = fn + "\nconsole.log(JSON.stringify(pdfText(" + json.dumps(items) + ")))"
        return json.loads(subprocess.run(["node", "-e", js], capture_output=True, text=True, check=True).stdout)

    def test_persian_letters(self):
        self.assertEqual(self.text(letters("کات کیت | یدپ دوزیپا")), "اپیزود پدی | تیک تاک")

    def test_numbers_and_latin_keep_their_order(self):
        self.assertEqual(self.text(letters("هقیقد 90 مدق")), "قدم 90 دقیقه")
        self.assertEqual(self.text(letters("@pedi یدپ :نومهم")), "مهمون: پدی @pedi")

    def test_mirrored_brackets(self):
        self.assertEqual(self.text(letters("دمآ (PDF) لیاف")), "فایل (PDF) آمد")

    def test_english_and_lines(self):
        self.assertEqual(self.text(letters("The باتک is here") + letters("Next line", 685)), "The کتاب is here\nNext line")
