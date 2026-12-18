# PenumbraOS Live

A standalone Android voice client for developers working with the Humane Ai Pin and PenumbraOS. It uses WebRTC for two-way audio. The Pin connects directly to the service over the internet. The conversation prompts and voice commands are in Chinese.

**Source preview.** This repository builds an unsigned ARM64 app and runs offline tests. A trusted, in-app credential setup flow is required for real calls. The repository includes no credentials, system modifications, installer or signed downloads. This is an independent community project.

## Controls

| Projector | Action |
| --- | --- |
| Microphone | Select to request microphone permission or start a call when ready. |
| Left arrow | Close the idle screen and return to the previous Android activity. |
| Three dots | Connecting. Select to cancel and close. |
| Solid square | Local audio has started. Select to hang up and close. |
| Key | The app cannot use a saved credential. No call starts. |

The square does not prove that the remote voice is audible. Hiding the projector can leave a call running. The session times out after ten minutes without nonempty input or output speech transcripts. Use the square or Android Back to end it explicitly. This app does not install a device-wide shortcut or replace the default assistant automatically.

For an experimental volume change, try “把音量调到百分之四十” and then “恢复音量”. The bars show the requested gain accepted by the app, not measured loudness. A horizontal line indicates a failed adjustment. The code depends on the pinned WebRTC implementation. Verify audible changes on your own device. System volume is unaffected.

## Build and test

Use Bash, a recent JDK (tested with JDK 25), Python 3, curl, shasum, file, zip and unzip. Install Android SDK platform 35 and build-tools 35.0.1. Set ANDROID_HOME to the SDK root, or supply ANDROID_JAR and ANDROID_BUILD_TOOLS separately. Set JAVA_HOME if needed.

```sh
bash voice/build.sh
python3 voice/jvm/dependencies.py --fetch
bash voice/jvm/test.sh
```

The first command checks WebRTC and JSON dependency hashes, runs the core tests, then creates `out/live-unsigned.apk`. The second fetches the JVM test dependencies in [deps.lock](voice/jvm/deps.lock). The last command runs Robolectric with offline resolution. These tests use synthetic inputs and mock service boundaries. No phone, microphone, account or API key is required. Hardware navigation, acoustic echo cancellation, actual loudness, service entitlement and live network behavior require separate validation.

## Integration boundaries

- [PinPlatform](voice/PinPlatform.java) and [Release815](src/pin/live/Release815.java) check the hardware, component versions and public release signer. The source targets the upstream August 2026 component set with ARCOS 1.1.5. Review the exact checks before porting. Builds with an unrecognized configuration stop before connecting.
- The public app expects private storage under its own Android app identity. Integrate a trusted, local setup surface in the same app, separate from the projector. Call [PinVault.save](src/pin/live/PinVault.java) with a short-lived, mutable CharSequence while unlocked and wipe the input immediately. Call PinVault.erase to remove it. The vault uses Android Keystore and AES-GCM. The source has no network key import, key entry on the projector or shared-storage fallback. A fresh build without that integration cannot start a paid session.
- Keep API credentials out of source, APKs, logs, screenshots, intent extras, shell arguments and issue reports. Use a separate, revocable project credential with usage limits on personally controlled hardware. Do not distribute a common API key. Do not use this client on a shared or untrusted system identity.
- [DirectSession](src/pin/live/DirectSession.java) configures OpenAI Live and hosted search. Audio and session context leave the device during a call. Search can process conversation context and incur additional costs. Prompts request minimum disclosure but cannot enforce redaction. Avoid sensitive information. A store flag does not guarantee zero retention. Check service access and pricing before use.
- [NativeLive](src/pin/live/NativeLive.java) manages media and events. [PinCall](src/pin/live/PinCall.java) enforces connection and idle deadlines. [WearCall](voice/WearCall.java) checks the foreground notification, permission and startup cue. Verify that recording indicators and a working stop action are available before any live test.

## 中文使用说明

本仓库面向开发者。先完成应用内的安全配钥，再进行真机测试。默认不启用通话。选麦克风开始，点方块挂断并退出，点左箭头关闭待机页。返回位置由系统决定。收起手掌不会自动挂断。连续十分钟没有有效对话将结束会话。联网搜索会使用会话上下文并产生额外费用。请勿把密钥或设备日志上传到 GitHub。

See [NOTICE](NOTICE.md) for provenance and [LICENSE](LICENSE) for the MIT license.
