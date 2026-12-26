#!/usr/bin/env bash
# The Cafe Bazaar edition must not update itself, link to other stores for installs, or ask for donations.
set -euo pipefail
apk=$1
aapt2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
fail=0
if "$aapt2" dump permissions "$apk" | grep -q REQUEST_INSTALL_PACKAGES; then
  echo "It asks to install apps."; fail=1
fi
for bad in nowpayments releases/latest PackageInstaller; do
  if unzip -p "$apk" 'classes*.dex' | grep -aq "$bad"; then echo "It still contains: $bad"; fail=1; fi
done
[ "$fail" = 0 ] && echo "Bazaar edition: OK"
exit "$fail"
