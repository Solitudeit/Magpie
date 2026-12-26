/* 網站設定：Magpie for Android（Solitudeit/Magpie） */
window.MAGPIE_SITE_CONFIG = {
  version: "v0.8.0",
  size: "~120 MB",

  /* APK 下載：建議掛在官網倉庫的 GitHub Releases，同步腳本會自動填入附件直連 */
  apkUrl: "https://github.com/Solitudeit/Magpie/releases/download/v0.8.0/Magpie_v0.8.0-debug.apk",
  sha256: "9a8017df5d774ab182dcd918130b750e649dbf8536b3aa4184416b674e62e467",

  /* 下載加速鏡像：實際網址 = 前綴 + 上面的 apkUrl。某站失效時直接刪掉該行即可 */
  downloadMirrors: [
    { name: "gh.wglee.org", prefix: "https://gh.wglee.org/" },
    { name: "wget.la", prefix: "https://wget.la/" },
    { name: "gh-proxy.com", prefix: "https://gh-proxy.com/" },
    { name: "ghproxy.net", prefix: "https://ghproxy.net/" }
  ],

  /* 官網靜態倉庫（GitHub Pages） */
  repoUrl: "https://github.com/Solitudeit/Magpie",
  releasesUrl: "https://github.com/Solitudeit/Magpie/releases",
  issuesUrl: "https://github.com/Solitudeit/Magpie/issues",

  /* 上游開源專案 */
  upstreamUrl: "https://github.com/yetone/magpie",
  licenseUrl: "https://github.com/yetone/magpie/blob/main/LICENSE",

  /* 快速接入範例：區網 IP 請填手機在 Wi-Fi 中的實際位址 */
  lanHost: "192.168.1.24:3425",
  localHost: "127.0.0.1:3425",
  demoKey: "mgp_live_xxxxxxxxxxxx"
};
