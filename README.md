# Magpie for Android

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](./LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(arm64--v8a)-3DDC84.svg)](https://magpie.zlfrp.top/)
[![Website](https://img.shields.io/badge/Website-magpie.zlfrp.top-007AFF.svg)](https://magpie.zlfrp.top/)

**English** · [简体中文](./README.zh-CN.md)

Magpie for Android wraps the open-source [yetone/magpie](https://github.com/yetone/magpie) Go gateway into a native Android app. Turn a daily or spare Android phone into a local AI gateway on `127.0.0.1:3425`, share it over Wi-Fi, or reach it remotely through the built-in `frpc` client.

Website & prebuilt downloads: [magpie.zlfrp.top](https://magpie.zlfrp.top/) (繁體中文) · [magpie.zlfrp.top/zh-CN/](https://magpie.zlfrp.top/zh-CN/) (简体中文)

---

## What it does

- Runs OpenAI (`/v1`), Anthropic, and Gemini (`/v1beta`) compatible endpoints directly on your phone. Works with Claude Code, Codex CLI, OpenCode, Cherry Studio, Chatbox, and regular `curl` requests, including safe local CORS for WebView/browser clients.
- Bundles the arm64 Bun 1.4.2 runtime (`libbun.so`) so you can install community plugins and sign in via browser OAuth, Device Code, SMS verification, cookies, or setup tokens without setting up Termux.
- Handles multiple accounts per provider with per-account quota caps, concurrency limits, and 10 scheduling strategies (primary-first, earliest reset, drain-first, round-robin, balance-first, weighted, etc.).
- Switches to a fallback upstream automatically if first-token latency times out, queues requests when an account is busy instead of bouncing `429`, and routes requests inside a single `group/daily` endpoint based on images, context length, or reasoning effort.
- Normalizes reasoning efforts across providers and lets you run a quick live check on any model to verify whether thinking tokens are actually returned.
- Ships with `fatedier/frp` (`frpc v0.72.1`) patched for Android pure-Go DNS resolution, with its own on/off switch, `frpc.toml` editor, local HTTPS cert path checks, and one-tap loopback API key lock.
- Uses Jetpack Compose + [Mochi Compose / iOS](https://github.com/feice11/mochi-compose) for the UI, with optional Liquid Glass or solid surfaces, OLED pure-black dark mode, and Traditional / Simplified Chinese switching.
- Keeps all credentials, tokens, and logs inside the Android app sandbox. No relay server sits between your phone and the upstream AI APIs.

---

## Install

Download `Magpie_v*-debug.apk` (`arm64-v8a`, Android 8.0+) from [GitHub Releases](https://github.com/Solitudeit/Magpie/releases) or [magpie.zlfrp.top](https://magpie.zlfrp.top/), and verify the `.sha256` file before installing.

The APK is around 129 MB because it packs the arm64 Go core (`libmagpie.so`), Bun runtime (`libbun.so`), `frpc` (`libfrpc.so`), and provider icons so it works out of the box with no external runtime.

---

## Build from source

Full prerequisites and details are in [BUILDING.md](./BUILDING.md). If you already have JDK 17, Go >= 1.26, and Android SDK 36 installed:

```bash
./scripts/build-core.sh
./scripts/build-frpc.sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

---

## Layout

```text
.
├── app/                     # Android Compose app & unit tests
├── patches/                 # Android patches applied to upstream yetone/magpie
│   ├── android-cors.patch
│   └── android-reasoning-efforts.patch
├── scripts/                 # Toolchain check, Go core + Bun, and frpc build scripts
├── .github/workflows/       # Android CI & automatic gh-pages release sync
├── BUILDING.md
└── LICENSE                  # GNU GPL-3.0
```

The static website is maintained on the [`gh-pages`](https://github.com/Solitudeit/Magpie/tree/gh-pages) branch.

---

## Licenses

The APK packages five parts with compatible open-source licenses:

| Part | License | Source |
| :--- | :--- | :--- |
| Android app shell (`com.magpie.android`) | **GPL-3.0** | This repo ([`LICENSE`](./LICENSE)) |
| Gateway core (`libmagpie.so`) + `patches/*.patch` | **MIT** | [yetone/magpie](https://github.com/yetone/magpie) |
| Bun 1.4.2 (`libbun.so`, statically links JSC/WebKit) | **MIT + LGPL-2.1** | [oven-sh/bun](https://github.com/oven-sh/bun) / [oven-sh/webkit](https://github.com/oven-sh/webkit) |
| Bundled `frpc v0.72.1` (`libfrpc.so`) | **Apache-2.0** | [fatedier/frp](https://github.com/fatedier/frp) |
| UI & Kotlin/Android dependencies (Mochi Compose/iOS/Icons, Capsule, Backdrop, AndroidX, OkHttp, Coil, Lucide) | **Apache-2.0 / ISC** | [feice11/mochi-compose](https://github.com/feice11/mochi-compose) |

See [`app/src/main/assets/NOTICE.txt`](./app/src/main/assets/NOTICE.txt) for full third-party notices and LGPL-2.1 relinking steps.

---

## Disclaimer

Provided as-is, with no guarantee of uptime, safety, or long-term compatibility. Third-party AI APIs, OAuth flows, and rate-limit policies change often and are outside this project's control. Make sure you set a dedicated Caller Key before exposing the gateway on LAN or over `frpc`. This is an independent project and is not affiliated with any AI provider or upstream `yetone/magpie`.
