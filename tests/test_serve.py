"""The laptop helper (web/serve.py): what it serves and what /net may fetch."""
import os
import sys
import threading
import unittest
import urllib.error
import urllib.request

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "web"))
import serve  # noqa: E402


class Allowed(unittest.TestCase):
    def test_book_and_poetry_sites(self):
        for url in ("https://gutendex.com/books/", "https://www.gutenberg.org/ebooks/1342.epub3.images",
                    "https://api.ganjoor.net/api/ganjoor/hafez/faal"):
            self.assertTrue(serve.allowed(url), url)

    def test_everything_else_is_refused(self):
        for url in ("http://gutendex.com/books/", "https://example.com/", "https://gutendex.com.evil.io/",
                    "file:///etc/passwd", "https://127.0.0.1/", "", "not a url"):
            self.assertFalse(serve.allowed(url), url)

    def test_fetch_refuses_without_network(self):
        status, _, body = serve.fetch("https://example.com/")
        self.assertEqual(status, 403)
        self.assertIn(b"not allowed", body)


class Server(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.httpd = serve.ThreadingHTTPServer(("127.0.0.1", 0), serve.Handler)
        cls.base = f"http://127.0.0.1:{cls.httpd.server_address[1]}"
        threading.Thread(target=cls.httpd.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.httpd.shutdown()
        cls.httpd.server_close()

    def get(self, path):
        try:
            with urllib.request.urlopen(self.base + path, timeout=5) as r:
                return r.status, r.headers, r.read()
        except urllib.error.HTTPError as e:
            return e.code, e.headers, e.read()

    def test_app_files(self):
        for path in serve.FILES:
            status, headers, _ = self.get(path)
            self.assertEqual(status, 200, path)
        status, headers, body = self.get("/")
        self.assertIn("text/html", headers["Content-Type"])
        self.assertIn(b"AI Reader", body)
        self.assertIn("frame-ancestors 'none'", headers["Content-Security-Policy"])

    def test_nothing_else(self):
        for path in ("/serve.py", "/../README.md", "/fonts/Vazirmatn-OFL.txt", "/fonts/", "/x"):
            self.assertEqual(self.get(path)[0], 404, path)

    def test_pdf_viewer_files(self):
        for path in ("/pdfjs/pdf.min.mjs", "/pdfjs/pdf.worker.min.mjs", "/pdfjs/standard_fonts/FoxitSerif.pfb",
                     "/pdfjs/cmaps/78-H.bcmap"):
            status, headers, _ = self.get(path)
            self.assertEqual(status, 200, path)
        self.assertIn("javascript", self.get("/pdfjs/pdf.min.mjs")[1]["Content-Type"])
        for path in ("/pdfjs/LICENSE", "/pdfjs/../serve.py", "/pdfjs/%2e%2e/serve.py", "/pdfjs/cmaps/../../index.html",
                     "/pdfjs/../../README.md", "/pdfjs/nothing.mjs"):
            self.assertEqual(self.get(path)[0], 404, path)

    def test_net_refuses_other_sites(self):
        self.assertEqual(self.get("/net?u=https%3A%2F%2Fexample.com%2F")[0], 403)
        self.assertEqual(self.get("/net")[0], 403)


if __name__ == "__main__":
    unittest.main()
