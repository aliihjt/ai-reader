"""Screenshots for the store pages, from a rooted emulator (CI: screenshots.yml).

    python3 tools/shots/run.py AIReader.apk out/ [fa|en]
"""
import json
import re
import subprocess
import sys
import threading
import time
import xml.etree.ElementTree as ET
from datetime import date, timedelta
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from xml.sax.saxutils import escape

PKG = "io.github.aliihjt.aireader"
DATA = f"/data/data/{PKG}"
HERE = Path(__file__).resolve().parent
LANG = sys.argv[3] if len(sys.argv) > 3 else "fa"
TEXT = {"fa": "golestan.txt", "en": "alice.txt"}[LANG]
BOOKS = {
    "fa": [("golestan", "گلستان", "سعدی", 420), ("hafez", "دیوان حافظ", "حافظ", 640), ("shahnameh", "شاهنامه", "فردوسی", 180),
           ("masnavi", "مثنوی معنوی", "مولوی", 60), ("rubaiyat", "رباعیات", "خیام", 1000)],
    "en": [("alice", "Alice’s Adventures in Wonderland", "Lewis Carroll", 420), ("pride", "Pride and Prejudice", "Jane Austen", 640),
           ("sherlock", "The Adventures of Sherlock Holmes", "Arthur Conan Doyle", 180), ("frankenstein", "Frankenstein", "Mary Shelley", 60),
           ("moby", "Moby-Dick", "Herman Melville", 1000)],
}[LANG]


def adb(*a, check=True):
    return subprocess.run(["adb", *a], check=check, capture_output=True, text=True).stdout


def sh(cmd, check=True):
    return adb("shell", cmd, check=check)


def prefs(theme, fresh):
    now = int(time.time() * 1000)
    lib = [{"uri": f"file://{DATA}/files/books/{k}.txt", "title": t, "type": "txt", "author": a, "pos": 0, "total": 1,
            "scroll": s, "opened": now - i * 3_600_000} for i, (k, t, a, s) in enumerate(BOOKS)]
    mins = {str(date.today() - timedelta(days=d)): m * 60 for d, m in enumerate([14, 25, 32, 21, 28, 40, 22, 0, 24, 31, 26])}
    s = {"lang": LANG, "theme": theme, "books": json.dumps(lib, ensure_ascii=False), "read_minutes": json.dumps(mins),
         "achievements": json.dumps({} if fresh else {"streak3": now - 86_400_000 * 3, "hour1": now - 86_400_000 * 6})}
    rows = "".join(f'<string name="{k}">{escape(v)}</string>' for k, v in s.items())
    return f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>{rows}<int name="read_goal" value="20" /></map>\n'


def seed(theme, fresh=False):
    sh(f"am force-stop {PKG}")
    Path("/tmp/p.xml").write_text(prefs(theme, fresh), encoding="utf-8")
    owner = sh(f"stat -c %u {DATA}").strip()
    sh(f"mkdir -p {DATA}/shared_prefs {DATA}/files/books")
    adb("push", "/tmp/p.xml", f"{DATA}/shared_prefs/aireader.xml")
    for k, *_ in BOOKS:
        adb("push", str(HERE / TEXT), f"{DATA}/files/books/{k}.txt")
    sh(f"chown -R {owner}:{owner} {DATA}/shared_prefs {DATA}/files; restorecon -R {DATA}")


def start(activity, extra=""):
    print(sh(f"am start -W -n {PKG}/.{activity} {extra}"))
    time.sleep(4)


def screen():
    for _ in range(5):  # uiautomator is sometimes killed on a busy emulator
        sh("uiautomator dump /sdcard/ui.xml", check=False)
        xml = sh("cat /sdcard/ui.xml; rm -f /sdcard/ui.xml", check=False)
        if xml.startswith("<?xml"):
            return list(ET.fromstring(xml).iter("node"))
        time.sleep(4)
    raise SystemExit("uiautomator gave no screen")


def tap(label):
    for swipe in ("", "input swipe 300 {y} 900 {y} 300", "input swipe 900 {y} 300 {y} 300", "input swipe 900 {y} 300 {y} 300"):
        if swipe:  # the reader's toolbar scrolls sideways
            sh(swipe.replace("{y}", "230"))
            time.sleep(1)
        nodes = screen()
        for n in nodes:
            if label in (n.get("content-desc"), n.get("text")):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                if x2 - x1 < 20:
                    continue
                sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                time.sleep(3)
                return
    seen = [n.get("content-desc") or n.get("text") for n in nodes]
    raise SystemExit(f"{label!r} is not on the screen: {[s for s in seen if s]}")


def on_top(activity):
    """Waits for a screen of the app to be the one in front."""
    for _ in range(10):
        if any(activity in x for x in sh("dumpsys activity activities", check=False).splitlines() if "ResumedActivity" in x):
            return True
        time.sleep(1)
    return False


