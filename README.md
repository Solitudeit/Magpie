# Magpie for Android — Website (`gh-pages`)

Static website (plain HTML, CSS, and vanilla JS, no build step) served from the `gh-pages` branch of [`Solitudeit/Magpie`](https://github.com/Solitudeit/Magpie) at **https://magpie.zlfrp.top/**.

For the Android app source code (GPL-3.0), switch to [`main`](https://github.com/Solitudeit/Magpie/tree/main).

## Files

- `index.html` — Traditional Chinese (`zh-Hant-TW`) page
- `zh-CN/index.html` — Mainland Simplified Chinese (`zh-Hans-CN`) page
- `assets/css/tokens.css`, `assets/css/main.css` — Theme variables and layout/component styles
- `assets/js/config.js`, `assets/js/main.js` — Fallback release metadata, live GitHub Releases fetch, interactive phone preview, QR code, and copy helpers
- `assets/data/release.json` — Release manifest read by both the website and the Android app's update checker
- `scripts/sync-release.mjs`, `scripts/publish-release.mjs` — Release sync and single-Release publishing scripts
- `tests/` — Page consistency and script unit tests

## Local check

```bash
python3 -m http.server 8080
node --test tests/consistency.test.cjs tests/scripts.test.cjs
```

Use a local HTTP server rather than opening `index.html` via `file://`, otherwise browser CORS blocks fetching `assets/data/release.json`.

## Release sync

`.github/workflows/sync-release.yml` on `main` triggers when a GitHub Release is published (and once a day on schedule), checks out `gh-pages`, runs `node scripts/sync-release.mjs --apply-site`, and pushes updated release metadata back to `gh-pages`.

## License

GNU General Public License v3.0 ([`LICENSE`](./LICENSE)).
