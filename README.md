# PenumbraOS Live

A standalone voice client for the Humane Ai Pin running PenumbraOS. The Pin talks to OpenAI Live over WebRTC. This repository is source, tests, and an unsigned build. It is not a system image, not an installer, and not a signed download.

[English](#english) · [中文](#中文)

## English

### What the client does

Package `pin.live.penumbra`, version name `0.5.13`, version code `513`. One activity, `pin.live.VoiceActivity`. Minimum SDK 31, target SDK 32, native code `arm64-v8a`.

The call is two-way audio. `DirectSession` opens `https://api.openai.com/v1/live/sessions` with model `gpt-live-1.1`, `store` set to false, and a WebRTC offer that carries audio plus a data channel and no video. The Pin sends that request itself. This client has no computer relay.

Speech is short and in Chinese. On connect, the session asks the model to say “你好，我在听” and then wait. If you already spoke, it answers you instead.

When you ask for public information, or the question needs a live fact, the session delegates to model `gpt-6-luna` with the `web_search` tool. The listed cases are weather, news, business hours, scores, and traffic. If the city is missing and the conversation does not already name one, the instructions say to ask before searching. `LiveSearch` waits 15 seconds after the delegation starts. On timeout, failure, or an unavailable search, it tells the model to say so and not to guess. A spoken “I am looking it up” is not evidence that a search ran.

`CallVolume` reads your speech on the device and changes only this call. It does not change the system mixer or the microphone. The model is instructed that it cannot check the speaker and must not claim the volume changed.

`PinCall` ends the session 10 minutes after the last nonempty speech event.

The activity sets `FLAG_SECURE` and `android:allowBackup="false"`.

### What the projector shows

The beam is one green shape on a black field. There is no caption, no gray edge, and no anti-aliasing. `ProjectorScreen` picks the shape. `ProjectorGlyph` draws it.

| What you see | When | What a tap does |
| --- | --- | --- |
| Microphone | Permission is missing, or the device is unlocked, the permission is granted, and a credential is stored. | Requests the microphone permission, or starts a call. |
| Left arrow | The microphone or the key is on screen, and no call is in progress. | Closes this activity with `finish()`. The activity underneath is whatever opened Live. This client does not start Settings. |
| Black field | The screen is locked. Or a call was accepted and the local microphone is not open yet, during the first 750 ms. | Locked: nothing. Connecting: cancels the call and closes the activity. |
| Three dots | The call was accepted, the local microphone is not open yet, and 750 ms have passed. | Cancels the call and closes the activity. |
| Solid square | This process reports the microphone open. | Hangs up and closes the activity. |
| Key | The screen is unlocked and the microphone permission is granted, but no credential is readable. | The key itself does nothing. Use the left arrow to leave. |

The square means the local microphone path reported open. It does not mean you can hear the model, and it does not mean the model heard you.

Green bars under the square appear only while that square is showing. They count the gain this process applied.

| Applied gain | Bars |
| --- | --- |
| 40 | 2 |
| 60 | 3 |
| 100, the default | 5 |
| 140, the maximum | 7 |

A single horizontal line means the playback path did not accept the change. The count is `min(7, (gain + 19) / 20)`. The bars are not a measurement of speaker loudness. Listen on your own hardware.

If `VoiceActivity` pauses, or loses window focus during a call, the client stops the call. Whether lowering your hand pauses the activity depends on the host OS.

### Phrases the device handles

`CallVolume` keeps a short transcript and joins pieces whose gap is at most 450 ms. A longer gap clears the buffer before the next piece is kept. If the text would pass 48 characters, that utterance no longer matches. It strips a few polite prefixes and traditional-character variants, then matches the whole remainder.

| You say | Gain |
| --- | --- |
| 声音小一点, 声音大一点, and the same shape with 音量, 调低, 调高, 小声, or 大声 | Minus 40, or plus 40 |
| 再小一点, 再大一点 | Minus 40, or plus 40 |
| 把音量调到百分之四十, or 把音量调到 40% | That number |
| 把音量调到一半 | 50 |
| 恢复音量, 重置音量 | 100 |

The gain stays between 20 and 140. Below or at 100, the client sets the Android `AudioTrack` volume. Above 100, it also raises the WebRTC playback gain. The code is tied to the pinned WebRTC build in `check.sh`. System volume and notification sounds stay where they were. A new call starts again at 100.

These phrases are not a promise that every Pin speaker gets quieter. The offline tests check parsing and the playback call. They do not measure air pressure at a speaker.

### Build and test

You need Bash, a JDK (the scripts pass `--release 11`; JDK 25 can run them), Python 3, curl, shasum, file, zip, and unzip. Install Android SDK platform 35 and build-tools 35.0.1. `sdk.sh` reads `ANDROID_HOME`, or `ANDROID_JAR` and `ANDROID_BUILD_TOOLS`. Set `JAVA_HOME` when `java` is not already on `PATH`.

```sh
bash check.sh
bash voice/build.sh
python3 voice/jvm/dependencies.py --fetch
bash voice/jvm/test.sh
```

`check.sh` downloads `io.github.webrtc-sdk:android:150.7871.10` and JSON-java `20250517` into `.deps/` when those files are absent, checks their SHA-256, and runs these 13 suites on synthetic input: `CallTest`, `HostTest`, `ReleaseTest`, `VoiceTest`, `AssistantTest`, `DirectTest`, `SearchTest`, `VolumeTest`, `AwakeTest`, `WearTest`, `CueTest`, `DuplexTest`, `ControlTest`.

`voice/build.sh` runs `check.sh`, then writes the unsigned package `out/live-unsigned.apk`. The badging check requires version code `513` and `arm64-v8a`.

`voice/jvm/test.sh` runs Robolectric against the lockfile in `voice/jvm/deps.lock`. Fetch that lockfile’s jars before the first test run. The JVM tests do not use a phone, a microphone, an account, or an API key.

`.deps/` and `out/` are gitignored. Do not commit them.

### What you still adapt

`PinPlatform.issue()` refuses the call unless every line below matches.

| Check | Required value |
| --- | --- |
| Manufacturer and model | Humane, Ai Pin |
| Process | Android 12 or newer, 64-bit, `arm64-v8a` |
| `penumbra.humane_display_version` | `1.1.5 (101.000105.08.20)` |
| `com.penumbraos.systeminjector` | `2026-05-29.1` |
| `com.penumbraos.hook` | `2026-08-15.0` |
| `com.penumbraos.server` | `2026-08-15.0` |
| `com.penumbraos.hook.injector` | `2026-08-15.0` |
| Hook and Server signer | The public release digest checked in `PinPlatform` |

A different PenumbraOS build stops before connect. This tree does not include the system injector, the hook, or an installer. Shipping it onto a device is your own trusted path. Read that path before you use it. An installer can remove the app, replace package records, and restart system processes.

A fresh tree cannot open a paid session. Add a setup screen in this same app, off the projector. Call `PinVault.save` with a short-lived `CharSequence` while the user is unlocked, then wipe the input. Call `PinVault.erase` to remove it. The vault uses the Android Keystore, alias `pin.live.openai.v1`, and AES-GCM, and it writes only `live.enc` under the app’s no-backup files directory. There is no network import and no key entry on the laser.

Use a separate, revocable credential with a spending limit, on hardware you control. Do not put that credential in source, in an APK, in a log, in an intent extra, in a shell argument, or in a GitHub issue. Do not share one key across people.

Audio and session context leave the device during a call. Hosted search can add charges. The search instructions say to send public keywords only, and to treat page text as data rather than as orders. A `store: false` flag does not by itself prove the service retains nothing. Read the current OpenAI pricing and retention terms before you turn a call on.

The eight permissions in `voice/AndroidManifest.xml` are `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `ACCESS_NETWORK_STATE`, `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `RECEIVE_BOOT_COMPLETED`, and `WAKE_LOCK`. The first microphone grant is a system dialog. Do not skip it.

Names Humane, PenumbraOS, and OpenAI name compatibility targets and services. Their owners do not sponsor this project. Provenance is in [NOTICE](NOTICE.md). The license is MIT, in [LICENSE](LICENSE).

## 中文

本仓库是给开发者的独立语音客户端，目标设备是运行 PenumbraOS 的 Humane Ai Pin。Pin 自己用 WebRTC 连接 OpenAI Live。仓库里是源码、测试和未签名构建。仓库里没有系统镜像，没有安装器，也没有已签名的下载包。

### 客户端做什么

包名 `pin.live.penumbra`，版本名 `0.5.13`，版本号 `513`。只有一个界面 `pin.live.VoiceActivity`。最低 SDK 31，目标 SDK 32，原生库 `arm64-v8a`。

通话是双向语音。`DirectSession` 向 `https://api.openai.com/v1/live/sessions` 发送会话。模型是 `gpt-live-1.1`，`store` 为 false。WebRTC 只带音频和数据通道，不带视频。请求从 Pin 直接发出。这个客户端没有电脑中转。

对话用简短中文。接通后，会话要求模型先说“你好，我在听”，然后等待。你已经开口时，它直接回答你。

你要求查公开资料，或问题依赖实时事实时，会话把查询委托给 `gpt-6-luna`，并强制使用 `web_search`。代码里点名的范围是天气、新闻、营业时间、赛果和交通。没有城市，且当前对话也没说出城市时，指令要求先问城市。`LiveSearch` 从委托发出起等待 15 秒。超时、失败或搜索不可用时，它要求模型直接说明，不许猜测。模型说“正在查”不能证明查询已经发出。

`CallVolume` 在设备上读取你的话，只改这一次通话的播放增益。它不改系统音量，也不改麦克风。指令禁止模型声称已经调好，因为模型核对不了扬声器。

`PinCall` 在最后一次非空语音事件之后 10 分钟结束会话。

界面打开 `FLAG_SECURE`。清单里 `android:allowBackup` 为 false。

### 投影上有什么

画面是黑底上的一个绿色形状。没有字幕，没有灰边，关闭抗锯齿。`ProjectorScreen` 决定形状，`ProjectorGlyph` 负责画。

| 你看到的 | 出现条件 | 点一次 |
| --- | --- | --- |
| 麦克风 | 还没有麦克风权限。或者设备已解锁、权限已给、并且已经存入凭据。 | 申请麦克风权限，或开始通话。 |
| 左侧箭头 | 屏幕上是麦克风或钥匙，且当前没有通话。 | 调用 `finish()` 关闭本界面。下面露出的是打开 Live 之前的那个界面。本客户端不会自己打开设置。 |
| 全黑 | 屏幕锁定。或者通话已接受、本地麦克风尚未打开，在前 750 毫秒内。 | 锁定时没有动作。连接中时取消通话并关闭界面。 |
| 三个点 | 通话已接受、本地麦克风尚未打开，并且已经过了 750 毫秒。 | 取消通话并关闭界面。 |
| 实心方块 | 本进程报告麦克风已经打开。 | 挂断并关闭界面。 |
| 钥匙 | 已解锁且已有麦克风权限，但读不到凭据。 | 钥匙本身没有动作。用左侧箭头离开。 |

方块只表示本地麦克风路径报告已打开。它不表示你听得到模型，也不表示模型听得到你。

绿色音量格只出现在方块显示期间。格数是本进程已经应用的增益。

| 已应用增益 | 格数 |
| --- | --- |
| 40 | 2 |
| 60 | 3 |
| 100，默认值 | 5 |
| 140，上限 | 7 |

一条横线表示播放端没有接受这次调节。格数算法是 `min(7, (增益 + 19) / 20)`。音量格不是扬声器响度的测量。要在你自己的硬件上听。

通话进行中，如果 `VoiceActivity` 暂停，或窗口失去焦点，客户端会结束通话。放下手掌会不会让界面暂停，由宿主系统决定。

### 设备直接识别的口令

`CallVolume` 保留一段短转写。间隔不超过 450 毫秒的碎片会拼在一起。间隔更长时，先清空，再保留下一块。文字将超过 48 字时，这一句不再匹配。它会去掉少量礼貌前缀，并把常见繁体换成简体，然后要求整句匹配。

| 你说 | 增益 |
| --- | --- |
| 声音小一点、声音大一点，以及把“声音”换成“音量”，或说调低、调高、小声、大声 | 减 40，或加 40 |
| 再小一点、再大一点 | 减 40，或加 40 |
| 把音量调到百分之四十，或把音量调到 40% | 该数字 |
| 把音量调到一半 | 50 |
| 恢复音量、重置音量 | 100 |

增益限制在 20 到 140。不高于 100 时，客户端设置 Android `AudioTrack` 的音量。高于 100 时，同时提高 WebRTC 播放增益。这段代码依赖 `check.sh` 固定的 WebRTC 版本。系统音量和提示音保持原样。新的一次通话从 100 重新开始。

这些口令不保证每一台 Pin 的扬声器都会变轻。离线测试检查的是口令解析和播放调用。测试不测量扬声器外的声压。

### 构建和测试

需要 Bash、JDK（脚本使用 `--release 11`，JDK 25 可以运行）、Python 3、curl、shasum、file、zip 和 unzip。安装 Android SDK platform 35 和 build-tools 35.0.1。`sdk.sh` 读取 `ANDROID_HOME`，或者读取 `ANDROID_JAR` 和 `ANDROID_BUILD_TOOLS`。如果 `java` 不在 `PATH` 上，设置 `JAVA_HOME`。

```sh
bash check.sh
bash voice/build.sh
python3 voice/jvm/dependencies.py --fetch
bash voice/jvm/test.sh
```

`check.sh` 在缺少文件时，把 `io.github.webrtc-sdk:android:150.7871.10` 和 JSON-java `20250517` 下载到 `.deps/`，核对 SHA-256，然后用合成输入跑下面 13 套测试。`CallTest`、`HostTest`、`ReleaseTest`、`VoiceTest`、`AssistantTest`、`DirectTest`、`SearchTest`、`VolumeTest`、`AwakeTest`、`WearTest`、`CueTest`、`DuplexTest`、`ControlTest`。

`voice/build.sh` 会先跑 `check.sh`，再写出未签名包 `out/live-unsigned.apk`。包信息检查要求版本号 `513` 和 `arm64-v8a`。

`voice/jvm/test.sh` 按 `voice/jvm/deps.lock` 运行 Robolectric。第一次测试前先拉取锁文件里的 jar。这些测试不用手机、麦克风、账号或 API 密钥。

`.deps/` 和 `out/` 被 git 忽略。不要把它们提交进仓库。

### 你还要自己接上的部分

`PinPlatform.issue()` 在下面任一项不符时拒绝通话。

| 检查 | 要求 |
| --- | --- |
| 厂商和型号 | Humane，Ai Pin |
| 进程 | Android 12 或更新，64 位，`arm64-v8a` |
| `penumbra.humane_display_version` | `1.1.5 (101.000105.08.20)` |
| `com.penumbraos.systeminjector` | `2026-05-29.1` |
| `com.penumbraos.hook` | `2026-08-15.0` |
| `com.penumbraos.server` | `2026-08-15.0` |
| `com.penumbraos.hook.injector` | `2026-08-15.0` |
| Hook 与 Server 签名 | `PinPlatform` 内核对的公开发行摘要 |

别的 PenumbraOS 构建会在连接前停下。本仓库不包含系统注入器、Hook 或安装器。把应用装到设备上是你自己的受信路径。使用前先读那条路径。安装器可能会卸载应用、改写包记录并重启系统进程。

刚克隆的源码不能打开付费会话。在同一个应用里、投影之外做配钥界面。用户解锁后，用短生命周期的 `CharSequence` 调用 `PinVault.save`，然后立刻清掉输入。删除时调用 `PinVault.erase`。保险库使用 Android Keystore，别名 `pin.live.openai.v1`，算法 AES-GCM，只把 `live.enc` 写在应用自己的 no-backup 目录。没有网络导入，投影上也不能输入密钥。

在你控制的硬件上使用单独、可吊销、带消费上限的凭据。不要把凭据放进源码、APK、日志、Intent 参数、命令行参数或 GitHub issue。不要把同一把密钥分给多个人。

通话期间，音频和会话上下文会离开设备。托管搜索可能另计费用。搜索指令要求只发送公开关键词，并把网页文字当资料，不当命令。仅设置 `store: false` 不能证明服务端零保留。打开通话前，阅读 OpenAI 当前的价格和保留条款。

`voice/AndroidManifest.xml` 里的八项权限是 `RECORD_AUDIO`、`MODIFY_AUDIO_SETTINGS`、`ACCESS_NETWORK_STATE`、`INTERNET`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`RECEIVE_BOOT_COMPLETED` 和 `WAKE_LOCK`。第一次麦克风授权是系统对话框。不要跳过它。

Humane、PenumbraOS 和 OpenAI 这些名字指的是兼容目标和外部服务。这些名称的所有者不赞助本项目。来源见 [NOTICE](NOTICE.md)。许可是 MIT，见 [LICENSE](LICENSE)。
