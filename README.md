# 📖 AI Reader

**A free, open-source e-book reader that lets you ask Claude, ChatGPT or Gemini about what you're reading. No API key needed.**

EPUB and PDF · highlights and notes · read aloud · full Persian support · no ads, no accounts, no tracking

**[⬇️ Download for Android](https://github.com/aliihjt/ai-reader/releases/latest)** · **[Get it on Uptodown](https://ai-reader.en.uptodown.com/android)** · **[Open the web app (iPhone)](https://aliihjt.github.io/ai-reader/)** · [How to install](#install-on-android)

<p align="center"><img src="docs/ai-reader-demo.gif" width="300" alt="Demo: open a book, change the reading theme, then open the AI helper menu"></p>

![AI Reader: Home, a book, the AI helper menu and the Persian interface](docs/ai-reader-strip.png)

AI Reader is free for everyone. If it helps you read more, you can support its development:

<a href="https://nowpayments.io/donation/aliihjt"><img src="https://img.shields.io/badge/Donate_with-crypto-F7931A?style=for-the-badge&logo=bitcoin&logoColor=white" alt="Donate with crypto" height="35"></a>

Made from the e-book reader of [Fedora Pad](https://github.com/aliihjt/Android-as-ubuntu-keyboard).

| | Android app | iPhone web app |
|---|---|---|
| Apple Books look: Home · Library · Discover · Saved tab bar, sheets, line icons | ✅ | ✅ |
| Library with book covers (from the EPUB / PDF), progress, “Continue reading”, search, sort | ✅ | ✅ |
| Reading themes: Original, Quiet, Paper, Bold, Calm, Night (tap **Aa**) | ✅ | ✅ |
| EPUB and text books | ✅ | ✅ |
| PDF | ✅ in the app (zoom, reading themes) | ✅ in the app (zoom, reading themes, AI on the page's text) |
| ✨ AI reading helper (summary, quiz, explain, key words, Persian summary) | ✅ Claude, ChatGPT or Gemini app (or website) | ✅ claude.ai, chatgpt.com or Gemini (or their apps) |
| 🕵️ “Who is this character again?”: uses only the pages you’ve already read | ✅ EPUB and text | ✅ EPUB, text and PDF |
| Pick your main AI in Settings, plus “Ask another AI…” in every AI menu | ✅ | ✅ |
| Select text → Ask the AI, Highlight, Save word, Note | ✅ | ✅ |
| Highlights (colours, notes, export to Markdown) | ✅ | ✅ |
| Words list with meaning from the AI / Wiktionary | ✅ | ✅ |
| Read aloud | ✅ also in the background (audiobook) | ✅ while the page is open |
| Daily goal, streak, week | ✅ | ✅ |
| 🏆 Badges for streaks, hours, finished books, highlights and words | ✅ | ✅ |
| 📱 Home Screen widget: goal, streak and “continue reading” | ✅ | – |
| 📊 Reading Stats: minutes per day and month, streaks, books finished this year | ✅ | ✅ |
| 🔔 Daily reminder (skipped when the goal is met) | ✅ notification, and “Save my streak” | ✅ as a daily Calendar event |
| 🔖 Bookmarks and 🔍 search inside a book | ✅ EPUB and text | ✅ EPUB, text and PDF |
| 📄 Page-turn mode (tap or swipe the sides, no scrolling) | ✅ | ✅ |
| ✨ “Previously in this book”: a no-spoiler AI recap after a few days away | ✅ | ✅ |
| 📚 Shelves (“Want to read” and your own) | ✅ | ✅ |
| 🔗 Save a web article as a book | ✅ paste a link or Share › AI Reader | ✅ via the laptop helper, or paste the text |
| Free classics (Project Gutenberg) | ✅ | ✅ via the laptop helper |
| 🏠 Your own book server (Calibre, Calibre-Web, Kavita, Komga: any OPDS catalog) | ✅ Discover › Your book servers | – (Safari can’t reach them) |
| Persian poetry from Ganjoor, 🎲 Fal-e Hafez | ✅ | ✅ |
| Iranian book stores (Taaghche, Fidibo, Ketabrah…) | ✅ | ✅ |
| Persian: RTL text, Vazirmatn font (built in), Persian AI answers | ✅ | ✅ |
| 🇮🇷 Persian interface (فارسی): right-to-left, Persian digits, Iranian calendar (Settings › Language and look) | ✅ | ✅ |
| Black & white screen mode | ✅ | ✅ |
| Notes | ✅ | ✅ |
| Back up / restore highlights, words, notes (one file for both) | ✅ | ✅ |

AI goes to **Claude, ChatGPT or Gemini** (Settings › AI › Main AI): on Android the AI's own app (or its website when the
app isn't installed), on iPhone its website (which opens the app when installed). The question is also copied, so you
can paste it if needed. Nothing else depends on Google servers; Gemini is a Google service, so it needs a VPN where
Google is blocked.

---

## Install on Android

1. On the phone or tablet, open **https://github.com/aliihjt/ai-reader/releases/latest** in the browser.
   ✅ done when you see **AIReader.apk** under *Assets*.
2. Tap **AIReader.apk** to download it, then open it and tap **Install**
   (allow “Install unknown apps” for your browser if Android asks).
   ✅ done when **AI Reader** (indigo book icon) is on the home screen.
3. Open it, tap **＋** and pick your PDF / EPUB files, or get a free classic in **Discover**.
   ✅ done when your books appear in the Library.
4. Optional: install the free **Claude** or **ChatGPT** app (or **Gemini**), and pick it in Settings › AI › Main AI.

**Updates:** the app checks GitHub once a day and shows a note on Home; or tap Settings › App update ›
**Check for updates**. Your books and highlights stay.

**Moving to a new device:** Settings › Your data › **Back up**, then **Restore from a backup** on the other
device. The same file works in the iPhone version.

**Your own book server:** Discover › **Your book servers** › **Add a book server**. Type its address, such as
`192.168.1.20:8083` (the app finds `/opds` by itself; for Kavita paste the whole OPDS link from your user settings), and
your user name and password if it has them. Plain `http` addresses work at home and over Tailscale; on the internet a
password needs `https`. EPUB, PDF and text books can be downloaded.

## Use on iPhone

**From the laptop (also downloads free books):**

1. On the laptop, in a terminal:
   ```bash
   git clone https://github.com/aliihjt/ai-reader.git
   cd ai-reader && python3 web/serve.py
   ```
   (Windows: `py web\serve.py`.)
   ✅ done when it prints an address like `http://192.168.1.20:8790`.
2. On the iPhone (same Wi-Fi), open that address in **Safari**.
   ✅ done when you see **Library**. If it doesn't open, run the firewall command `serve.py` printed
   (Fedora: `sudo firewall-cmd --add-port=8790/tcp`) and try again.
3. In Safari tap **Share › Add to Home Screen**.
   ✅ done when **AI Reader** is on the iPhone's Home Screen.

Books you add are kept on the iPhone, so you can read without the laptop. The laptop is only needed to
download free Gutenberg books and web articles (Safari can't download them from those sites by itself).
The helper only fetches public websites: never the laptop itself, the router or other devices at home.

**Without the laptop (GitHub Pages):** once **Settings › Pages › Source** is set to **GitHub Actions**,
every push to `main` publishes the web app at **https://aliihjt.github.io/ai-reader/**.
Your own files and Persian poetry work there; Gutenberg downloads may not.

---

## How it's built

```
android/            the Android app: plain Java, no libraries (package io.github.aliihjt.aireader, minSdk 26)
  BooksActivity     the Library (first screen), HomeCards = Continue reading + daily goal
  ReaderActivity    PDF / EPUB / text reader, AI helper, highlights, read aloud
  GetBooksActivity  Gutenberg, Ganjoor poetry, Iranian stores;  PoemActivity = one poem / Fal-e Hafez
  CatalogActivity   a book server (OPDS): Opds = feeds and log-in, Catalogs = the saved servers
  HighlightsActivity, VocabActivity (Words), NotesActivity, SettingsActivity, AudiobookService
web/index.html      the iPhone web app, one file (its own small EPUB/ZIP reader)
web/pdfjs/          Mozilla pdf.js 4.10.38 legacy build (Apache-2.0), kept here so PDFs need no other site
web/serve.py        serves the web app from the laptop and fetches Gutenberg / Ganjoor for it
i18n/fa.json        the Persian interface for both apps (English text → Persian); after editing it,
                    run python3 tools/i18n.py to copy it into web/index.html
tests/              python3 -m unittest discover -s tests
```

Every push builds the APK (with Android Lint) and runs the tests; pushes to `main` publish
`AIReader.apk` to the `latest-apk` release.

### Signing key

Official APKs (the numbered releases) are signed with a private key. Its certificate fingerprint is:

```
SHA-256: AA:98:FD:23:38:40:FB:29:89:67:39:01:D5:4D:23:93:61:74:67:2C:81:66:1E:0A:AA:A7:2E:6B:3F:0F:E0:28
```

CI uses it when the repo has the secrets `AIREADER_KEYSTORE` (the .jks file in base64), `AIREADER_KEYSTORE_PASSWORD`,
`AIREADER_KEY_ALIAS` and `AIREADER_KEY_PASSWORD`. Without them (forks, your own computer) the APK is signed with
the public `android/debug.keystore`, and no numbered release is published.

### Releasing a new version

1. Put the new number in `VERSION` (for example `1.1.0`).
2. Add a `## 1.1.0` section at the top of `CHANGELOG.md` with what's new (people see it in the app).
3. Push to `main`. CI publishes the release `v1.1.0`, and the apps offer it as an update.

Every push to `main` also updates the [test build](https://github.com/aliihjt/ai-reader/releases/tag/latest-apk).

## Privacy

No accounts, no ads, no tracking: see [PRIVACY.md](PRIVACY.md).

## License

AI Reader is free software under the [GNU General Public License v3.0](LICENSE): you may use, study, share and
change it; shared or changed versions must stay under the same license.

Included: the [Vazirmatn](https://github.com/rastikerdar/vazirmatn) font (SIL Open Font License, `android/app/src/main/assets/fonts/Vazirmatn-OFL.txt`)
and Mozilla [pdf.js](https://github.com/mozilla/pdf.js) (Apache-2.0, `web/pdfjs/LICENSE`).
