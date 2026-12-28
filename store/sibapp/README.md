# SibApp store page

Texts for the SibApp page of the iPhone app (developer.sibapp.com). The files come from the *iPhone app* workflow:

- the IPA: artifact `ipa-…`, unsigned; SibApp signs it itself
- pictures for **iPhone vertical** (the only ones SibApp insists on, 750 × 1334): artifact `ios-screenshots-iPhone SE`
- pictures for **iPhone X vertical** (1125 × 2436): artifact `ios-screenshots-Pro Max`, made smaller
- the icon: `ios/Assets.xcassets/AppIcon.appiconset/icon.png`, made 512 × 512

What the panel checks:

- Bundle ID: `io.github.aliihjt.aireader`
- Names: at most 30 characters, and the Persian one must contain the name under the icon (AI Reader)
- Summaries: at most 50 characters. Descriptions: at most 4000 (a test checks these)
- Pictures: from the iPhone app and its newest version, no Android phone, no watermark or logo; 5 or more is best
- No donation link inside the app; needs iOS 16.4 or newer (EPUB files)
