"""Tests the iPhone app in the simulator and takes its store pictures (CI: ios.yml).

    python3 tools/ios/run.py AIReader.app out/ ["iPhone SE"]

Without a phone name it uses the newest Pro Max. The iPhone SE gives the 750 x 1334 pictures SibApp asks for.
"""
import base64
import io
import json
import os
import re
import subprocess
import sys
import time
import zipfile
from pathlib import Path

APP = "io.github.aliihjt.aireader"
HERE = Path(__file__).resolve().parent
TEXT = (HERE.parent / "shots" / "golestan.txt").read_text(encoding="utf-8")


def sim(*a, env=None, check=True):
    return subprocess.run(["xcrun", "simctl", *a], check=check, capture_output=True, text=True, env=env).stdout


def epub():
    f = io.BytesIO()
    with zipfile.ZipFile(f, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("mimetype", "application/epub+zip", zipfile.ZIP_STORED)
        z.writestr("META-INF/container.xml", '<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles>'
                   '<rootfile full-path="b.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        z.writestr("b.opf", '<package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/"><metadata><dc:title>Test</dc:title>'
                   '</metadata><manifest><item id="c" href="c.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c"/></spine></package>')
        z.writestr("c.xhtml", '<html xmlns="http://www.w3.org/1999/xhtml"><head><title>1</title></head><body><h1>One</h1>'
                   + "<p>A sentence from the test book.</p>" * 40 + "</body></html>")
    return base64.b64encode(f.getvalue()).decode()


def start(phone, script, lang):
    """Starts the app fresh with a script to run in it."""
    path = Path("/tmp/aireader-script.js")
    path.write_text(script, encoding="utf-8")
    sim("terminate", phone, APP, check=False)
    # On slow Macs the old copy can still be closing; launching then reuses it and the script never runs.
    for _ in range(20):
        if APP not in sim("spawn", phone, "launchctl", "list", check=False):
            break
        time.sleep(0.5)
    sim("launch", phone, APP, "-AppleLanguages", f"({lang})", env={**os.environ, "SIMCTL_CHILD_AIREADER_SCRIPT": str(path)})


def main():
    app, out = sys.argv[1], Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    kinds = json.loads(sim("list", "devicetypes", "-j"))["devicetypes"]
    wanted = sys.argv[3] if len(sys.argv) > 3 else "Pro Max"
    kind = max((k for k in kinds if k["name"].startswith("iPhone") and wanted in k["name"]), key=lambda k: int(re.search(r"\d+", k["name"])[0]))
    phone = sim("create", "shots", kind["identifier"]).strip()
    print("simulator:", kind["name"])
    sim("bootstatus", phone, "-b")
    for look in (["--time", "9:41"], ["--batteryState", "charged", "--batteryLevel", "100"],
                 ["--dataNetwork", "wifi", "--wifiMode", "active", "--wifiBars", "3"], ["--cellularMode", "active", "--cellularBars", "4"]):
        sim("status_bar", phone, "override", *look, check=False)
    sim("install", phone, app)

    books = {"epub": epub(), "pdf": base64.b64encode((HERE / "golestan.pdf").read_bytes()).decode()}
    start(phone, f"const BOOKS = {json.dumps(books)};\n" + (HERE / "check.js").read_text(encoding="utf-8"), "en")
    log = Path(sim("get_app_container", phone, APP, "data").strip()) / "Documents" / "test.txt"
    text = ""
    for _ in range(60):
        time.sleep(3)
        text = log.read_text(encoding="utf-8") if log.exists() else ""
        if "result:" in text and "done:" in text:
            break
    time.sleep(8)
    text = log.read_text(encoding="utf-8") if log.exists() else "nothing written"
    sim("io", phone, "screenshot", str(out / "check-ai-handoff.png"))
    (out / "test.txt").write_text(text, encoding="utf-8")
    print(text)
    lines = dict(line.split(": ", 1) for line in text.splitlines() if ": " in line)
    results = json.loads(lines.get("result", "{}"))
    bad = [k for k, v in results.items() if v is not True and not k.startswith("(site)")]
    if not results:
        bad.append("no results")
    if "ai-reader-backup.json" not in lines.get("saved", ""):
        bad.append("saving a file")
    if text.count("opened: https://claude.ai/new?q=") != 1:
        bad.append("opening Claude once")
    if "clipboard true" not in lines.get("done", ""):
        bad.append("copying")

    names = {"settings": "check-settings", "home": "1-home", "reader": "2-reader", "ai": "3-ai", "library": "4-library", "stats": "5-stats", "dark": "6-dark"}
    for scene, name in names.items():
        for _attempt in range(2):  # a slow simulator sometimes misses the first start
            log.unlink(missing_ok=True)
            start(phone, f"const SCENE = {json.dumps(scene)}, TEXT = {json.dumps(TEXT)};\n" + "store.set('lang', 'fa'); if (LANG !== 'fa') { location.reload(); return; }\n"
                  + (HERE / "shots.js").read_text(encoding="utf-8"), "fa")
            for _ in range(45):
                time.sleep(2)
                text = log.read_text(encoding="utf-8") if log.exists() else ""
                if "done:" in text:
                    break
            if "done:" in text:
                break
            print(scene, "no answer, starting again")
        time.sleep(5)
        print(scene, text.strip())
        if "FAIL" in text or "done:" not in text:
            bad.append(f"picture of {scene}")
        sim("io", phone, "screenshot", str(out / f"{name}.png"))
        print("saved", name)
    for f in Path.home().glob("Library/Logs/DiagnosticReports/AIReader*"):
        bad.append(f"crash {f.name}")
    if bad:
        raise SystemExit("FAILED: " + ", ".join(bad))
    print("all checks passed")


main()
