#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
source ./sdk.sh
mkdir -p out .deps
if [[ ! -f .deps/rtc.aar ]]; then
  curl -fsSL https://repo.maven.apache.org/maven2/io/github/webrtc-sdk/android/150.7871.10/android-150.7871.10.aar -o .deps/rtc.aar
fi
echo 'a7fce0bd117e52e7dcf5f89a8a706ff4b7c03fb54f496fb404a03f87b215e343  .deps/rtc.aar' | shasum -a 256 -c -
work=$(mktemp -d out/build.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
aapt2 link -I "$sdk" --manifest AndroidManifest.xml --target-sdk-version 32 -o "$work/manifest.zip"
aapt2 dump xmltree "$work/manifest.zip" --file AndroidManifest.xml > "$work/xml"
for pkg in com.penumbraos.hook com.penumbraos.server com.penumbraos.hook.injector; do
  grep -Fq "\"$pkg\"" "$work/xml"
done
unzip -oq .deps/rtc.aar classes.jar 'jni/arm64-v8a/*' -d "$work"
mkdir "$work/classes" "$work/tests"
javac --release 11 -cp "$sdk:$work/classes.jar" -d "$work/classes" src/pin/live/*.java
if [[ ! -f .deps/json-test.jar ]]; then
  curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20250517/json-20250517.jar -o .deps/json-test.jar
fi
echo '3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796  .deps/json-test.jar' | shasum -a 256 -c -
javac --release 11 -cp "$work/classes:.deps/json-test.jar" -d "$work/tests" tests/*.java
for suite in CallTest HostTest ReleaseTest VoiceTest AssistantTest DirectTest SearchTest VolumeTest AwakeTest WearTest CueTest DuplexTest ControlTest; do
  java -ea -cp "$work/classes:$work/tests:.deps/json-test.jar" pin.live.$suite
done
jar --create --date=2025-01-01T00:00:00Z --file "$work/aipin-live-controller.jar" -C "$work/classes" .
mkdir "$work/lib"
cp AndroidManifest.xml "$work/lib/"
cp consumer-rules.pro "$work/lib/proguard.txt"
cp "$work/aipin-live-controller.jar" "$work/lib/classes.jar"
jar --create --no-manifest --date=2025-01-01T00:00:00Z --file "$work/aipin-live-controller.aar" -C "$work/lib" .
unzip -p "$work/aipin-live-controller.aar" classes.jar | cmp - "$work/aipin-live-controller.jar"
d8 --min-api 31 --lib "$sdk" --output "$work" "$work/aipin-live-controller.jar" "$work/classes.jar"
dexdump "$work/classes.dex" | grep 'Class descriptor' > "$work/descriptors"
for cls in pin/live/Penumbra815 pin/live/Release815 pin/live/NativeLive pin/live/DeviceHost pin/live/PinVault pin/live/DirectSession pin/live/CallAwake pin/live/PinCall pin/live/ControlGate org/webrtc/PeerConnection; do
  grep -F "'L$cls;'" "$work/descriptors"
done
file "$work/jni/arm64-v8a/libjingle_peerconnection_so.so" | grep 'ARM aarch64'
cp "$work"/{aipin-live-controller.aar,aipin-live-controller.jar,classes.dex} out/
cp "$work"/jni/arm64-v8a/*.so out/
shasum -a 256 out/{aipin-live-controller.aar,aipin-live-controller.jar,classes.dex,libjingle_peerconnection_so.so}
