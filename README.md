# TvhGO

<p align="center"><img src="docs/icon.png" width="120" alt="TvhGO"></p>

**A modern, lightweight Android client for [Tvheadend](https://tvheadend.org/) — Channels, built-in Broadcast Media3 Player, EPG, DVR, Real-time Status, and Encrypted LAN Sync.**

Built with **Kotlin + Jetpack Compose + Material 3 (Material You) + Media3 ExoPlayer (FFmpeg Broadcast Audio)** and shrunk with **R8 Full Mode** into a single ~8 MB APK.

[![Build](https://github.com/EasyDonald/TvhGO/actions/workflows/android-build.yml/badge.svg)](https://github.com/EasyDonald/TvhGO/actions/workflows/android-build.yml)
[![Release](https://img.shields.io/badge/Version-2.0.0%20Major%20Update-0EA5E9.svg)](CHANGELOG.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-6.0%2B-blue.svg)](https://developer.android.com)
[![Stack](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF.svg)](https://developer.android.com/compose)

> **v2.0.0 Major Update / 2.0.0 架构重构大更新**: TvhGO 2.0.0 is a ground-up rewrite built with Jetpack Compose, Material 3 (Material You), built-in Media3 + FFmpeg broadcast player, encrypted LAN sync, and in-app auto-updates. The legacy `1.x` line remains preserved in Releases.  
> 中文说明见下方 [中文](#中文)

---

## Features

### Channels
- **Dual Display Modes**: switch between classic **List mode** and **2-column Card Grid mode** (framed picon/number preview canvas + EPG progress bar, tap to play directly, tap info for 7-day EPG)
- **Horizontal Group Chips**: instant 1-tap switching across All, Pinned (`★`), and Tvheadend channel tags, plus channel search and `1→9 / 9→1 / A→Z` sorting
- **Per-Channel Detail Page**: 7-day EPG grouped by day, quick record / series autorec, per-channel stream profile override, and stream URL copy

### Built-in Broadcast Player (Media3 + FFmpeg)
- **Full Broadcast Audio Support**: bundles `org.jellyfin.media3:media3-ffmpeg-decoder` (`libffmpegJNI.so`) with `EXTENSION_RENDERER_MODE_PREFER`, natively decoding **MP2, AC-3, E-AC-3, DTS, AAC-LATM, TrueHD, MLP, FLAC, ALAC, Opus, Vorbis, and PCM** while keeping hardware video decoding
- **Dual-Audio Stereo / Left / Right Channel Switch**: real-time PCM `ChannelMixAudioProcessor` lets you switch between Stereo, Left, and Right audio channels without rebuffering
- **HW/SW Video Decode Resilience**: automatic fallback on decoder failure, an **8-second silent HW-stall watchdog**, and a 1-tap `HW / SW` toggle pill in the toolbar
- **GPU Adaptive Deinterlacing**: optional real-time OpenGL ES comb-filter shader (`DeinterlaceGlEffect`) with persistent toggle in Settings and inside the player toolbar to eliminate 1080i/576i motion combing
- **AVS / AVS+ / AVS2 / AVS3 TS Demuxing**: custom `BroadcastTsPayloadReaderFactory` (`0x42 / 0xD2 / 0xD4`) with device `MediaCodecList` hardware decoder detection
- **Full-Screen OSD & Ergonomics**:
  - Live channel zapping drawer (searchable + now-playing EPG), prev/next channel buttons, and 1-tap **Record current programme** button
  - Audio track & L/R channel sheet, embedded DVB/CEA/VTT subtitle picker, playback speed (`0.5x–2.0x`), **7-mode aspect ratio** via `TextureView` matrix scaling (including true **forced 16:9**, **forced 4:3**, and full-screen stretch), real-time stream info dialog, PiP, screen lock, and portrait-scrollable bottom toolbar
  - Edge dead-zones (`36dp` sides / `52dp` top-bottom) + `24dp` direction-locked drag slop for live system-baseline brightness, volume, and DVR horizontal seek
- **External Players**: unified player selector with **installed video player scanner**, manual package entry, and system chooser

### EPG
- **Timeline Grid & List Dual Views**: interactive Compose Canvas timeline with time ruler, now-line, and drag scrolling, or searchable list view
- **`Now / +3h` Navigation**, group filter, configurable `6h / 12h / 24h` window, and server-wide search across the full EPG database
- Tap any programme to play, record (supports recording currently airing programmes from now), or create a series autorec rule

### DVR
- Mirrors all 6 Tvheadend tabs: **Upcoming / Finished / Failed / Removed / Autorec / Timerec**, showing **total & available server disk space** (`/api/status/diskspace`) alongside finished recording usage
- Create custom recordings, autorec rules, and weekday timerec rules using custom Compose **Date & Time pickers** and a **searchable, tag-filtered channel picker**
- Tap running recordings to view live 3-second polling details, play recorded part, edit parameters, or stop/cancel; destructive actions are highlighted in red; play or download recordings via Tvheadend `/play/ticket/dvrfile/<uuid>` one-time tickets

### Real-Time Status
- Strictly mirrors Tvheadend's `/api/serverinfo`, `/api/status/subscriptions`, `/api/status/inputs`, and `/api/status/connections` with toggleable **1s live refresh**
- Both subscription and input stream bitrates displayed in `kbps` matching the Tvheadend web UI, signal/SNR meters, BER/UNC/TE/CC counters, and per-user / single / all connection drop

### Encrypted LAN Data Sync & Backup
- **Radar Peer Discovery**: auto-discover nearby TvhGO devices on the same Wi-Fi (UDP broadcast) + manual `IP:port` fallback
- **AES-256-GCM Encrypted Transfer**: 4-digit pairing PIN encrypts all server profiles, external players, per-channel profiles, pinned channels, and preferences over LAN TCP
- **Offline JSON Backup**: export and import complete configuration files via Android Storage Access Framework, also accessible from the first-run onboarding dialog

### In-App Auto-Update
- Checks updates on launch (silent, respects ignored versions) and manually from Settings
- Supports **built-in `github.io` static update manifest + direct GitHub API + built-in / custom mirror prefix fallback**, live download progress bar, and one-tap `FileProvider` APK installation

### Design & Theme
- **Material You Dynamic Color** on Android 12+ with a neutral blue-slate Material 3 fallback on older versions
- **System / Dark / Light** 1-tap theme selector synced with edge-to-edge system bars
- Translucent draggable **Liquid Glass** floating bottom navigation bar and toggles paired with crisp flat Material 3 cards and center dialogs
- Four languages: 简体中文 / 繁體中文 / English / 日本語

---

## Build & GitHub Actions CI

### Local Build
Requirements:
- JDK 17
- Android SDK (`platforms/android-36`, `build-tools/35.0.0`)

```bash
./gradlew :android:assembleRelease
```

The release APK is generated at `android/build/outputs/apk/release/android-release.apk`.

### Automated GitHub Actions Build & Release
This repository includes [.github/workflows/android-build.yml](.github/workflows/android-build.yml):

1. **Every push / PR to `main`** (or manual **Actions → Run workflow**): automatically builds the R8 Release APK and uploads `TvhGO-<ref>.apk` + `.sha256` as workflow artifacts.
2. **Release tags (`v*`)**: pushing a version tag (e.g. `git tag v2.0.0 && git push origin v2.0.0`) builds the APK and **automatically publishes a GitHub Release** with the APK attached — immediately picked up by TvhGO's built-in updater.
3. **Optional Release Signing**: configure these repository secrets under **Settings → Secrets and variables → Actions** (if omitted, CI falls back to debug signing):
   - `SIGNING_KEY_BASE64`: base64-encoded `.jks` keystore (`base64 -w 0 release.jks`)
   - `KEYSTORE_PASSWORD`: keystore password
   - `KEY_ALIAS`: key alias
   - `KEY_PASSWORD`: key password

---

## Project Layout

```text
.
├── .github/workflows/
│   └── android-build.yml              # GitHub Actions CI + tag Release publisher
├── android/
│   ├── AndroidManifest.xml
│   ├── build.gradle.kts               # Gradle 8.13 + Kotlin 2.3 + Compose + Media3 + R8
│   ├── compose-stability.conf         # Compose compiler stability config
│   ├── proguard-rules.pro             # R8 Full Mode + Media3 FFmpeg/GL keep rules
│   ├── res/                           # Material vector icons, FileProvider paths
│   └── src/com/easydonald/tvhgo/
│       ├── MainActivity.kt            # Edge-to-edge shell, top bar, Liquid Glass nav
│       ├── PlayerActivity.kt          # Built-in Media3 + FFmpeg + GPU deinterlace player
│       ├── ChannelDetailActivity.kt   # 7-day per-channel EPG & profile override
│       ├── LanSyncActivity.kt         # Radar LAN sync & JSON backup UI
│       ├── LogActivity.kt             # Live Tvheadend comet log & App log viewer
│       ├── AppUpdater.kt              # GitHub Release updater with mirror fallback
│       ├── ConfigBackup.kt            # Full JSON backup & AES-256-GCM crypto
│       ├── LanSyncEngine.kt           # UDP discovery & TCP encrypted transfer
│       ├── TvhApi.java                # Tvheadend REST client (Basic/Digest/Auth token)
│       ├── Prefs.java, I18n.java, ImageLoader.java, Models.kt
│       └── ui/
│           ├── channels/              # ChannelsScreen (List + 2-column Card Grid)
│           ├── dvr/                   # DvrScreen & DvrDialogs
│           ├── epg/                   # EpgScreen & Compose Canvas EpgTimelineGrid
│           ├── status/                # StatusScreen (1s live telemetry)
│           ├── settings/              # SettingsScreen & Onboarding/Update dialogs
│           ├── player/                # PlayerOverlays, PlayerSheets, ChannelMixAudioProcessor, DeinterlaceEffect, BroadcastTsSupport
│           ├── components/            # Flat MD3 dialogs, sheets, DateTimePickerDialog, chips, formatters
│           ├── state/                 # TvhAppState
│           └── theme/                 # TvhTheme (Material You) & LiquidGlass
├── CHANGELOG.md
└── README.md
```

## Tvheadend API Notes

| Purpose | Endpoint |
| --- | --- |
| Server info / tags / channels | `/api/serverinfo`, `/api/channeltag/list`, `/api/channel/grid` |
| Save a channel | `POST /api/idnode/save` (`node={...}`) |
| Live stream | `/stream/channel/<uuid>?profile=<name>` |
| Status | `/api/status/subscriptions`, `/api/status/inputs`, `/api/status/connections` |
| Drop connections | `POST /api/connections/cancel` (`id=<connId>` or `id=all`) |
| EPG | `/api/epg/events/grid?channel=&start=&limit=&sort=start&dir=ASC` |
| Stream profiles | `/api/idnode/load?class=profile` |
| DVR lists | `grid_upcoming`, `grid_finished`, `grid_failed`, `grid_removed` |
| Autorec / Timerec | `/api/dvr/autorec/grid`, `/api/dvr/timerec/grid` |
| Create recording | `POST /api/dvr/entry/create_by_event`; custom: `create` with `conf=<JSON>` |
| Re-record | `POST /api/dvr/entry/rerecord/toggle` (`uuid=`) |
| Cancel / stop / delete | `POST /api/dvr/entry/cancel`, `/stop`, `/api/idnode/delete` |

Gotchas:
- Subscription `in`/`out` is reported in **Bytes/s** (`÷ 125` → `kbps`), whereas `/api/status/inputs` `bps` is in **bits/s** (`÷ 1000` → `kbps`, matching Tvheadend's web UI).
- `/api/epg/events/grid` ignores `start_time`/`end_time`; use `start` offset + `limit` or binary search.
- DVR playback and downloads request a one-time `?ticket=` via `/play/ticket/dvrfile/<uuid>` (compatible with both Digest and Basic auth), falling back to Basic/`?auth=`.
- `title` in `/api/dvr/entry/create` must be a `langstr` object such as `{"chi":"..."}`.

## Privacy of Screenshots
Server URLs are **never shown on main screens** (header, channel list, status page, settings rows) — only the profile name is displayed. Raw server URLs appear exclusively inside the server edit dialog.

## License

MIT — see [LICENSE](LICENSE).

---

## 中文

> **TvhGO 2.0.0 架构重构大更新**：全新 **Kotlin + Jetpack Compose + Material 3（Material You 动态取色）+ Media3 ExoPlayer（内置 FFmpeg 广电音频软解）** 架构重构版本，经 **R8 Full Mode** 优化后整包约 8 MB。原有 `1.x` 版本仍在 Releases 中保留。

### 核心功能
- **频道（列表 / 卡片双模式）**：支持经典列表与双列独立卡片网格一键切换；顶部横滑分组芯片条、搜索、排序（`1→9 / 9→1 / A→Z`）、置顶频道、7 天按天节目单、跨整点自动刷新「正在播出」进度条、并发限流与失败退避重试的台标缓存
- **内置广电播放器（Media3 + FFmpeg）**：
  - 集成 Jellyfin FFmpeg 音频软解扩展，原生支持 **MP2 / AC-3 / E-AC-3 / DTS / AAC-LATM / TrueHD / MLP / FLAC / ALAC / Opus / PCM** 全部广电音频
  - 内置实时 **立体声 / 左声道 / 右声道** 切换（双语广播零重缓冲热切）、**硬解 / 软解** 手动切换与 8 秒无首帧自动回退软解看门狗
  - 内置 **GPU 实时自适应反交错滤镜**（设置页与播放器底栏均可随时开关），消除 1080i/576i 隔行拉丝
  - 支持广电 MPEG-TS **AVS / AVS+ / AVS2 / AVS3** 解复用与本机硬件解码器自动探测
  - 右侧实时换台抽屉、一键**录制当前节目**、音轨/字幕选择、倍速、**7 种画面比例（基于 `TextureView` 真正变形的强制 16:9 / 强制 4:3 / 拉伸铺满）**、流媒体技术信息、锁屏、画中画（PiP）、边缘防误触亮度/音量/快进手势，以及本机外部播放器自动扫描
- **EPG**：时间轴画布与列表双视图切换、「现在 / +3h」导航、全库节目搜索、点节目直接播放/录制/创建同系列自动录制
- **录制（DVR）**：完整对齐 Tvheadend 六大分类（待录制 / 已完成 / 失败 / 已移除 / 自动录制 / 定时录制），已完成页同时展示录制占用与服务器总存储/可用空间；内置自绘日期时间选择器与带搜索/Tag 筛选的频道选择器；正在录制的节目支持实时详情、编辑参数、停止录制与红色危险操作高亮；通过官方 `/play/ticket/dvrfile/<uuid>` 票据鉴权稳定播放与下载录制文件
- **实时状态**：严格展示 Tvheadend 服务器信息、1 秒实时订阅/输入流/连接、信号/SNR/BER/TE/CC 遥测、网页端同款 `kbps` 订阅/输入流码率及一键断开连接
- **服务器配置 & 局域网数据同步**：支持协议/主机/端口/路径拆分填写（支持粘贴完整 URL 自动拆分与 IPv6 自动加方括号）、全屏雷达自动发现附近设备 + 4 位配对码 **AES-256-GCM** 局域网加密传输 + JSON 配置文件导出/导入
- **应用内自动更新**：内置 `github.io` 静态更新清单 + GitHub API 直连 + 内置/自定义加速镜像自动回退、进度条流式下载与一键唤起系统安装器
- **视觉与主题**：Android 12+ 自动跟随系统 Material You 动态配色（低版本蓝灰 Material 3），支持日间/夜间/跟随系统、悬浮可拖动液态玻璃底栏与开关、扁平化居中弹窗，完整内置简中/繁中/英文/日文

### 本地编译与 GitHub Actions 自动打包
```bash
# 本地构建 Release APK（需要 JDK 17 + Android SDK 36 / build-tools 35.0.0）
./gradlew :android:assembleRelease
```
- 仓库已配置 [.github/workflows/android-build.yml](.github/workflows/android-build.yml)：推送到 `main` 自动编译并产出 APK Artifact；推送 `v*` 标签（如 `git tag v2.0.0 && git push origin v2.0.0`）自动打包并发布 GitHub Release（可直接被应用内自动更新拉取）。
- 若需正式签名，在 GitHub 仓库 `Settings → Secrets and variables → Actions` 配置 `SIGNING_KEY_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD` 即可；未配置时自动使用 debug 签名。

### 许可证
MIT
