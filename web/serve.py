#!/usr/bin/env python3
"""AI Reader for iPhone, iPad or any browser on the home Wi-Fi, served by the laptop.

    python3 web/serve.py            (Fedora / Linux / macOS)
    py web\\serve.py                 (Windows)

Then open the address it prints on the phone, and in Safari: Share > Add to Home Screen.

Besides the app's own files it has one helper, /net, that fetches free books
(Project Gutenberg) and Persian poetry (Ganjoor) for the phone: Safari is not
allowed to download them from those sites itself. Only those sites, only
HTTPS, at most 60 MB. Nothing else is shared, and nothing is changed on the
laptop: if the firewall blocks the phone, the command to allow it is printed.
"""
import argparse
import json
import os
import socket
import sys
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

WEB_DIR = os.path.dirname(os.path.abspath(__file__))
PORT = 8790
TYPES = {".html": "text/html; charset=utf-8", ".js": "text/javascript; charset=utf-8",
         ".mjs": "text/javascript; charset=utf-8", ".webmanifest": "application/manifest+json", ".png": "image/png",
         ".ttf": "font/ttf", ".pfb": "application/octet-stream", ".bcmap": "application/octet-stream"}
# the PDF viewer (pdf.js) and its font data: any file of these types inside web/pdfjs/
PDFJS_DIR = os.path.join(WEB_DIR, "pdfjs")
PDFJS_TYPES = {".mjs", ".pfb", ".ttf", ".bcmap"}
# the only files the app is made of; nothing else in the folder is served
FILES = {"/": "index.html", "/index.html": "index.html", "/sw.js": "sw.js",
         "/manifest.webmanifest": "manifest.webmanifest", "/icon.png": "icon.png", "/icon-512.png": "icon-512.png",
         "/fonts/Vazirmatn-Regular.ttf": "fonts/Vazirmatn-Regular.ttf",
         "/fonts/Vazirmatn-Bold.ttf": "fonts/Vazirmatn-Bold.ttf"}
NET_HOSTS = {"gutendex.com", "www.gutenberg.org", "gutenberg.org", "api.ganjoor.net"}
NET_MAX = 60 * 1024 * 1024


def allowed(url):
    """True for an HTTPS address on one of NET_HOSTS."""
    try:
        u = urlsplit(url)
    except ValueError:
        return False
    return u.scheme == "https" and u.hostname in NET_HOSTS


def pdfjs_file(path):
    """web/pdfjs/… for a /pdfjs/… address, or None (no way out of that folder, only its file types)."""
    if not path.startswith("/pdfjs/") or os.path.splitext(path)[1] not in PDFJS_TYPES:
        return None
    full = os.path.realpath(os.path.join(WEB_DIR, path.lstrip("/")))
    if not full.startswith(PDFJS_DIR + os.sep) or not os.path.isfile(full):
        return None
    return os.path.relpath(full, WEB_DIR)


class _Stay(urllib.request.HTTPRedirectHandler):
    """Follows redirects only within NET_HOSTS."""

    def redirect_request(self, req, fp, code, msg, hdrs, newurl):
        if not allowed(newurl):
            raise urllib.error.HTTPError(newurl, 403, "redirect not allowed", hdrs, fp)
        return super().redirect_request(req, fp, code, msg, hdrs, newurl)


def fetch(url):
    """(status, content type, body) for the web app's /net helper."""
    if not allowed(url):
        return 403, "application/json", json.dumps({"error": "not allowed"}).encode()
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "AIReader"})
        with urllib.request.build_opener(_Stay).open(req, timeout=40) as r:
            data = r.read(NET_MAX + 1)
            ctype = r.headers.get("Content-Type", "application/octet-stream")
    except urllib.error.HTTPError as err:
        return 502, "application/json", json.dumps({"error": f"{err.code} {err.reason}"[:200]}).encode()
    except (urllib.error.URLError, OSError, ValueError) as err:
        return 502, "application/json", json.dumps({"error": str(getattr(err, "reason", err))[:200]}).encode()
    if len(data) > NET_MAX:
        return 413, "application/json", json.dumps({"error": "too big"}).encode()
    return 200, ctype, data


class Handler(BaseHTTPRequestHandler):
    server_version = "AIReader"

    def do_GET(self):
        url = urlsplit(self.path)
        if url.path == "/net":
            status, ctype, data = fetch((parse_qs(url.query).get("u") or [""])[0])
            return self.reply(status, ctype, data, "no-store")
        name = FILES.get(url.path) or pdfjs_file(url.path)
        if not name:
            return self.reply(404, "text/plain", b"not found")
        try:
            with open(os.path.join(WEB_DIR, name), "rb") as f:
                data = f.read()
        except OSError:
            return self.reply(404, "text/plain", b"missing")
        return self.reply(200, TYPES.get(os.path.splitext(name)[1], "application/octet-stream"), data, "no-cache")

    def reply(self, status, ctype, data, cache="no-store"):
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", cache)
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Content-Security-Policy", "default-src 'self'; script-src 'self' 'unsafe-inline'; "
                         "style-src 'self' 'unsafe-inline'; img-src 'self' data: blob: https://www.gutenberg.org; font-src 'self' data:; worker-src 'self'; "
                         "connect-src 'self' https://api.ganjoor.net https://gutendex.com https://www.gutenberg.org; "
                         "frame-ancestors 'none'")
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, fmt, *args):  # quiet: one line per request is noise here
        pass


def lan_address():
    """The laptop's address on the home Wi-Fi (no packet is sent)."""
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("192.168.1.1", 9))
        return s.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        s.close()


def main(argv=None):
    p = argparse.ArgumentParser(description="Serve AI Reader to phones on the home Wi-Fi.")
    p.add_argument("--port", type=int, default=PORT)
    args = p.parse_args(argv)
    try:
        server = ThreadingHTTPServer(("0.0.0.0", args.port), Handler)
    except OSError as err:
        sys.exit(f"Port {args.port} is busy ({err}). Try: --port {args.port + 1}")
    print(f"\n  📖 AI Reader is ready. On the iPhone (same Wi-Fi), open:\n\n      http://{lan_address()}:{args.port}\n")
    print("  Then in Safari: Share › Add to Home Screen.")
    print("  If the phone can't open it, allow the port in the laptop's firewall:")
    if os.name == "nt":
        print(f'      netsh advfirewall firewall add rule name="AI Reader" dir=in action=allow protocol=TCP localport={args.port}')
    else:
        print(f"      sudo firewall-cmd --add-port={args.port}/tcp            (Fedora; add --permanent to keep it)")
    print("\n  Press Ctrl+C to stop.\n")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("Stopped.")


if __name__ == "__main__":
    main()
