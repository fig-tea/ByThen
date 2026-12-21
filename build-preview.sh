#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${BUILD_TOOLS:?}"
: "${ANDROID_JAR:?}"
: "${ECJ_JAR:?}"
out="${PREVIEW_OUTPUT_DIR:-$PWD/build/preview}"
mkdir -p "$out"/{gen,classes,dex}
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o "$out/res.zip"
python3 tools/export-app-theme.py "$out/app-theme-res"
"$BUILD_TOOLS/aapt2" compile --dir "$out/app-theme-res" -o "$out/app-theme.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest app/src/main/AndroidManifest.xml \
  --rename-manifest-package com.todo.pocket.interactionpreview --java "$out/gen" --min-sdk-version 24 --target-sdk-version 34 \
  --version-code 19 --version-name 0.4.15 -A app/src/main/assets -o "$out/resources.apk" "$out/res.zip" "$out/app-theme.zip"
mapfile -t files < <(find app/src/main/java "$out/gen" -name '*.java' | sort)
java -jar "$ECJ_JAR" -encoding UTF-8 -source 1.8 -target 1.8 -proc:none \
  -bootclasspath "$ANDROID_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" -d "$out/classes" "${files[@]}"
(cd "$out/classes" && zip -q -r "$out/classes.jar" .)
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --min-api 24 --output "$out/dex" "$out/classes.jar"
cp "$out/resources.apk" "$out/unsigned.apk"
(cd "$out/dex" && zip -q -0 "$out/unsigned.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
key="${PREVIEW_KEYSTORE:-$out/preview-signing.p12}"
if [[ ! -f "$key" ]]; then
  keytool -genkeypair -keystore "$key" -storepass android -keypass android \
    -alias todopreview -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Todo Interaction Preview"
fi
"$BUILD_TOOLS/apksigner" sign --ks "$key" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias todopreview --out "$out/ByThen-0.4.15.apk" "$out/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --min-sdk-version 24 --verbose "$out/ByThen-0.4.15.apk"