def shot(out, name):
    with open(out / f"{name}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, stdout=f)
    print("saved", name)


class Shelf(BaseHTTPRequestHandler):
    """A small book server (OPDS) on this computer with a password, for the check of Discover › Your book servers."""
    seen = []

    def log_message(self, *a):
        pass

    def do_GET(self):
        self.seen.append(self.path)
        acq = 'rel="http://opds-spec.org/acquisition" type="text/plain"'
        books = "".join(f'<entry><title>{t}</title><author><name>{a}</name></author><link {acq} href="/get/{k}.txt"/>'
                        f"<summary>From the test server.</summary></entry>" for k, t, a, _ in BOOKS)
        folder = '<entry><title>All books</title><link type="application/atom+xml" href="/all"/><content>By title</content></entry>'
        search = '<link rel="search" type="application/atom+xml" href="/all?q={searchTerms}"/>'
        code, body = 200, f'<feed xmlns="http://www.w3.org/2005/Atom"><title>Home</title>{search}%s</feed>'
        if self.headers.get("Authorization") != "Basic YWxpOnNlY3JldA==":  # ali:secret
            code, body = 401, ""
        elif self.path == "/opds":
            body %= folder
        elif self.path.startswith("/all"):
            body %= books
        elif self.path.startswith("/get/"):
            body = (HERE / TEXT).read_text(encoding="utf-8")
        else:
            code, body = 404, ""
        self.send_response(code)
        self.send_header("WWW-Authenticate", 'Basic realm="x"')
        self.send_header("Content-Length", str(len(body.encode("utf-8"))))
        self.end_headers()
        self.wfile.write(body.encode("utf-8"))


def servers(out, fa):
    """Adds the test server by hand, opens a folder, downloads a book and reads it."""
    def word(s):
        return fa[s] if LANG == "fa" else s
    web = HTTPServer(("0.0.0.0", 8181), Shelf)
    threading.Thread(target=web.serve_forever, daemon=True).start()
    start("GetBooksActivity")
    for _ in range(4):
        sh("input swipe 500 500 500 1700 200")
    for _ in range(8):  # down to the servers
        if any(n.get("text") == word("Add a book server") for n in screen()):
            break
        sh("input swipe 500 1500 500 900 400")
        time.sleep(2)
    tap(word("Add a book server"))
    for hint, value in (("Address, such as 192.168.1.20:8083", "10.0.2.2:8181"), ("User name (if it has one)", "ali"),
                        ("Password", "secret")):
        tap(word(hint))
        sh(f"input text {value}")
        time.sleep(1)
    shot(out, "check-server-form")
    tap(word("Connect"))
    time.sleep(3)
    shot(out, "check-servers")
    saved = sh(f"cat {DATA}/shared_prefs/aireader.xml")
    if "10.0.2.2" in saved or "secret" in saved or '"servers"' not in saved:
        raise SystemExit("the server isn't saved, or isn't encrypted")
    tap("10.0.2.2:8181")
    shot(out, "check-server-home")
    tap("All books")
    shot(out, "8-server")
    tap(BOOKS[1][1])
    shot(out, "check-server-book")
    tap(word("Get and read"))
    time.sleep(3)
    shot(out, "check-server-reading")
    print("server was asked for:", Shelf.seen)
    if f"/get/{BOOKS[1][0]}.txt" not in Shelf.seen or not on_top("ReaderActivity"):
        raise SystemExit("the book didn't open")
    sh("input keyevent 4")
    time.sleep(3)
    shot(out, "check-server-after")
    web.shutdown()


def reminder(out):
    """The notification for an unfinished goal with a streak, and that it opens the book."""
    seed("light")
    x = sh(f"cat {DATA}/shared_prefs/aireader.xml").replace("</map>", '<boolean name="remind_on" value="true" /></map>')
    Path("/tmp/p.xml").write_text(x, encoding="utf-8")
    owner = sh(f"stat -c %u {DATA}").strip()
    sh(f"am force-stop {PKG}")
    adb("push", "/tmp/p.xml", f"{DATA}/shared_prefs/aireader.xml")
    sh(f"chown {owner}:{owner} {DATA}/shared_prefs/aireader.xml; restorecon -R {DATA}")
    start("BooksActivity")
    for action in ("STREAK", "REMIND"):
        sh("input keyevent 3")
        sh(f"am broadcast -n {PKG}/.Reminder -a {PKG}.{action}")
        time.sleep(3)
        sh("cmd statusbar expand-notifications")
        time.sleep(3)
        shot(out, f"check-reminder-{action.lower()}")
    said = [n for n in screen() if BOOKS[0][1] in (n.get("text") or "")]
    if not said:
        raise SystemExit("no reminder")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", said[0].get("bounds")))
    sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(5)
    if not on_top("ReaderActivity"):
        raise SystemExit("the reminder didn't open the book")


def widget(out, fa):
    """Adds the Home Screen widget from Settings, looks at it, and opens the book from it."""
    seed("light")
    start("SettingsActivity")
    tap(fa["Home Screen widget"] if LANG == "fa" else "Home Screen widget")
    shot(out, "check-widget-ask")
    for n in screen():
        if (n.get("text") or "").lower().startswith("add to home") or (n.get("text") or "").lower() == "add automatically":
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(3)
    sh("input keyevent 3")
    time.sleep(4)
    shot(out, "check-widget")
    go = (fa["Continue “{0}”"] if LANG == "fa" else "Continue “{0}”").replace("{0}", BOOKS[0][1]).strip("\u200f")
    tap(next((n.get("text") for n in screen() if go in (n.get("text") or "")), go))
    if not on_top("ReaderActivity"):
        raise SystemExit("the widget didn't open the book")


def main():
    apk, out = sys.argv[1], Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    fa = json.loads((HERE.parent.parent / "i18n" / "fa.json").read_text(encoding="utf-8"))
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    adb("install", "-r", "-g", apk)
    sh("settings put global sysui_demo_allowed 1")
    for c in ("enter", "clock -e hhmm 1000", "battery -e level 100 -e plugged false", "notifications -e visible false",
              "network -e wifi show -e level 4 -e mobile hide"):
        sh(f"am broadcast -a com.android.systemui.demo -e command {c}")
    start("BooksActivity")  # makes the app's data folder; the first start opens the welcome tour
    shot(out, "check-tour-1")
    tap("فارسی" if LANG == "fa" else "English")
    for i in range(2, 5):
        tap(fa["Continue"] if LANG == "fa" else "Continue")
        shot(out, f"check-tour-{i}")
    tap(fa["Not now"] if LANG == "fa" else "Not now")
    shot(out, "check-tour-5")
    if LANG == "en":
        tap("Get free books")
        if not on_top("GetBooksActivity"):
            raise SystemExit("the tour didn't open Discover")
    else:  # the other way out (the emulator itself stops when it changes to Discover here in Persian)
        tap(fa["Skip"])
        if not on_top("BooksActivity"):
            raise SystemExit("the tour didn't close")
        shot(out, "check-tour-after")
    seed("light")
    start("BooksActivity")
    shot(out, "1-home")
    book = f"--es uri file://{DATA}/files/books/{BOOKS[0][0]}.txt --es title '{BOOKS[0][1]}' --es type txt"
    start("ReaderActivity", book)
    shot(out, "2-reader")
    tap((fa["Ask {0}"] if LANG == "fa" else "Ask {0}").replace("{0}", "Claude"))
    shot(out, "3-ai")
    if LANG == "en":  # adb can't type Persian
        tap("Who is this character again?")
        sh("input text Alice")
        sh("input keyevent 66")
        time.sleep(4)
        shot(out, "7-who")
        print("who:", [n.get("text") for n in screen() if n.get("text")])
        tap("Ask Claude")
        shot(out, "check-asked")
        print("opened:", sh("dumpsys activity activities | grep -m3 -E 'claude|ResumedActivity|chooser'", check=False))
    seed("light")
    start("LibraryActivity")
    shot(out, "4-library")
    start("StatsActivity")
    shot(out, "5-stats")
    seed("dark")
    start("BooksActivity")
    shot(out, "6-dark")
    seed("light")
    start("GetBooksActivity")
    shot(out, "9-discover")
    sh("input swipe 500 1700 500 500 400")
    time.sleep(2)
    shot(out, "check-discover-2")
    sh("input swipe 500 1700 500 500 400")
    time.sleep(2)
    shot(out, "check-discover-3")
    servers(out, fa)
    seed("light", fresh=True)
    start("BooksActivity")
    shot(out, "check-new-badge")
    start("AchievementsActivity")
    shot(out, "10-badges")
    sh(f"am broadcast -n {PKG}/.Reminder -a {PKG}.REMIND")  # nothing: the reminder is off
    seed("light")
    start("SettingsActivity")
    shot(out, "check-settings-top")
    for page in ("look", "reading", "ai", "data"):
        start("SettingsActivity", f"-f 0x18000000 --es page {page}")
        shot(out, f"check-settings-{page}")
    start("SettingsActivity", "-f 0x18000000")
    for _ in range(6):
        sh("input swipe 500 1800 500 400 200")
    time.sleep(2)
    shot(out, "check-settings")
    reminder(out)
    widget(out, fa)
    crash = sh("logcat -d -b crash", check=False)
    if PKG in crash:
        raise SystemExit(crash)


main()
