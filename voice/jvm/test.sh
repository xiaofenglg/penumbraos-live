#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
source ./sdk.sh
deps=$PWD/.deps/jvm-tests
apk=$PWD/out/live-unsigned.apk
test -r "$apk"
python3 voice/jvm/dependencies.py
echo "a7fce0bd117e52e7dcf5f89a8a706ff4b7c03fb54f496fb404a03f87b215e343  .deps/rtc.aar" | shasum -a 256 -c -
work=$(mktemp -d "$PWD/out/android-test.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/classes/com/android/tools" "$work/home" "$work/tmp"
unzip -op .deps/rtc.aar classes.jar > "$work/rtc.jar"
cp="$work/classes:$work/rtc.jar:$sdk:$deps/jars/*"
javac --release 11 -cp "$cp" -d "$work/classes" src/pin/live/*.java voice/*.java voice/jvm/*Test.java
printf 'android_merged_manifest=%s\nandroid_resource_apk=%s\nandroid_custom_package=pin.live.penumbra\n' "$PWD/voice/AndroidManifest.xml" "$apk" > "$work/classes/com/android/tools/test_config.properties"
java --enable-native-access=ALL-UNNAMED -ea -Duser.home="$work/home" -Djava.io.tmpdir="$work/tmp" \
    -Drobolectric.offline=true -Drobolectric.dependency.dir="$deps" \
    -cp "$cp" org.junit.runner.JUnitCore pin.live.AndroidFlowTest pin.live.ServiceFlowTest pin.live.GestureFlowTest pin.live.CallAudioTest
