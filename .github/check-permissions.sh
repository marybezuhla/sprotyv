#!/usr/bin/env bash
# Every permission in the APK must be on this list; anything else (internet above all) fails.
set -euo pipefail
APK="$1"
AAPT=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
"$AAPT" dump permissions "$APK" > permissions.txt
cat permissions.txt
grep -q '^package:' permissions.txt || { echo "::error::Could not read permissions"; exit 1; }
# Release 1.0: no internet. Each permission is added here on purpose:
# USE_BIOMETRIC: the settings lock opens Android's own PIN window (no prompt, PIN never seen)
# POST_NOTIFICATIONS: notifications the owner switches on (Android asks first)
# RECEIVE_BOOT_COMPLETED: alarms of those notifications planned again after a restart
# HIDE_OVERLAY_WINDOWS: other apps' floating windows are hidden over the screens of My data
ALLOWED=" ua.sprotyv.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION android.permission.USE_BIOMETRIC android.permission.POST_NOTIFICATIONS android.permission.RECEIVE_BOOT_COMPLETED android.permission.HIDE_OVERLAY_WINDOWS "
for p in $(grep -oE "name='[^']+'" permissions.txt | sed "s/name='//;s/'//"); do
  case "$ALLOWED" in
    *" $p "*) ;;
    *) echo "::error::Unexpected permission: $p"; exit 1 ;;
  esac
done
echo "Permissions OK"
