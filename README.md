# PenumbraOS Live

Humane Ai Pin 上的独立实时语音。Pin 自己连上 OpenAI，可以对话，可以查公开资料，也可以用嘴改这一次通话的音量。

本仓库发布源码、测试和未签名构建。没有系统镜像，没有安装器，没有密钥。

[中文](#中文) · [English](#english)

## 中文

### 这是什么

PenumbraOS Live 是一个 Android 应用。包名是 `pin.live.penumbra`，版本 0.5.13，版本号 513。它跑在 Humane Ai Pin 上，用 WebRTC 和 OpenAI Live 做双向语音。通话不经过电脑。

投影是黑底上的一个绿色形状。没有字幕，没有设置面板，没有灰色装饰，也不做抗锯齿。

模型是 `gpt-live-1.1`。会话里 `store` 设为 false。这只是请求参数，不能单独证明服务端零保留。打开真机通话前，先读 OpenAI 当前的价格和保留条款。

### 能做什么

**对话。** 接通后，它先用中文说「你好，我在听」，然后等你。你已经在说话，它就直接回答。回答保持简短。你插话时，它应停下听。

**查公开资料。** 你明确要求上网，或问题依赖天气、新闻、营业时间、赛果、交通这类实时事实时，查询交给 `gpt-6-luna` 的网页搜索。没说城市，而且当前对话里也没有城市，它应先问。从查询发出起等 15 秒。超时、失败，或这次会话不能搜索时，它应说没查到，不许猜。它嘴里说「正在查」，不能证明查询已经发出。

**调这一次的声音。** 口令在 Pin 上识别，只改这次通话的播放。系统音量和提示音不动。挂断后再打，回到默认。模型核对不了扬声器，所以它不应声称已经调好。看方块下面的音量格。

**自己结束。** 点实心方块可以挂断。连续 10 分钟没有有效对话，会话也会结束。

搜索和通话都会把音频或会话上下文送到 OpenAI，搜索可能另计费用。不要在通话里说密钥、精确住址或其他不该离开设备的内容。

### 投影怎么用

1. 打开后看到麦克风。点一次。还没有录音权限时，系统弹出授权。第一次授权不要跳过。
2. 点下去之后，画面先全黑。750 毫秒后变成三个点。这两步里，本地麦克风还没打开。再点一次，取消并退出。
3. 变成实心方块，表示这个进程认为麦克风已经打开。这时可以说话。方块不表示你听得到对方，也不表示对方听得到你。
4. 再点方块，挂断并退出。
5. 待机时，麦克风左边有返回箭头。点箭头关闭 Live，露出打开它之前的那一页。这个应用不会自己去打开系统设置。实际回到哪一页，由 PenumbraOS 决定。
6. 看到钥匙，表示还没有可读的凭据。点钥匙没有动作。点左边箭头离开。
7. 锁屏时画面全黑。点了没有动作。

通话进行中，界面一旦暂停，或窗口失去焦点，通话就结束。放下手掌会不会让界面暂停，取决于 PenumbraOS。

### 音量怎么说

在方块出现之后说。方块下面的绿格是应用已经接受的增益，不是测到的响度。一条横线表示播放端没有接受。请用耳朵确认声音有没有变。

| 你说 | 应用做什么 | 方块下 |
| --- | --- | --- |
| 声音小一点，或声音大一点 | 减 40，或加 40 | 按结果变化 |
| 再小一点，或再大一点 | 同上 | 按结果变化 |
| 把音量调到百分之四十 | 设为 40 | 两格 |
| 把音量调到一半 | 设为 50 | 三格 |
| 恢复音量，或重置音量 | 回到 100 | 五格 |

也可说「音量」而不是「声音」，或说调低、调高、小声、大声。增益限制在 20 到 140。默认 100 是五格，60 是三格，140 是七格。计算是 `min(7, (增益 + 19) / 20)`。

口令要整句说完。两段话隔了 450 毫秒以上，后一段单独算。一句将超过 48 个字时，不再当口令。少量「请帮我把」这类前缀会被去掉，常见繁体也会先换成简体。

不高于 100 时，改的是 Android 播放音轨。高于 100 时，同时提高 WebRTC 播放增益。这依赖仓库锁定的 WebRTC 版本。离线测试检查口令解析和播放调用，不测量扬声器外面的声压。

### 仓库里有什么

| 路径 | 内容 |
| --- | --- |
| `src/pin/live/` | 会话、网页搜索、音量、凭据存储 |
| `voice/` | 投影、通话界面、未签名包的构建脚本 |
| `tests/` | 13 套核心测试，不连真机，不用密钥 |
| `voice/jvm/` | Android 模拟测试 |
| `check.sh` | 核对依赖并跑核心测试 |
| `NOTICE.md` | 上游 PenumbraOS 来源和第三方依赖 |
| `LICENSE` | MIT |

`.deps/` 和 `out/` 是本地构建产物，不进 Git。不要把安装包、签名材料或密钥提交进来。

### 构建

需要 Bash、JDK、Python 3、curl、shasum、file、zip 和 unzip。脚本按 Java 11 字节码编译，JDK 25 可以运行。安装 Android SDK platform 35 和 build-tools 35.0.1。设置 `ANDROID_HOME`。如果工具不在默认位置，改设 `ANDROID_JAR` 和 `ANDROID_BUILD_TOOLS`。`java` 不在 `PATH` 上时，设置 `JAVA_HOME`。

```sh
bash check.sh
bash voice/build.sh
python3 voice/jvm/dependencies.py --fetch
bash voice/jvm/test.sh
```

第一条命令在缺少文件时下载 WebRTC Android `150.7871.10` 和 JSON-java `20250517`，核对 SHA-256，再跑 13 套核心测试。第二条命令写出未签名包 `out/live-unsigned.apk`，并检查版本号 513 和 `arm64-v8a`。后两条命令拉取模拟测试依赖并运行 Robolectric。这些测试不用手机、麦克风、账号或 API 密钥。

### 接上真机之前

下面任一项不符，应用会在连接前停下。

| 检查 | 要求 |
| --- | --- |
| 厂商和型号 | Humane，Ai Pin |
| 进程 | Android 12 或更新，64 位，`arm64-v8a` |
| 显示版本 | `1.1.5 (101.000105.08.20)` |
| `com.penumbraos.systeminjector` | `2026-05-29.1` |
| `com.penumbraos.hook` | `2026-08-15.0` |
| `com.penumbraos.server` | `2026-08-15.0` |
| `com.penumbraos.hook.injector` | `2026-08-15.0` |
| Hook 与 Server 签名 | `voice/PinPlatform.java` 里核对的公开发行摘要 |

别的 PenumbraOS 构建不会自动适配。本仓库不包含系统注入器、Hook 和安装器。把应用装到设备上，走你自己的受信路径。先读那条路径。安装器可能卸载应用、改写包记录，并重启系统进程。

刚克隆的源码不能打开付费会话。在同一个应用里、投影之外做配钥界面。用户解锁后调用 `PinVault.save`，传入用完即弃的文本，然后立刻清掉这段文本。删除调用 `PinVault.erase`。凭据放在 Android Keystore，别名 `pin.live.openai.v1`，算法 AES-GCM，只写在应用自己的 no-backup 目录 `live.enc`。没有从网络导入密钥的功能，投影上也不能输入密钥。

用一把单独的、可吊销的、带消费上限的凭据，放在你控制的硬件上。不要把凭据写进源码、APK、日志、Intent、命令行或 GitHub issue。不要把同一把密钥分给多个人。

`voice/AndroidManifest.xml` 只声明这八项权限：`RECORD_AUDIO`、`MODIFY_AUDIO_SETTINGS`、`ACCESS_NETWORK_STATE`、`INTERNET`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`RECEIVE_BOOT_COMPLETED`、`WAKE_LOCK`。界面禁止备份，并阻止系统截图。

Humane、PenumbraOS、OpenAI 是兼容目标和外部服务的名字。这些名字的所有者不赞助本项目。上游和依赖见 [NOTICE](NOTICE.md)。许可是 MIT，见 [LICENSE](LICENSE)。

## English

PenumbraOS Live is a standalone voice app for the Humane Ai Pin. The Pin connects to OpenAI by itself. You can talk, look up public information, and change the loudness of the current call by speaking.

This repository publishes source, tests, and an unsigned build. It does not publish a system image, an installer, or a credential.

### What it is

The Android package is `pin.live.penumbra`, version name 0.5.13, version code 513. Audio is two-way WebRTC to OpenAI Live. No computer sits in the middle of the call.

The projector shows one green shape on a black field. There is no caption, no settings panel, no gray edge, and no anti-aliasing.

The live model is `gpt-live-1.1`. The session sets `store` to false. That flag is a request parameter. It does not, by itself, prove that the service retains nothing. Read the current OpenAI pricing and retention terms before you place a real call.

### What you can do

**Talk.** After connect, the app asks the model to say “你好，我在听” and wait. If you already spoke, it answers you. Replies stay short. When you interrupt, it is instructed to stop and listen.

**Look up public facts.** If you ask it to search, or the question depends on weather, news, business hours, scores, or traffic, the lookup goes to `gpt-6-luna` with web search. If no city is known, it should ask first. The wait is 15 seconds from the moment the lookup is sent. On timeout, failure, or a session that cannot search, it should say that it found nothing and should not guess. Hearing “I am looking it up” does not prove that a lookup was sent.

**Change this call’s loudness.** The Pin matches the phrase on device and changes playback for this call only. System volume and notification sounds stay put. The next call starts at the default again. The model cannot hear the speaker, so it is told not to claim that the volume changed. Look at the bars under the square.

**End the session.** Tap the solid square, or leave the call idle. Ten minutes without speech ends it.

A call sends audio and session context to OpenAI. Search can add charges. Do not speak a credential, a precise address, or anything else that should stay on the device.

### How to use the projector

1. Open the app. You see a microphone. Tap it. If recording permission is missing, Android shows the permission dialog. Do not skip that first grant.
2. The field goes black. After 750 ms it shows three dots. The local microphone is not open yet during either of those frames. Tap again to cancel and leave.
3. A solid square means this process reports the microphone open. Speak then. The square does not mean you can hear the model, and it does not mean the model can hear you.
4. Tap the square again to hang up and leave.
5. On the idle microphone screen, a left arrow sits beside the microphone. Tap the arrow to close Live and reveal the screen that opened it. This app does not launch Settings. Which screen comes back is up to PenumbraOS.
6. A key means no credential can be read. Tapping the key does nothing. Tap the left arrow to leave.
7. A locked screen is a black field. A tap does nothing.

If the activity pauses during a call, or the window loses focus, the call ends. Whether lowering your hand pauses the activity depends on PenumbraOS.

### How to ask for a volume change

Say it after the square is visible. The green bars under the square are the gain the app accepted. They are not a measurement of speaker loudness. One horizontal line means playback did not accept the change. Confirm with your ear.

| You say | The app does | Under the square |
| --- | --- | --- |
| 声音小一点, or 声音大一点 | Subtract 40, or add 40 | Follows the result |
| 再小一点, or 再大一点 | Same step | Follows the result |
| 把音量调到百分之四十 | Set 40 | Two bars |
| 把音量调到一半 | Set 50 | Three bars |
| 恢复音量, or 重置音量 | Return to 100 | Five bars |

You can say 音量 instead of 声音, and you can say 调低, 调高, 小声, or 大声. Gain stays between 20 and 140. The default, 100, is five bars. 60 is three bars. 140 is seven bars. The count is `min(7, (gain + 19) / 20)`.

Say the phrase as one utterance. A gap longer than 450 ms starts a new utterance. An utterance that would pass 48 characters is not a volume command. A short polite prefix is removed, and common traditional characters are folded to simplified characters first.

At 100 and below, the app sets the Android playback track. Above 100, it also raises the WebRTC playback gain. That path is tied to the WebRTC build pinned in this repo. Offline tests check phrase parsing and the playback call. They do not measure sound outside the speaker.

### What is in the repository

| Path | Contents |
| --- | --- |
| `src/pin/live/` | Session, web search, volume, credential storage |
| `voice/` | Projector, call screen, unsigned-package build |
| `tests/` | 13 core suites, no device and no credential |
| `voice/jvm/` | Android simulation tests |
| `check.sh` | Checks dependencies and runs the core suites |
| `NOTICE.md` | Upstream PenumbraOS credit and third-party code |
| `LICENSE` | MIT |

`.deps/` and `out/` are local build output. They are not in Git. Do not commit packages, signing material, or credentials.

### Build

You need Bash, a JDK, Python 3, curl, shasum, file, zip, and unzip. The scripts compile to Java 11 bytecode. JDK 25 can run them. Install Android SDK platform 35 and build-tools 35.0.1. Set `ANDROID_HOME`. If the tools live elsewhere, set `ANDROID_JAR` and `ANDROID_BUILD_TOOLS` instead. Set `JAVA_HOME` when `java` is not on `PATH`.

```sh
bash check.sh
bash voice/build.sh
python3 voice/jvm/dependencies.py --fetch
bash voice/jvm/test.sh
```

The first command downloads WebRTC Android `150.7871.10` and JSON-java `20250517` when those files are missing, checks their SHA-256, and runs the 13 core suites. The second writes the unsigned package `out/live-unsigned.apk` and checks version code 513 and `arm64-v8a`. The last two fetch the simulation-test jars and run Robolectric. Those tests do not use a phone, a microphone, an account, or an API key.

### Before a call on hardware

The app stops before connect unless every row matches.

| Check | Required value |
| --- | --- |
| Manufacturer and model | Humane, Ai Pin |
| Process | Android 12 or newer, 64-bit, `arm64-v8a` |
| Display version | `1.1.5 (101.000105.08.20)` |
| `com.penumbraos.systeminjector` | `2026-05-29.1` |
| `com.penumbraos.hook` | `2026-08-15.0` |
| `com.penumbraos.server` | `2026-08-15.0` |
| `com.penumbraos.hook.injector` | `2026-08-15.0` |
| Hook and Server signer | Public release digest checked in `voice/PinPlatform.java` |

A different PenumbraOS build is not adapted for you. This tree does not include the system injector, the hook, or an installer. Use your own trusted path to put the app on a device, and read that path first. An installer can remove the app, rewrite package records, and restart system processes.

A fresh clone cannot open a paid session. Add a setup screen in this same app, off the projector. While the user is unlocked, call `PinVault.save` with text you discard immediately, then wipe that text. Call `PinVault.erase` to remove it. Storage is the Android Keystore, alias `pin.live.openai.v1`, AES-GCM, and one file, `live.enc`, in the app’s no-backup directory. There is no network import, and the projector has no place to type a credential.

Use a separate revocable credential with a spending limit, on hardware you control. Do not put it in source, an APK, a log, an intent, a shell argument, or a GitHub issue. Do not share one credential across people.

`voice/AndroidManifest.xml` declares eight permissions: `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `ACCESS_NETWORK_STATE`, `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `RECEIVE_BOOT_COMPLETED`, and `WAKE_LOCK`. Backup is off, and the window blocks screenshots.

Humane, PenumbraOS, and OpenAI name compatibility targets and outside services. Their owners do not sponsor this project. Upstream credit is in [NOTICE](NOTICE.md). The license is MIT, in [LICENSE](LICENSE).
