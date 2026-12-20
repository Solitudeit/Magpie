# Magpie for Android 官方網站

零建置、純靜態（HTML + CSS + 原生 JavaScript）的產品官網，可直接部署到 GitHub Pages。全站為繁體中文（`zh-Hant-TW`）；主視覺為深色，首次開啟跟隨系統偏好，並可手動切換深／淺色（會記住選擇）。

## 目錄結構

```text
.
├── index.html                    # 單頁官網（9 大區塊）
├── assets/
│   ├── css/
│   │   ├── tokens.css            # 深／淺主題設計變數
│   │   └── main.css              # 版面、元件、響應式、動效
│   ├── js/
│   │   ├── config.js             # 站點設定（版本、APK、GitHub 連結）
│   │   ├── main.js               # 主題、手機模擬器、接入切換、QR、複製等
│   │   └── vendor/qrcode.js      # qrcode-generator（MIT，離線 SVG QR）
│   ├── brand-icons/              # 18 個官方品牌向量圖示（已從 App assets 同步）
│   ├── data/release.json         # 版本資料（可由腳本自動同步）
│   ├── favicon.svg
│   └── og-cover.png              # 1200×630 社群分享圖
├── scripts/sync-release.mjs      # GitHub Releases → release.json 同步腳本
├── .github/workflows/sync-release.yml
├── .nojekyll                     # GitHub Pages：停用 Jekyll
└── .gitignore
```

## 本地預覽

在專案根目錄執行：

```bash
python3 -m http.server 8080
```

開啟 <http://localhost:8080>。不要直接用 `file://` 開，因為 `release.json` 的 `fetch` 在部分瀏覽器會被 CORS 擋下；網站仍可運作，但會使用靜態預設值。

## 部署到 GitHub Pages

1. 建立一個公開倉庫，例如 `magpie-android-website`。
2. 把本目錄推上去（`Screenshot_*.jpg`、`releases/` 已在 `.gitignore` 排除）。
3. 在倉庫中把 `assets/js/config.js` 與 `index.html` 內的 `YOUR-GITHUB-USERNAME`、`magpie-android-website` 換成實際帳號與倉庫名（含 `og:url`、`og:image`、`twitter:image`）。
4. 到本倉庫 **Releases → Draft a new release**，建立版本標籤（例如 `v0.7.3`）並把 APK 上傳為附件（單檔上限 2 GB）。Release 說明請帶上 64 位 SHA-256，或另外上傳 `.sha256` 附件；否則同步腳本可能取不到校驗值，官網會隱藏下載按鈕。
5. 倉庫 **Settings → Pages → Build and deployment → Source** 選 `Deploy from a branch`，分支選 `main`、目錄選 `/(root)`。
6. 等待約 1–2 分鐘，網址為 `https://<你的帳號>.github.io/<倉庫名>/`。
7. 開啟 **Actions → Sync release data → Run workflow**，讓 `assets/data/release.json` 取得版本資訊與 APK 附件直連網址。

官網與 APK 都放在同一個公開倉庫即可，不需要公開 App 原始碼，也不需要伺服器、FRP 或 ICP 備案。

### 自訂網域（可選）

- 在 Pages 設定填入網域，並在倉庫根目錄新增 `CNAME` 檔（內容只有網域，例如 `magpie.example.com`）。
- DNS：子網域用 `CNAME` 指向 `<帳號>.github.io`；根網域使用 GitHub Pages 的四個 A 記錄 `185.199.108.153`、`185.199.109.153`、`185.199.110.153`、`185.199.111.153`。若使用 Cloudflare DNS，先保持「DNS only」，等 GitHub 完成網域驗證與證書簽發。
- Pages 設定開啟 **Enforce HTTPS**，並把 `og:url` 及 `og:image` 改成實際絕對網址。

## 修改站點設定

編輯 `assets/js/config.js`：

| 欄位 | 說明 |
| --- | --- |
| `version` | 目前版本，例如 `v0.7.3` |
| `size` | APK 大小文字，例如 `~101.3 MB` |
| `apkUrl` | APK 下載網址；預設指向倉庫 Releases，同步後會改成 APK 附件的直連網址 |
| `sha256` | APK 的 SHA-256；可用同步腳本自動算 |
| `repoUrl` / `releasesUrl` / `issuesUrl` | 官網倉庫、Releases、Issues 連結 |
| `upstreamUrl` / `licenseUrl` | 上游 `yetone/magpie` 與授權連結 |
| `lanHost` | 快速接入範例的區網位址，例如 `192.168.1.24:3425` |
| `localHost` | 本機回環位址，預設 `127.0.0.1:3425` |
| `demoKey` | 接入範例顯示的示範金鑰，請勿填真實金鑰 |

下載按鈕、QR Code、SHA-256、版本文字都會讀取這份設定或 `assets/data/release.json`。

## 同步版本資訊

### 手動執行

```bash
GITHUB_REPO=owner/repo \
GITHUB_TOKEN=ghp_xxx \
node scripts/sync-release.mjs
```

- `GITHUB_REPO`：放置 Release 的 GitHub 倉庫（`owner/repo`）。
- `GITHUB_TOKEN`：可選；避免 API 限流，讀取私有倉庫時需要。
- `APK_URL`：可選的外部鏡像網址；不填時優先使用 Release 的 `.apk` 附件，再退回現有 `release.json` / `config.js`。
- `--download`：下載 APK 到 `releases/` 並計算 SHA-256 與大小（約 100 MB，CI 會較慢）。
- `--latest-only`：只同步最新版本。
- `--offline`：不呼叫 GitHub API。

腳本會寫入 `assets/data/release.json`。若 API 失敗且已有檔案，會保留舊資料並正常結束，避免官網出現空的下載按鈕。

### GitHub Actions 自動同步

`.github/workflows/sync-release.yml` 支援 Release 發布、手動觸發與每日排程。預設會同步**當前倉庫**的 Releases，不需要額外設定。若 Release 放在另一個公開倉庫，才需要在 **Settings → Secrets and variables → Actions → Variables** 新增：

- `MAGPIE_REPO`：例如 `owner/magpie-android`（Release 所在倉庫；可省略，預設當前倉庫）
- `MAGPIE_APK_URL`：可選的外部下載鏡像網址

若 Release 放在**私有倉庫**，`GITHUB_TOKEN` 預設讀不到，需要改用有讀取權限的 PAT，並修改 workflow 的 `GITHUB_TOKEN` 來源。

## 注意事項

- **原始截圖含敏感資訊**（內網 IP、API Key 尾碼、帳號名稱），請勿提交或貼到公開頁面；`.gitignore` 已排除 `Screenshot_*.jpg`。
- `assets/brand-icons/` 已從 App 的 `app/src/main/assets/brand-icons/` 同步 18 個官方品牌 SVG 圖示；單色圖示（OpenAI / Cursor / Grok / Kimi / Trae）會透過 `.mono-icon` 在深色底自動反轉顯示。第三方商標與圖示歸原權利人所有。
- APK 走 GitHub Releases，不進版本庫；GitHub Pages 只託管靜態官網。新版本若沒有提供 SHA-256，官網會隱藏下載按鈕，補上後再跑一次同步即可。
- GitHub Pages 與 GitHub Releases 在中國大陸偶爾會較慢或間歇無法開啟；可先上線，之後再用 `MAGPIE_APK_URL` / `APK_URL` 指向物件儲存或自建鏡像，官網也可另行鏡像到 Cloudflare Pages 等靜態託管。
- 若要在 Discord / Telegram / X 分享，確認 `og:image` 指向已部署的 `assets/og-cover.png` 絕對網址。
