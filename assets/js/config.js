/* 網站設定：Magpie for Android（Solitudeit/Magpie） */
window.MAGPIE_SITE_CONFIG = {
  version: "v0.9.1",
  size: "~129 MB",

  /* APK 下載：託管於開源倉庫 GitHub Releases，同步腳本會自動填入附件直連 */
  apkUrl: "https://github.com/Solitudeit/Magpie/releases/download/v0.9.1/Magpie_v0.9.1-debug.apk",
  sha256: "3d5459e065c630065d9e1b853eb711dfbb3f189c21d07d22e95261e92867e15c",

  /* 下載加速鏡像：實際網址 = 前綴 + 上面的 apkUrl。某站失效時直接刪掉該行即可 */
  downloadMirrors: [
    { name: "gh.wglee.org", prefix: "https://gh.wglee.org/" },
    { name: "wget.la", prefix: "https://wget.la/" },
    { name: "gh-proxy.com", prefix: "https://gh-proxy.com/" },
    { name: "ghproxy.net", prefix: "https://ghproxy.net/" }
  ],

  /* 全面開源倉庫（GPL-3.0，官網託管於 gh-pages 分支） */
  repoUrl: "https://github.com/Solitudeit/Magpie",
  releasesUrl: "https://github.com/Solitudeit/Magpie/releases",
  issuesUrl: "https://github.com/Solitudeit/Magpie/issues",

  /* 上游開源專案與授權 */
  upstreamUrl: "https://github.com/yetone/magpie",
  licenseUrl: "https://github.com/Solitudeit/Magpie/blob/main/LICENSE",

  /* 快速接入範例：區網 IP 請填手機在 Wi-Fi 中的實際位址 */
  lanHost: "192.168.1.24:3425",
  localHost: "127.0.0.1:3425",
  demoKey: "mgp_live_xxxxxxxxxxxx"
};
