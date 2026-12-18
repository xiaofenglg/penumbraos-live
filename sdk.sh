# Use the Android SDK layout, or explicit paths for standalone build tools.
sdk="${ANDROID_JAR:-${ANDROID_HOME:-}/platforms/android-35/android.jar}"
tools="${ANDROID_BUILD_TOOLS:-${ANDROID_HOME:-}/build-tools/35.0.1}"
if [[ ! -s "$sdk" || ! -x "$tools/aapt2" ]]; then
  echo "Set ANDROID_HOME with platform 35 and build-tools 35.0.1, or set ANDROID_JAR and ANDROID_BUILD_TOOLS." >&2
  exit 1
fi
export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}$tools:$PATH"
