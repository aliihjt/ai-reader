"""Book servers (OPDS): Opds.java against a small server that behaves like Calibre and its relatives."""
import base64
import hashlib
import re
import shutil
import subprocess
import tempfile
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "android/app/src/main/java/io/github/aliihjt/aireader/Opds.java"
ATOM = "application/atom+xml;profile=opds-catalog"

HOME = f"""<?xml version="1.0"?>
<feed xmlns="http://www.w3.org/2005/Atom"><title>My  books</title>
<link rel="search" type="application/opensearchdescription+xml" href="/osd.xml"/>
<entry><title>By author</title><link rel="subsection" type="{ATOM};kind=acquisition" href="books?a=1&amp;b=2"/>
<content type="text">Sorted by name</content></entry>
<entry><title>Nothing to open</title><link rel="alternate" type="text/html" href="/x"/></entry></feed>"""

BOOKS = """<?xml version="1.0"?>
<a:feed xmlns:a="http://www.w3.org/2005/Atom"><a:title>Books</a:title><a:author><a:name>Server</a:name></a:author>
<a:link rel="next" href="?page=2" type="application/atom+xml"/>
<a:entry><a:title>گلستان</a:title><a:author><a:name>سعدی</a:name></a:author><a:author><a:name>B</a:name></a:author>
<a:link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/get/1.pdf"/>
<a:link rel="http://opds-spec.org/acquisition/open-access" type="application/epub+zip" href="/get/my book.epub"/>
<a:link rel="http://opds-spec.org/image/thumbnail" type="image/jpeg" href="/t/1"/>
<a:link rel="related" type="application/atom+xml" href="/more"/>
<a:content type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml"><p>One <b>two</b></p><p>three</p></div></a:content></a:entry>
<a:entry><a:title>Comic</a:title><a:link rel="http://opds-spec.org/acquisition" type="application/x-cbz" href="/get/2"/></a:entry>
<a:entry><a:title>Shop</a:title><a:link rel="http://opds-spec.org/acquisition/buy" type="application/epub+zip" href="/buy"/></a:entry>
</a:feed>"""

OSD = """<OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
<Url type="text/html" template="/html?q={searchTerms}"/>
<Url type="application/atom+xml" template="/find?q={searchTerms}&amp;p={startPage?}&amp;l={language?}"/></OpenSearchDescription>"""


class Fake(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def send(self, code, body="", kind="application/atom+xml", **headers):
        data = body.encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(data)))
        for k, v in headers.items():
            self.send_header(k.replace("_", "-"), v)
        self.end_headers()
        self.wfile.write(data)

    def allowed(self):
        login, mode = self.headers.get("Authorization", ""), self.server.mode
        self.server.seen.append((self.path, login.split(" ")[0]))
        if mode == "open":
            return True
        if mode == "basic":
            return login == "Basic " + base64.b64encode("سارا:pass:1".encode()).decode()
        f = dict(re.findall(r'(\w+)="?([^",]*)"?', login))
        if not login.startswith("Digest ") or f.get("uri") != self.path or f.get("nonce") != "n1":
            return False

        def h(s):
            return hashlib.md5(s.encode()).hexdigest()
        return f["response"] == h(":".join([h("ali:calibre:secret"), "n1", f["nc"], f["cnonce"], "auth", h("GET:" + self.path)]))

    def do_GET(self):
        if not self.allowed():
            ask = 'Digest realm="calibre", nonce="n1", algorithm="MD5", qop="auth"' if self.server.mode == "digest" else 'Basic realm="x"'
            return self.send(401, WWW_Authenticate=ask)
        path = self.path.split("?")[0]
        if path == "/opds/":
            return self.send(301, Location="/opds")
        if path == "/away":
            return self.send(302, Location=self.server.other + "/opds")
        pages = {"/opds": HOME, "/books": BOOKS, "/osd.xml": OSD}
        if path in pages:
            return self.send(200, pages[path])
        if path == "/find":
            return self.send(200, f'<feed xmlns="http://www.w3.org/2005/Atom"><title>{self.path.replace("&", "&amp;")}</title></feed>')
        if path == "/get/my%20book.epub":
            return self.send(200, "PK\x03\x04 book", "application/epub+zip")
        if path in ("/", "/login"):
            return self.send(200, "<!DOCTYPE html><html><p>Hello<br></html>", "text/html")
        if path == "/evil":
            return self.send(200, f'<!DOCTYPE feed [<!ENTITY x SYSTEM "{SRC.as_uri()}">]>'
                                  '<feed xmlns="http://www.w3.org/2005/Atom"><title>a&x;b</title></feed>')
        self.send(404)


