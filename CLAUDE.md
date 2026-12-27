# AI Reader — notes for contributors (and AI coding assistants)

A reading app with an AI helper, split out of Fedora Pad (github.com/aliihjt/Android-as-ubuntu-keyboard),
which keeps its own copy of the reader. Two versions with the same features wherever the platform allows:

- **Android app** (`android/`) — plain Java, no libraries, package `io.github.aliihjt.aireader`, minSdk 26.
  Home, Library, reader (PDF / EPUB / text), Discover (Gutenberg, Ganjoor poetry, Iranian stores, your own OPDS book servers),
  Saved (highlights, words, notes), Fal-e Hafez, audiobook, Settings, badges (`Achievements.java` ↔ `BADGES`), welcome tour, backup (`Backup.java`), self-update (`Update.java`).
  AI (`AiApp.java`) = Claude, ChatGPT or Gemini: questions and page pictures go to that AI's app through the
  share sheet, or to its website when the app isn't installed.
  Two editions share this code: `github` (self-update, donation link) and `bazaar` (neither; Cafe Bazaar's rules).
  What differs is in `src/github` and `src/bazaar` (`Store.java`, `Update.java`); see `store/bazaar/README.md`.
- **Web app for iPhone** (`web/index.html`, one file, no CDNs; PDFs use pdf.js kept in `web/pdfjs/`) — the same
  features in Safari. Books live in the browser (IndexedDB). `web/serve.py` serves it from a laptop and fetches
  Gutenberg / Ganjoor for the phone (`/net`, allow-listed). GitHub Pages hosts it too.

## Rules
- Keep the **Apple (iPadOS / Apple Books) look**, and the same design on both versions.
- Persian is a first-class language: RTL text, the bundled Vazirmatn font, Persian AI answers.
- Interface text is English in the code; `i18n/fa.json` gives the Persian for both apps (Android: `L.tr` / `L.t`,
  web: `tr` / `t`, plus automatic translation in `Theme.text` and `el()`). Text with numbers or names is a template:
  `L.t("{0} minutes a day", n)`. After editing fa.json run `python3 tools/i18n.py`; a test lists text without Persian.
  Layout must work right-to-left: margins and paddings use start/end, not left/right. AI prompts stay in English.
- Must work where **Google servers are blocked** (no Google fonts/CDNs; Persian features never depend on Google).
  GitHub must be enough for downloads and updates.
- Book HTML is untrusted: the web reader keeps only plain reading tags (`cleanChapter`); Android books may not load
  anything from the internet.
- The backup file format is shared by both versions (`Backup.KEYS` ↔ `BACKUP_KEYS` in `web/index.html`; a test checks it).
- Scripts never change firewall settings themselves; they print the command.
- `tests/` (run `python3 -m unittest discover -s tests`); CI also runs ruff, Android Lint and `node --check`.
- Releases: bump `VERSION`, add its section to `CHANGELOG.md`, push to `main` (see README › Releasing a new version).
  Every push to `main` also updates the `latest-apk` test build.
- User-facing text: simple English, short sentences, no jargon.
