#!/usr/bin/env bash
# Used by .github/workflows/key-rotation-test.yml. Needs old.apk, new.apk and new2.apk, and a rooted emulator.
set -euo pipefail
pkg=com.akash.agni
fail() { echo "FAIL: $1"; exit 1; }
adb root >/dev/null; adb wait-for-device
id_of() { adb shell dumpsys package $pkg | grep -m1 firstInstallTime | tr -d '\r'; }

adb install old.apk
adb shell monkey -p $pkg -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 8      # the app makes its database
adb shell am force-stop $pkg
adb shell "echo my-data > /data/data/$pkg/files/marker"
db_before=$(adb shell "ls /data/data/$pkg/databases" | tr -d '\r' | sort | tr '\n' ' '); first=$(id_of)
[ -n "$db_before" ] || fail "the app made no database"

adb install -r new.apk || fail "1. the new key does not install over the old key"
echo "PASS: 1. the new key installs over the old key"
[ "$(adb shell cat /data/data/$pkg/files/marker | tr -d '\r')" = my-data ] || fail "2. the marker file is gone"
[ "$(adb shell "ls /data/data/$pkg/databases" | tr -d '\r' | sort | tr '\n' ' ')" = "$db_before" ] || fail "2. the databases changed"
[ "$(id_of)" = "$first" ] || fail "2. Android made a new install"
echo "PASS: 2. the data is still there ($db_before)"

if adb install -r old.apk; then fail "3. the old key alone replaced the app"; fi
echo "PASS: 3. the old key alone can't replace the app"
adb install -r new2.apk || fail "4. the next build with the new key does not install"
echo "PASS: 4. the next build with the new key installs"
adb shell monkey -p $pkg -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 6
adb shell pidof $pkg >/dev/null || fail "5. the app does not start"
echo "PASS: 5. the app starts"
