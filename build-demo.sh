#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT to the SDK directory}"
sdk="$ANDROID_SDK_ROOT"
bt="$sdk/build-tools/${BUILD_TOOLS_VERSION:-35.0.1}"
jar="$sdk/platforms/android-35/android.jar"
java_bin=${JAVA_HOME:+$JAVA_HOME/bin/}
out="$PWD/build/manual"
preview_manifest=()
if [[ ${STAGE_PREVIEW:-0} == 1 ]]; then
  preview_manifest=(--rename-manifest-package com.todo.pocket.stagepreview)
fi
mkdir -p "$out"
rm -rf "$out/gen" "$out/classes" "$out/dex"
mkdir -p "$out"/{gen,classes,dex}
"$bt/aapt2" compile --dir app/src/main/res -o "$out/res.zip"
python3 tools/export-app-theme.py "$out/app-theme-res"
"$bt/aapt2" compile --dir "$out/app-theme-res" -o "$out/app-theme.zip"
"$bt/aapt2" link -I "$jar" --manifest app/src/main/AndroidManifest.xml \
  "${preview_manifest[@]}" --java "$out/gen" --min-sdk-version 24 --target-sdk-version 34 \
  --version-code 3 --version-name 0.3-stage-preview -A app/src/main/assets -o "$out/resources.apk" "$out/res.zip" "$out/app-theme.zip"
mapfile -t files < <(find app/src/main/java "$out/gen" -name '*.java' | sort)
"${java_bin}javac" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar:$bt/core-lambda-stubs.jar" -d "$out/classes" "${files[@]}"
(cd "$out/classes" && "${java_bin}jar" cf "$out/classes.jar" .)
JAVA_HOME="${JAVA_HOME:-}" "$bt/d8" --lib "$jar" --min-api 24 --output "$out/dex" "$out/classes.jar"
cp "$out/resources.apk" "$out/unsigned.apk"
(cd "$out/dex" && zip -q -0 "$out/unsigned.apk" classes.dex)
"$bt/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
key="${DEBUG_KEYSTORE:-$out/debug.keystore}"
if [[ ! -f "$key" ]]; then
  "${java_bin}keytool" -genkeypair -keystore "$key" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Android Debug"
fi
JAVA_HOME="${JAVA_HOME:-}" "$bt/apksigner" sign --ks "$key" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --out "$out/Todo-Android-Stages.apk" "$out/aligned.apk"
JAVA_HOME="${JAVA_HOME:-}" "$bt/apksigner" verify --min-sdk-version 24 --verbose "$out/Todo-Android-Stages.apk"
