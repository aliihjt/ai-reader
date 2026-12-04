# AI Reader — what the owner wants (read this first)

A reading app with an AI helper, split out of Fedora Pad (github.com/aliihjt/Android-as-ubuntu-keyboard),
which keeps its own copy of the reader. Two versions with the same features wherever the platform allows:

- **Android app** (`android/`) — plain Java, no libraries, package `io.github.aliihjt.aireader`, minSdk 26.
  Library (the first screen), reader (PDF / EPUB / text), Get Books (Gutenberg, Ganjoor poetry, Iranian stores),
  Highlights, Words, Notes, Fal-e Hafez, audiobook (read aloud in the background), Settings.
  AI = the official Claude app (`ClaudeApp.java`): questions and page pictures go to it through the share sheet.
- **Web app for iPhone** (`web/index.html`, one file, no CDNs; PDFs use pdf.js kept in `web/pdfjs/`) — the same library, reader,
  highlights, words, notes, Get Books and Fal-e Hafez in Safari. Books live in the browser (IndexedDB).
  `web/serve.py` serves it from the laptop and fetches Gutenberg / Ganjoor for the phone (`/net`, allow-listed).
  On GitHub Pages it runs without the laptop when the repo is public.

## The owner
- Persian-speaking, in Iran. Answer in **simple English with a short Persian summary**; short, clear, no jargon.
- Not a developer: exact copy-paste steps, numbered, with a "✅ done when …" check for each.
- Ask questions when a request is unclear instead of guessing.
- Keep the **Apple (iPadOS) look**. Persian everywhere: RTL text, Vazirmatn font (bundled), Persian AI answers.

## Constraints
- **Google servers are blocked** on the owner's network; GitHub works. No Google fonts/CDNs; Persian features
  must not depend on Google. The APK is published by CI to this repo's `latest-apk` release.
- Scripts never change firewall settings themselves; they print the command.
- Book HTML is untrusted: the web reader keeps only plain reading tags (`cleanChapter`), never scripts or links out.
- `tests/` (run `python3 -m unittest discover -s tests`); CI also runs ruff, Android Lint and `node --check`.
- Only pushes to `main` publish the APK.
