# Magpie for Android — Official Website (`gh-pages`)

Zero-build static product website (HTML + CSS + vanilla JS) hosted on the `gh-pages` branch of [`Solitudeit/Magpie`](https://github.com/Solitudeit/Magpie) and deployed via GitHub Pages to **https://magpie.zlfrp.top/**.

> Looking for the Android application source code? Switch to the [`main`](https://github.com/Solitudeit/Magpie/tree/main) branch (licensed under **GNU GPL-3.0**).

## Structure

```text
.
├── index.html                    # Traditional Chinese (zh-Hant-TW) landing page
├── zh-CN/index.html              # Mainland Simplified Chinese (zh-Hans-CN) landing page
├── assets/
│   ├── css/
│   │   ├── tokens.css            # Mochi iOS 26.5 / 27 Liquid Glass dark & light tokens
│   │   └── main.css              # Layout, interactive phone preview, responsive rules
│   ├── js/
│   │   ├── config.js             # Static fallback config (version, APK URL, SHA-256, mirrors)
│   │   ├── main.js               # Theme toggle, live Releases sync, simulator, QR, copy helpers
│   │   └── vendor/qrcode.js      # Offline SVG QR generator (MIT)
│   ├── brand-icons/              # 18 schematic brand vector icons
│   ├── data/release.json         # Release manifest (also consumed by the Android update checker)
│   ├── favicon.svg
│   ├── og-cover.png              # Social preview image (zh-Hant)
│   └── og-cover-zh-cn.png        # Social preview image (zh-Hans)
├── scripts/
│   ├── publish-release.mjs       # Draft-first atomic single-Release publisher
│   └── sync-release.mjs          # Syncs GitHub Releases into release.json, config.js & HTML
├── tests/                        # Consistency, release-script, and Playwright E2E tests
├── CNAME                         # Custom domain: magpie.zlfrp.top
└── .nojekyll
```

## Local Preview & Verification

```bash
# Serve locally (avoid file:// due to fetch CORS)
python3 -m http.server 8080

# Run consistency and release-script unit tests
node --test tests/consistency.test.cjs tests/scripts.test.cjs
```

## Automated Release Sync

The workflow on the default branch (`.github/workflows/sync-release.yml` on `main`) runs on every published GitHub Release (and daily via cron), checks out `gh-pages`, executes `node scripts/sync-release.mjs --apply-site`, and commits updated release metadata back to `gh-pages`.

## License

Licensed under the **GNU General Public License v3.0** ([`LICENSE`](./LICENSE)).
