"""Prints the web app's script, so CI can check it with `node --check`."""
import os
import re

html = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "web", "index.html"), encoding="utf-8").read()
print("\n".join(re.findall(r"<script>(.*?)</script>", html, re.S)))
