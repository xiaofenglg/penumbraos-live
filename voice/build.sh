#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
source ./sdk.sh
bash check.sh
umask 077
work=$(mktemp -d "$PWD/out/package.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/lib/arm64-v8a" "$work/app"
unzip -oq .deps/rtc.aar classes.jar -d "$work"
javac --release 11 -cp "$sdk:out/aipin-live-controller.jar:$work/classes.jar" -d "$work/app" voice/*.java
jar cf "$work/app.jar" -C "$work/app" .
d8 --min-api 31 --lib "$sdk" --output "$work" "$work/app.jar" out/aipin-live-controller.jar "$work/classes.jar"
cp out/libjingle_peerconnection_so.so "$work/lib/arm64-v8a/"
aapt2 compile --dir voice/res -o "$work/res.zip"
aapt2 link -I "$sdk" "$work/res.zip" --manifest voice/AndroidManifest.xml -o "$work/base.apk"
(cd "$work" && zip -q base.apk classes.dex lib/arm64-v8a/*.so)
zipalign -P 16 4 "$work/base.apk" "$work/aligned.apk"
zipalign -c -P 16 4 "$work/aligned.apk"
aapt2 dump badging "$work/aligned.apk" > "$work/badging"
grep -F "package: name='pin.live.penumbra' versionCode='513'" "$work/badging"
grep -F "native-code: 'arm64-v8a'" "$work/badging"
cp "$work/aligned.apk" out/live-unsigned.apk
shasum -a 256 out/live-unsigned.apk
