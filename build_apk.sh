#!/usr/bin/env bash
set -euo pipefail

PROJ="/home/antigravity/pengz-android"
BUILD="$PROJ/build_out"
SDK="/opt/android-sdk"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
OUT_APK="/home/antigravity/DigimonPendulumColor_Godzilla_Watch_S25U.apk"

rm -rf "$BUILD"
mkdir -p "$BUILD/compiled_res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$BUILD/apk_stage"

echo "[1/6] Compiling Android resources with aapt2..."
"$BT/aapt2" compile --dir "$PROJ/app/src/main/res" -o "$BUILD/compiled_res/res.zip"

echo "[2/6] Linking resources, manifest, and assets (storing .wav uncompressed for SoundPool.load)..."
"$BT/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$PROJ/app/src/main/AndroidManifest.xml" \
  -A "$PROJ/app/src/main/assets" \
  -0 wav \
  -0 png \
  --java "$BUILD/gen" \
  -o "$BUILD/unaligned.apk" \
  "$BUILD/compiled_res/res.zip"

echo "[3/6] Compiling Java sources with JDK 21 (--release 11)..."
find "$PROJ/app/src/main/java" "$BUILD/gen" -name "*.java" > "$BUILD/sources.txt"
javac --release 11 -encoding UTF-8 -cp "$PLATFORM" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "[4/6] Converting bytecode to DEX with d8..."
find "$BUILD/classes" -name "*.class" > "$BUILD/classes.txt"
"$BT/d8" --min-api 26 --lib "$PLATFORM" --output "$BUILD/dex" @"$BUILD/classes.txt"

echo "[5/6] Packaging classes.dex & 4-byte aligning with zipalign..."
cp "$BUILD/unaligned.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex" && zip -q -u "$BUILD/unsigned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "[6/6] Signing APK (v1 + v2 + v3 schemes for Android 15/16 & Wear OS 5+)..."
KEYSTORE="$PROJ/pengz_release.jks"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair \
    -keystore "$KEYSTORE" \
    -storepass pengzgodzilla \
    -keypass pengzgodzilla \
    -alias pengz \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=PendulumGodzilla, OU=VPet, O=BandaiFan, L=HK, S=HK, C=HK"
fi

"$BT/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:pengzgodzilla \
  --key-pass pass:pengzgodzilla \
  --ks-key-alias pengz \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$BUILD/aligned.apk"

cp "$OUT_APK" "$PROJ/DigimonPendulumColor_Godzilla_Watch_S25U.apk"
echo "SUCCESS! Built and signed: $OUT_APK ($(du -h "$OUT_APK" | cut -f1))"
