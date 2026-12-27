#!/usr/bin/env python3
"""Persian interface: i18n/fa.json is the one word list for both apps.

English text is the key, Persian the value. The Android app reads the file from its
assets; this script copies it into web/index.html (between the I18N markers), so the
iPhone web app works offline as one file.

    python3 tools/i18n.py          # update web/index.html from i18n/fa.json
    python3 tools/i18n.py --check  # list interface text that has no Persian yet
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FA = ROOT / "i18n" / "fa.json"
WEB = ROOT / "web" / "index.html"
SRC = ROOT / "android" / "app" / "src"  # main, plus the two editions: github and bazaar
START = "/* I18N-START (tools/i18n.py writes i18n/fa.json here) */"
END = "/* I18N-END */"

# Java: a string literal, or several joined with + across lines ("a " + "b")
_JAVA_LIT = r'"(?:[^"\\\n]|\\.)*"'
_JAVA_RUN = re.compile(_JAVA_LIT + r'(?:\s*\+\s*' + _JAVA_LIT + r')*')
# JavaScript: "…" or '…' literals, joined the same way
_JS_LIT = r'"(?:[^"\\\n]|\\.)*"|\'(?:[^\'\\\n]|\\.)*\''
_JS_RUN = re.compile(r'(?:' + _JS_LIT + r')(?:\s*\+\s*(?:' + _JS_LIT + r'))*')


def _unescape(lit):
    body = lit[1:-1]
    if '\\' not in body:
        return body
    try:
        return json.loads('"' + body.replace("\\'", "'").replace('"', '\\"').replace('\\\\"', '\\"') + '"')
    except ValueError:  # not a string at all: a piece of a regular expression such as /charset=["']?([\w-]+)/
        return body


def _join(run, lit_re):
    return "".join(_unescape(m) for m in re.findall(lit_re, run))


# Text that stays as it is in Persian too: questions sent to the AI (they work best in English;
# the AI answers in Persian when asked), names, and code the extractor can't tell apart.
KEEP = re.compile(r"%s|^\n|^[\"(*/ ]|^(Explain|From|What does|Quiz me on these|This is my Fal)\b|[«“]$"
                  r"|^M\d|\w\(|:\S|^%|,$|[a-z]\?$|^» |^[a-z][a-z0-9,\[\]=/+.-]*$|^[a-z]{2}-[A-Z]{2}$|Exception$|^[A-Z][a-z]+[A-Z]\w+$|^(Aa\n?|PDF|Claude|ChatGPT|Gemini|Georgia|San Francisco"
                  r"|AIReader(:audiobook)?|IR|FP|UTF-8|NFKC|User-Agent|EEEEE|d MMM yyyy|yyyy-MM-dd)$"
                  # the recap and "who is this" questions to the AI; HTTP headers, calendar-file fields and other code
                  r"|^(\. Without any spoilers|” after |”\? I am in the middle )|^@|^(android\.permission|io\.github)\.|^fa-IR-u-nu-latn$"
                  r"|^Mozilla/|^AES/|^(Authorization|Basic |GET|HTTP |MD5|SHA-256|PK|Url|WWW-Authenticate|Accept|Location|MMM|Content-Type|X-Page-Type|DESCRIPTION:|DTSTAMP:|DTSTART:|SUMMARY:|px\))$")


def looks_like_text(s):
    """Interface text, not code, CSS, a URL, a file name or an id."""
    if not re.search(r"[A-Za-z]{2}", s) or len(s) < 2 or s.startswith("#"):
        return False
    if re.search(r"[{}=<>\\|]|;(?!\s)|https?:|\.(js|json|html|epub|pdf|txt|md|apk|jpg|png|ttf|xml)\b|\$\{|^[\s.,:]*[a-z]+[A-Z(]", s):
        return re.search(r"\{\d\}", s) is not None and not re.search(r"[=<>\\]|;(?!\s)", s)
    if re.fullmatch(r"[a-z0-9_\-.:/ ]+", s):  # ids, keys, mime types, selectors
        return False
    return True


def java_files():
    return sorted(SRC.glob("*/java/**/*.java"))


def java_strings():
    out = set()
    for f in java_files():
        code = re.sub(r"//[^\n]*|/\*.*?\*/", "", f.read_text(encoding="utf-8"), flags=re.S)
        code = re.sub(r'"(?:[^"\\\n]|\\.)*"', lambda m: m.group(0).replace("//", "\x00"), code)
        for run in _JAVA_RUN.findall(code):
            s = _join(run.replace("\x00", "//"), _JAVA_LIT)
            if looks_like_text(s) and not KEEP.search(s):
                out.add(s)
    return out


def web_script():
    html = WEB.read_text(encoding="utf-8")
    return html[html.index("<script>") + 8:html.rindex("</script>")]


def web_strings():
    code = web_script()
    code = code[code.index(END):] if END in code else code
    code = re.sub(r"(?m)^\s*//[^\n]*|/\*.*?\*/", "", code, flags=re.S)  # comments
    out = set()
    for run in _JS_RUN.findall(code):
        s = _join(run, _JS_LIT)
        if looks_like_text(s) and not KEEP.search(s):
            out.add(s)
    return out


def load():
    return json.loads(FA.read_text(encoding="utf-8"))


def inject():
    fa = load()
    html = WEB.read_text(encoding="utf-8")
    a, b = html.index(START) + len(START), html.index(END)
    block = "\nconst FA = " + json.dumps(fa, ensure_ascii=False, indent=0, sort_keys=True) + ";\n"
    new = html[:a] + block + html[b:]
    if new != html:
        WEB.write_text(new, encoding="utf-8")
        print("web/index.html updated:", len(fa), "phrases")
    else:
        print("web/index.html already up to date")


if __name__ == "__main__":
    if "--check" in sys.argv:
        fa = load()
        for where, found in (("android", java_strings()), ("web", web_strings())):
            for s in sorted(found - set(fa)):
                print(where, json.dumps(s, ensure_ascii=False))
    else:
        inject()
