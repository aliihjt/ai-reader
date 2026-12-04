# 📖 AI Reader

A calm reading app with an AI reading helper, for an **Android tablet** and as a **web app on iPhone**.
Made from the e-book reader of [Fedora Pad](https://github.com/aliihjt/Android-as-ubuntu-keyboard).

| | Android app | iPhone web app |
|---|---|---|
| Apple Books look: Home · Library · Discover · Saved tab bar, sheets, line icons | ✅ | ✅ |
| Library with book covers (from the EPUB / PDF), progress, “Continue reading”, search, sort | ✅ | ✅ |
| Reading themes: Original, Quiet, Paper, Bold, Calm, Night (tap **Aa**) | ✅ | ✅ |
| EPUB and text books | ✅ | ✅ |
| PDF | ✅ in the app (zoom, reading themes) | ✅ in the app (zoom, reading themes, AI on the page's text) |
| ✨ AI reading helper (summary, quiz, explain, key words, Persian summary) | ✅ Claude, ChatGPT or Gemini app (or website) | ✅ claude.ai, chatgpt.com or Gemini (or their apps) |
| Pick your main AI in Settings, plus “Ask another AI…” in every AI menu | ✅ | ✅ |
| Select text → Ask the AI, Highlight, Save word, Note | ✅ | ✅ |
| Highlights (colours, notes, export to Markdown) | ✅ | ✅ |
| Words list with meaning from the AI / Wiktionary | ✅ | ✅ |
| Read aloud | ✅ also in the background (audiobook) | ✅ while the page is open |
| Daily goal, streak, week | ✅ | ✅ |
| Free classics (Project Gutenberg) | ✅ | ✅ via the laptop helper |
| Persian poetry from Ganjoor, 🎲 Fal-e Hafez | ✅ | ✅ |
| Iranian book stores (Taaghche, Fidibo, Ketabrah…) | ✅ | ✅ |
| Persian: RTL text, Vazirmatn font (built in), Persian AI answers | ✅ | ✅ |
| Black & white screen mode | ✅ | ✅ |
| Notes | ✅ | ✅ |
| Back up / restore highlights, words, notes | — | ✅ |

AI goes to **Claude, ChatGPT or Gemini** (Settings › Main AI): on Android the AI's own app (or its website when the
app isn't installed), on iPhone its website (which opens the app when installed). The question is also copied, so you
can paste it if needed. Nothing else depends on Google servers; Gemini is a Google service, so it needs a VPN where
Google is blocked.

---

## Install on the Android tablet

1. On the tablet, open **https://github.com/aliihjt/ai-reader/releases/tag/latest-apk** in the browser.
   ✅ done when you see **AIReader.apk** in the list.
2. Tap **AIReader.apk** to download it, then open it and tap **Install**
   (allow “Install unknown apps” for your browser if Android asks).
   ✅ done when **AI Reader** (indigo book icon) is on the home screen.
3. Open it, tap **＋ Add books** and pick your PDF / EPUB files, or **📚 Get free books**.
   ✅ done when your books appear in the Library.
4. Optional: install the free **Claude** or **ChatGPT** app (or **Gemini**), and pick it in Settings › Main AI.

To update: install the newest AIReader.apk the same way (your books and highlights stay).
It installs next to Fedora Pad; the two don't share data.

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
download free Gutenberg books (Safari can't download them from Gutenberg by itself).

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
  HighlightsActivity, VocabActivity (Words), NotesActivity, SettingsActivity, AudiobookService
web/index.html      the iPhone web app, one file (its own small EPUB/ZIP reader)
web/pdfjs/          Mozilla pdf.js 4.10.38 legacy build (Apache-2.0), kept here so PDFs need no other site
web/serve.py        serves the web app from the laptop and fetches Gutenberg / Ganjoor for it
tests/              python3 -m unittest discover -s tests
```

Every push builds the APK (with Android Lint) and runs the tests; pushes to `main` publish
`AIReader.apk` to the `latest-apk` release.

### Signing key

Without secrets the APK is signed with the public `android/debug.keystore`, so updates install over each other.
For a private key, add the repo secrets `AIREADER_KEYSTORE` (the .jks file in base64),
`AIREADER_KEYSTORE_PASSWORD`, `AIREADER_KEY_ALIAS` and `AIREADER_KEY_PASSWORD`
(uninstall the old app once when switching keys).

Fonts: [Vazirmatn](https://github.com/rastikerdar/vazirmatn) (SIL Open Font License, `android/app/src/main/assets/fonts/Vazirmatn-OFL.txt`).
