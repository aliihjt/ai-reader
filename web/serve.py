#!/usr/bin/env python3
"""AI Reader for iPhone, iPad or any browser on the home Wi-Fi, served by the laptop.

    python3 web/serve.py            (Fedora / Linux / macOS)
    py web\\serve.py                 (Windows)

Then open the address it prints on the phone, and in Safari: Share > Add to Home Screen.

Besides the app's own files it has one helper, /net, that fetches free books
(Project Gutenberg) and Persian poetry (Ganjoor) for the phone: Safari is not
allowed to download them from those sites itself. Only those sites, only
HTTPS, at most 60 MB. A second helper, /page, fetches one web article for
"Save a web article": public sites only (never the laptop, the router or other
devices at home), web pages only, at most 5 MB, handed to the app as a download
so it never runs as part of the app. Nothing else is shared, and nothing is
changed on the laptop: if the firewall blocks the phone, the command to allow it
is printed.
"""
import argparse
import http.client
import ipaddress
import json
import os
import socket
import ssl
import sys
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urljoin, urlsplit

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
PAGE_MAX = 5 * 1024 * 1024
PAGE_TYPES = {"text/html", "application/xhtml+xml", "text/plain"}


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


def public_address(host, port):
    """An address for host when every address it has is on the public internet, else None."""
    try:
        infos = socket.getaddrinfo(host, port, type=socket.SOCK_STREAM)
        ips = [ipaddress.ip_address(i[4][0].split("%")[0]) for i in infos]
    except (OSError, UnicodeError, ValueError):
        return None
    ips = [ip.ipv4_mapped if ip.version == 6 and ip.ipv4_mapped else ip for ip in ips]
    if not ips or not all(ip.is_global and not ip.is_multicast for ip in ips):
        return None
    return str(ips[0])


def page_target(url):
    """(scheme, host, port, path, address) for a web article /page may fetch, or None."""
    try:
        u = urlsplit(url)
        port = u.port
    except ValueError:
        return None
    if u.scheme not in ("http", "https") or not u.hostname or u.username or u.password:
        return None
    default = 443 if u.scheme == "https" else 80
    if port not in (None, default):
        return None
    ip = public_address(u.hostname, default)
    if not ip:
        return None
    return u.scheme, u.hostname, default, (u.path or "/") + ("?" + u.query if u.query else ""), ip


class _PinnedHTTP(http.client.HTTPConnection):
    """Connects to the address that was checked, not to whatever the name resolves to a moment later."""

    def __init__(self, host, port, ip):
        super().__init__(host, port, timeout=30)
        self.ip = ip

    def connect(self):
        self.sock = socket.create_connection((self.ip, self.port), self.timeout)


class _PinnedHTTPS(http.client.HTTPSConnection):
    def __init__(self, host, port, ip):
        super().__init__(host, port, timeout=30, context=ssl.create_default_context())
        self.ip = ip

    def connect(self):
        sock = socket.create_connection((self.ip, self.port), self.timeout)
        self.sock = self._context.wrap_socket(sock, server_hostname=self.host)


def fetch_page(url):
    """(status, content type, body) for the web app's /page helper (Save a web article)."""
    def error(status, why):
        return status, "application/json", json.dumps({"error": why[:200]}).encode()

    for _ in range(6):  # the page, or up to 5 redirects, each one checked again
        target = page_target(url)
        if not target:
            return error(403, "not allowed")
        scheme, host, port, path, ip = target
        con = (_PinnedHTTPS if scheme == "https" else _PinnedHTTP)(host, port, ip)
        try:
            con.request("GET", path, headers={"User-Agent": "Mozilla/5.0 AIReader",
                                              "Accept": "text/html,application/xhtml+xml,text/plain"})
            r = con.getresponse()
            if r.status in (301, 302, 303, 307, 308) and r.getheader("Location"):
                url = urljoin(url, r.getheader("Location"))
                continue
            if r.status >= 400:
                return error(502, f"{r.status} {r.reason}")
            ctype = r.getheader("Content-Type") or "text/html"
            if ctype.split(";")[0].strip().lower() not in PAGE_TYPES:
                return error(415, "not a web page")
            data = r.read(PAGE_MAX + 1)
        except (OSError, http.client.HTTPException, ValueError) as err:
            return error(502, str(err))
        finally:
            con.close()
        if len(data) > PAGE_MAX:
            return error(413, "too big")
        return 200, ctype, data
    return error(502, "too many redirects")


class Handler(BaseHTTPRequestHandler):
    server_version = "AIReader"

    def do_GET(self):
        url = urlsplit(self.path)
        if url.path == "/net":
            status, ctype, data = fetch((parse_qs(url.query).get("u") or [""])[0])
            return self.reply(status, ctype, data, "no-store")
        if url.path == "/page":
            status, ctype, data = fetch_page((parse_qs(url.query).get("u") or [""])[0])
            if status != 200:
                return self.reply(status, ctype, data)
            # handed over as a download: the page's own HTML never runs as part of the app
            return self.reply(200, "application/octet-stream", data, "no-store",
                              {"X-Page-Type": ctype, "Content-Disposition": "attachment"})
        name = FILES.get(url.path) or pdfjs_file(url.path)
        if not name:
            return self.reply(404, "text/plain", b"not found")
        try:
            with open(os.path.join(WEB_DIR, name), "rb") as f:
                data = f.read()
        except OSError:
            return self.reply(404, "text/plain", b"missing")
        return self.reply(200, TYPES.get(os.path.splitext(name)[1], "application/octet-stream"), data, "no-cache")

    def reply(self, status, ctype, data, cache="no-store", extra=None):
        self.send_response(status)
        for k, v in (extra or {}).items():
            self.send_header(k, v)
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
