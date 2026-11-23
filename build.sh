#!/bin/sh
# Builds a signed APK without Gradle: aapt + javac + d8 (or dx) + apksigner.
# Android Studio / Gradle builds the same sources the usual way.
#
#   ANDROID_JAR=$ANDROID_HOME/platforms/android-36/android.jar \
#   KEYSTORE=~/keys/705-control.jks KEY_PASS=... ./build.sh
#
# ANDROID_JAR  android.jar to compile against (API 36)
# RES_JAR      android.jar for aapt (defaults to ANDROID_JAR; aapt 1 can't read the API 36 one)
# KEYSTORE     signing keystore, KEY_ALIAS (default matej) and KEY_PASS for it

set -e

HERE="$(cd "$(dirname "$0")" && pwd)"
MAIN="$HERE/app/src/main"
OUT="$HERE/build/apk"
APK="$HERE/705-control.apk"
RES_JAR="${RES_JAR:-$ANDROID_JAR}"
KEY_ALIAS="${KEY_ALIAS:-matej}"

[ -f "$ANDROID_JAR" ] || { echo "android.jar not found: $ANDROID_JAR" >&2; exit 1; }
[ -f "$KEYSTORE" ] || { echo "keystore not found: $KEYSTORE" >&2; exit 1; }
[ -n "$KEY_PASS" ] || { echo "set KEY_PASS to the keystore password" >&2; exit 1; }

# Package, version and SDK levels live in app/build.gradle.kts
gradle_value() {
    sed -n "s/^ *$1 = \"\{0,1\}\([^\"]*\)\"\{0,1\}$/\1/p" "$HERE/app/build.gradle.kts" | head -1
}
PACKAGE=$(gradle_value applicationId)
VERSION_CODE=$(gradle_value versionCode)
VERSION_NAME=$(gradle_value versionName)
MIN_SDK=$(gradle_value minSdk)
TARGET_SDK=$(gradle_value targetSdk)

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "== manifest ($PACKAGE $VERSION_NAME)"
sed -e "s|<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">|<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$PACKAGE\" android:versionCode=\"$VERSION_CODE\" android:versionName=\"$VERSION_NAME\">\n    <uses-sdk android:minSdkVersion=\"$MIN_SDK\" android:targetSdkVersion=\"$TARGET_SDK\" />|" \
    "$MAIN/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"

echo "== resources"
aapt package -f -m \
    -M "$OUT/AndroidManifest.xml" \
    -S "$MAIN/res" \
    -I "$RES_JAR" \
    -J "$OUT/gen" \
    -F "$OUT/unsigned.apk"

echo "== java"
find "$MAIN/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options \
    -bootclasspath "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

echo "== dex"
if command -v d8 > /dev/null; then
    d8 --min-api "$MIN_SDK" --lib "$ANDROID_JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
else
    dalvik-exchange --dex --min-sdk-version=26 --output="$OUT/dex/classes.dex" "$OUT/classes"
fi
(cd "$OUT/dex" && aapt add "$OUT/unsigned.apk" classes.dex > /dev/null)

echo "== sign"
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" --ks-pass "pass:$KEY_PASS" --out "$APK" "$OUT/aligned.apk"
apksigner verify "$APK"
rm -f "$APK.idsig"

echo
echo "Built $APK ($(du -h "$APK" | cut -f1))"
