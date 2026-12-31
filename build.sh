#!/bin/sh
# Usage: KEYSTORE=release.jks KEYPASS=... ./build.sh
# Needs: JDK 17+, node, zip, aapt2, dalvik-exchange, apksigner,
# Android platform 23 android.jar, and bundletool (BUNDLETOOL=path/to/jar).
set -e
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
npm install
mkdir -p assets/cc assets/wasi
cp node_modules/@yowasp/clang/gen/* assets/cc/
cp node_modules/@bjorn3/browser_wasi_shim/dist/*.js assets/wasi/
node tools/make-pch.mjs
rm -rf build && mkdir -p build/obj build/module/manifest build/module/dex
javac -nowarn --release 8 -cp "$JAR" -d build/obj src/Main.java
dalvik-exchange --dex --output=build/module/dex/classes.dex build/obj
aapt2 compile --dir res -o build/res.zip
aapt2 link --proto-format -o build/proto.apk -I "$JAR" --manifest AndroidManifest.xml -A assets build/res.zip
(cd build/module && unzip -q ../proto.apk && mv AndroidManifest.xml manifest/ && zip -qr ../base.zip .)
java -jar "$BUNDLETOOL" build-bundle --modules=build/base.zip --output=build/cIDE.aab
jarsigner -keystore "$KEYSTORE" -storepass "$KEYPASS" build/cIDE.aab cide
java -jar "$BUNDLETOOL" build-apks --bundle=build/cIDE.aab --output=build/cIDE.apks --mode=universal \
  --aapt2="$(command -v aapt2)" --ks="$KEYSTORE" --ks-pass=pass:"$KEYPASS" --ks-key-alias=cide --key-pass=pass:"$KEYPASS"
unzip -p build/cIDE.apks universal.apk > build/cIDE.apk
