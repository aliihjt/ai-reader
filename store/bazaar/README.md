# The Cafe Bazaar edition

The same app as on GitHub, without three things, because of Bazaar's rules:

| Left out | Why |
|---|---|
| The app's own updater, and its "install apps" permission | Apps from Bazaar may only be updated by Bazaar |
| The donation row | Bazaar wants online payments to use approved gateways |
| "Get the Claude app" links | They can open other app stores |

The code for each edition is in `android/app/src/github` and `android/app/src/bazaar`; everything else is shared.
CI checks the Bazaar APK with `tools/check_bazaar.sh`.

## Files for the store page

`title.txt`, `short_description.txt`, `full_description.txt`, `whats_new.txt`, `icon.png` (512 × 512) and `screenshots/`
(taken from the Bazaar APK itself, on an Android emulator).

## Publish or update

1. Open the newest **Build** run for `main` under **Actions** and download **AIReader-bazaar-apk**.
   ✅ done when the ZIP holds `AIReader-bazaar.apk`.
2. In Bazaar's developer panel (https://developers.cafebazaar.ir), upload that APK.
3. Paste the texts from this folder, and add the icon and screenshots.
4. Send it for review.

Only upload APKs built from `main`: they are signed with the private key. Every later version must use the same key.
