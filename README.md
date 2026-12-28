# Magpie for Android

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](./LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(arm64--v8a)-3DDC84.svg)](https://magpie.zlfrp.top/)
[![Website](https://img.shields.io/badge/Website-magpie.zlfrp.top-007AFF.svg)](https://magpie.zlfrp.top/)

A local-first AI model aggregation and smart routing gateway for Android, built on top of the open-source [yetone/magpie](https://github.com/yetone/magpie) Go core and the native Bun plugin runtime.

> **Official Website & Downloads**: [magpie.zlfrp.top](https://magpie.zlfrp.top/) (繁體中文) · [magpie.zlfrp.top/zh-CN/](https://magpie.zlfrp.top/zh-CN/) (简体中文)

---

## Key Features

- **Unified Local AI Gateway**: Exposes OpenAI (`/v1`), Anthropic, and Gemini (`/v1beta`) compatible endpoints on `127.0.0.1:3425` or LAN, with built-in safe local CORS support for clients such as Claude Code, Codex CLI, OpenCode, Cherry Studio, and Chatbox.
- **Multi-Provider & Multi-Account Management**: Bundles a native arm64 Bun runtime (`libbun.so`) for 80+ community plugins, supporting browser OAuth, Device Code, SMS verification, Cookie, and Setup Token sign-in. Isolates multiple accounts per provider with 10 scheduling strategies (primary-first, earliest reset, drain-first, round-robin, balance-first, weighted, etc.).
- **Official Reasoning Efforts & Conditional Routing**: Cross-platform reasoning-effort normalization and one-tap live verification per model, paired with TTFT failover, busy-queue buffering, and rule-based routing for vision, long-context, summary, and high-reasoning requests.
- **Built-in FRPC Remote Access**: Embeds `fatedier/frp` (`frpc v0.72.1`) with an Android pure-Go DNS resolver adapter, dedicated enable/disable toggle, `frpc.toml` editor, one-tap loopback API key enforcement, and local HTTPS certificate path detection.
- **Mochi iOS 26/27 Liquid Glass Native UI**: Built with Jetpack Compose and [Mochi Compose / iOS](https://github.com/feice11/mochi-compose), featuring a live-refracting Liquid Glass tab bar, G2 continuous corners, elastic switches, native pull-to-refresh hold feedback, optional OLED pure-black dark mode, and Traditional / Simplified Chinese UI switching.
- **Local-First Privacy & Background Keep-Alive**: All OAuth tokens, API keys, and request logs stay inside the device's app sandbox and connect directly to official provider endpoints. Includes a Foreground Service, crash-backoff watchdog, JobScheduler periodic guard, and boot receiver.

---

## Download & Install

Grab the latest prebuilt `Magpie_v*-debug.apk` (`arm64-v8a`, Android 8.0+) from [GitHub Releases](https://github.com/Solitudeit/Magpie/releases) or the [official website](https://magpie.zlfrp.top/). Always verify the accompanying `.sha256` checksum before installing.

---

## Building from Source

See [BUILDING.md](./BUILDING.md) for full toolchain prerequisites and reproducible build steps (cross-compiling the upstream Go core with `patches/*.patch`, downloading & verifying Bun 1.4.2, building `frpc`, running tests, and assembling the APK).

Quick start:

```bash
# 1. Cross-compile upstream Magpie Go core (applying patches/*.patch) & fetch Bun 1.4.2
./scripts/build-core.sh

# 2. Cross-compile bundled frpc v0.72.1 with Android DNS support
./scripts/build-frpc.sh

# 3. Run unit tests and assemble the debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

---

## Repository Layout

```text
.
├── app/                     # Android Jetpack Compose source code & JVM unit tests
├── patches/                 # Android-specific patches applied to upstream yetone/magpie
│   ├── android-cors.patch
│   └── android-reasoning-efforts.patch
├── scripts/                 # Toolchain check, Go core, Bun, and frpc build scripts
│   ├── setup-toolchain.sh
│   ├── build-core.sh
│   └── build-frpc.sh
├── .github/workflows/       # Android CI build & automated gh-pages release sync
├── BUILDING.md              # Detailed build instructions
└── LICENSE                  # GNU General Public License v3.0
```

> The static product website lives on the [`gh-pages`](https://github.com/Solitudeit/Magpie/tree/gh-pages) branch and is deployed via GitHub Pages to [magpie.zlfrp.top](https://magpie.zlfrp.top/).

---

## License & Layered Attribution

This project and its distributed APK consist of five clearly separated layers with fully compatible open-source licenses:

| Layer | Component | License | Upstream / Source |
| :--- | :--- | :--- | :--- |
| 1. Android Shell | Magpie for Android (`com.magpie.android`) | **GPL-3.0** | This repository ([`LICENSE`](./LICENSE)) |
| 2. Gateway Core | `yetone/magpie` (`libmagpie.so`) + `patches/*.patch` | **MIT** | [yetone/magpie](https://github.com/yetone/magpie) |
| 3. Plugin Runtime | Bun 1.4.2 (`libbun.so`) + JavaScriptCore / WebKit | **MIT + LGPL-2.1** | [oven-sh/bun](https://github.com/oven-sh/bun) / [oven-sh/webkit](https://github.com/oven-sh/webkit) |
| 4. Tunnel Client | `fatedier/frp` `frpc v0.72.1` (`libfrpc.so`) | **Apache-2.0** | [fatedier/frp](https://github.com/fatedier/frp) |
| 5. UI & Libraries | Mochi Compose / iOS / Icons, Capsule, Backdrop, AndroidX, OkHttp, Coil, Lucide | **Apache-2.0 / ISC** | [feice11/mochi-compose](https://github.com/feice11/mochi-compose) |

Full third-party attribution and LGPL-2.1 relinking instructions are bundled in [`app/src/main/assets/NOTICE.txt`](./app/src/main/assets/NOTICE.txt).

---

## Disclaimer

This software is provided free and open source **"AS-IS"**, without warranty of any kind. Provider APIs, OAuth flows, rate limits, and account compliance policies may change at any time and are outside the control of this project. Users are solely responsible for securing local/LAN access and complying with applicable third-party terms. This project is independent and not affiliated with or endorsed by any AI provider or upstream `yetone/magpie`.