@unittest.skipUnless(shutil.which("javac"), "needs javac")
class OpdsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.dir = tempfile.TemporaryDirectory()
        subprocess.run(["javac", "-encoding", "UTF-8", "-d", cls.dir.name, str(SRC), str(ROOT / "tests/OpdsCheck.java")],
                       check=True, capture_output=True)

    @classmethod
    def tearDownClass(cls):
        cls.dir.cleanup()

    def serve(self, mode="open"):
        s = ThreadingHTTPServer(("127.0.0.1", 0), Fake)
        s.mode, s.seen, s.url = mode, [], f"http://127.0.0.1:{s.server_address[1]}"
        threading.Thread(target=s.serve_forever, daemon=True).start()
        self.addCleanup(s.server_close)
        self.addCleanup(s.shutdown)
        return s

    def java(self, *args):
        r = subprocess.run(["java", "-Dfile.encoding=UTF-8", "-Dsun.jnu.encoding=UTF-8", "-cp", self.dir.name,
                            "io.github.aliihjt.aireader.OpdsCheck", *args], capture_output=True, check=True,
                           env={"LC_ALL": "C.UTF-8", "PATH": __import__("os").environ["PATH"]})
        return r.stdout.decode("utf-8").splitlines()

    def test_addresses(self):
        self.assertEqual(self.java("address", "192.168.1.5:8083/opds", "calibre.local:8080", "nas", "books.example.com/opds",
                                   "http://books.example.com", "8.8.8.8", "100.100.1.2:80", "opds://nas/opds", "a b", "u:p@nas", ""),
                         ["http://192.168.1.5:8083/opds", "http://calibre.local:8080", "http://nas", "https://books.example.com/opds",
                          "http://books.example.com", "https://8.8.8.8", "http://100.100.1.2:80", "http://nas/opds", "null", "null", "null"])

    def test_digest_example_from_the_standard(self):
        q = ('Digest realm="http-auth@example.org", qop="auth, auth-int", algorithm={}, '
             'nonce="7ypf/xlj9XXwfDPEoM4URrv/xwf94BcCAzFZH4GiTo0v", opaque="FQhe/qaU925kfnzjCev0ciny7QMkPqMAFRtzCUYo5tdS"')
        for alg, answer in (("MD5", "8ca523f5e9506fed4657c9700eebdbec"),
                            ("SHA-256", "753927fa0e85d155564e2e272a28d1802ca10daf4496794697cf8db5856cb6c1")):
            got = self.java("digest", q.format(alg), "Mufasa", "Circle of Life", "/dir/index.html",
                            "f2/wE4q74E6zIJEtWaHKaf5wv/H5QzzpXusqGemxURZJ")
            self.assertIn(f'response="{answer}"', got[0])

    def test_finds_the_catalog(self):
        s = self.serve()
        self.assertEqual(self.java("find", s.url, "", ""), [s.url + "/opds"])
        self.assertEqual(self.java("find", s.url + "/login", "", ""), ["ERROR NotACatalog"])

    def test_folders_and_books(self):
        s = self.serve()
        self.assertEqual(self.java("feed", s.url, "", "", s.url + "/opds/"),
                         ["feed|My books|", f"folder|By author||{s.url}/books?a=1&b=2|||Sorted by name"])
        self.assertEqual(self.java("feed", s.url, "", "", s.url + "/books"),
                         [f"feed|Books|{s.url}/books?page=2",
                          f"book|گلستان|سعدی, B|epub|{s.url}/get/my%20book.epub||{s.url}/t/1|One two/three",
                          "book|Comic||||CBZ||"])
        self.assertEqual(self.java("get", s.url, "", "", s.url + "/get/my%20book.epub", "epub"), ["true"])
        self.assertEqual(self.java("get", s.url, "", "", s.url + "/login", "epub"), ["false"])

    def test_search(self):
        s = self.serve()
        self.assertEqual(self.java("search", s.url + "/opds", "", "", "شاه & co"),
                         ["feed|/find?q=%D8%B4%D8%A7%D9%87%20%26%20co&p=1&l=|"])

    def test_basic_password(self):
        s = self.serve("basic")
        self.assertEqual(self.java("find", s.url, "سارا", "pass:1"), [s.url + "/opds"])
        self.assertEqual(self.java("find", s.url, "سارا", "no"), ["ERROR LoginNeeded true"])
        self.assertEqual(self.java("find", s.url, "", ""), ["ERROR LoginNeeded false"])

    def test_digest_password(self):
        s = self.serve("digest")
        self.assertEqual(self.java("find", s.url, "ali", "secret"), [s.url + "/opds"])
        self.assertNotIn("Basic", [login for _, login in s.seen])  # the password itself is never sent
        self.assertEqual(self.java("find", s.url, "ali", "no"), ["ERROR LoginNeeded true"])

    def test_password_stays_with_its_server(self):
        other, s = self.serve(), self.serve("basic")
        s.other = other.url
        self.assertEqual(self.java("feed", s.url, "سارا", "pass:1", s.url + "/away")[0], "feed|My books|")
        self.assertIn(("/away", "Basic"), s.seen)
        self.assertEqual([login for _, login in other.seen], [""])

    def test_no_password_over_plain_http_on_the_internet(self):
        self.assertEqual(self.java("find", "http://8.8.8.8.invalid", "", "")[0], "ERROR UnknownHostException")
        code = SRC.read_text(encoding="utf-8")
        self.assertRegex(code, r"if \(login != null\) checkSafe\(u\);\s+HttpURLConnection c = connect\(u\);")

    def test_a_feed_cannot_open_files(self):
        s = self.serve()
        self.assertEqual(self.java("feed", s.url, "", "", s.url + "/evil")[0], "feed|ab|")


if __name__ == "__main__":
    unittest.main()
