# Magpie for Android

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](./LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(arm64--v8a)-3DDC84.svg)](https://magpie.zlfrp.top/)
[![Website](https://img.shields.io/badge/Website-magpie.zlfrp.top-007AFF.svg)](https://magpie.zlfrp.top/)

[English](./README.md) · **简体中文**

把开源的 [yetone/magpie](https://github.com/yetone/magpie) Go 核心、Bun 插件运行时和 `frpc` 打包成一个原生 Android 应用。无论是日常主力机还是闲置旧手机，都能在 `127.0.0.1:3425` 运行本地 AI 网关，同 Wi-Fi 的电脑可直接连接，外出也能通过内置 `frpc` 访问。

官方网站与下载：[magpie.zlfrp.top](https://magpie.zlfrp.top/)（繁體中文） · [magpie.zlfrp.top/zh-CN/](https://magpie.zlfrp.top/zh-CN/)（简体中文）

---

## 主要功能

- 在手机本地提供 OpenAI (`/v1`)、Anthropic 与 Gemini (`/v1beta`) 兼容接口，支持 Claude Code、Codex CLI、OpenCode、Cherry Studio、Chatbox 以及常规 `curl` 调用，内置本地安全 CORS 预检与响应头。
- 内置 arm64 原生 Bun 1.4.2 运行时（`libbun.so`），无需配置 Termux 即可运行社区插件，支持浏览器 OAuth、Device Code、短信验证码、Cookie 与 Setup Token 登录。
- 支持同一平台登录多个账号，可分别设置单账号额度上限、并发限流与 10 种调度策略（主账号优先、最快重置、用完再切、轮询、余额优先、权重等）。
- 首字超时自动切换备用模型，上游繁忙时排队缓冲而不直接返回 `429`；客户端只需指向一个 `group/daily` 路由组，网关会按图片、上下文长度或思考档位自动分流。
- 跨平台自动补齐官方思考档位，支持对单个模型发起实时测试，确认是否真实返回推理 Token。
- 内置 `fatedier/frp`（`frpc v0.72.1`，含 Android 纯 Go DNS 解析适配），带独立开关、`frpc.toml` 编辑器、本地 HTTPS 证书路径检查与一键开启回环密钥校验。
- 界面基于 Jetpack Compose 与 [Mochi Compose / iOS](https://github.com/feice11/mochi-compose)，支持液态玻璃/实色材质切换、OLED 纯黑深色背景以及简体/繁体中文切换。
- 所有 OAuth 令牌、API 密钥和请求日志均保存在本机应用沙盒内，手机直接请求各平台官方接口，无第三方中转服务器。

---

## 下载安装

前往 [GitHub Releases](https://github.com/Solitudeit/Magpie/releases) 或 [官网](https://magpie.zlfrp.top/zh-CN/) 下载 `Magpie_v*-debug.apk`（`arm64-v8a`，Android 8.0+），安装前建议核对随附的 `.sha256` 校验文件。

安装包约 129 MB，因为内置了 arm64 Go 核心（`libmagpie.so`）、Bun 运行时（`libbun.so`）、`frpc`（`libfrpc.so`）及品牌图标，安装后即可使用，无需额外配置运行环境。

---

## 从源码构建

完整环境要求与说明见 [BUILDING.md](./BUILDING.md)。如果本机已安装 JDK 17、Go >= 1.26 与 Android SDK 36，可直接执行：

```bash
./scripts/build-core.sh
./scripts/build-frpc.sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

---

## 目录结构

```text
.
├── app/                     # Android Compose 源码与单元测试
├── patches/                 # 应用到上游 yetone/magpie 的 Android 补丁
│   ├── android-cors.patch
│   └── android-reasoning-efforts.patch
├── scripts/                 # 工具链检查、Go 核心 + Bun 与 frpc 构建脚本
├── .github/workflows/       # Android CI 构建与 gh-pages 自动同步工作流
├── BUILDING.md
└── LICENSE                  # GNU GPL-3.0
```

官方静态网站维护在本仓库的 [`gh-pages`](https://github.com/Solitudeit/Magpie/tree/gh-pages) 分支。

---

## 开源许可

安装包包含五个分层组件，协议彼此兼容：

| 组件 | 许可证 | 来源 |
| :--- | :--- | :--- |
| Android 应用壳层（`com.magpie.android`） | **GPL-3.0** | 本仓库（[`LICENSE`](./LICENSE)） |
| 网关核心（`libmagpie.so`）与 `patches/*.patch` | **MIT** | [yetone/magpie](https://github.com/yetone/magpie) |
| Bun 1.4.2（`libbun.so`，静态链接 JSC / WebKit） | **MIT + LGPL-2.1** | [oven-sh/bun](https://github.com/oven-sh/bun) / [oven-sh/webkit](https://github.com/oven-sh/webkit) |
| 内置 `frpc v0.72.1`（`libfrpc.so`） | **Apache-2.0** | [fatedier/frp](https://github.com/fatedier/frp) |
| UI 与 Kotlin / Android 依赖（Mochi Compose / iOS / Icons、Capsule、Backdrop、AndroidX、OkHttp、Coil、Lucide） | **Apache-2.0 / ISC** | [feice11/mochi-compose](https://github.com/feice11/mochi-compose) |

完整第三方声明及 LGPL-2.1 重链接说明见 [`app/src/main/assets/NOTICE.txt`](./app/src/main/assets/NOTICE.txt)。

---

## 免责声明

本软件按“现状”（AS-IS）免费开源提供，不保证持续可用、安全无误或长期兼容。第三方 AI 平台的接口、OAuth 流程及风控策略可能随时变动。开启局域网共享或 `frpc` 穿透前请务必配置独立的 Caller Key。本项目为独立开源项目，与所提及的任何 AI 平台及上游 `yetone/magpie` 均无官方关联。
