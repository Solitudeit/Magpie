const {test, before, after} = require('node:test');
const assert = require('node:assert/strict');
const {chromium} = require('playwright');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const good = {
  version: 'v1.2.3',
  apkUrl: 'https://download.example.org/app.apk',
  sha256: 'f1'.repeat(32)
};

let browser;
before(async () => {
  browser = await chromium.launch();
});
after(async () => {
  await browser.close();
});

async function load(
  t,
  release,
  {
    width = 390,
    routePath = '/',
    configOverride = null,
    githubReleases = null,
    localStorageInit = null
  } = {}
) {
  const page = await browser.newPage({
    viewport: {width, height: 844},
    reducedMotion: 'reduce'
  });
  if (localStorageInit) {
    await page.addInitScript((entries) => {
      for (const [k, v] of Object.entries(entries)) {
        localStorage.setItem(k, typeof v === 'string' ? v : JSON.stringify(v));
      }
    }, localStorageInit);
  }
  const errors = [];
  page.on('pageerror', (e) => errors.push(e.message));
  page.on('console', (m) => {
    if (m.type() === 'error') errors.push(m.text());
  });
  t.after(async () => {
    await page.close();
    assert.deepEqual(errors, []);
  });
  await page.route('**/*', async (route) => {
    const url = new URL(route.request().url());
    if (url.origin === 'https://api.github.com') {
      return route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(githubReleases || [])
      });
    }
    if (url.origin !== 'https://site.test') return route.abort();
    if (url.pathname === '/assets/data/release.json') {
      if (release === null) return route.fulfill({json: {}});
      return route.fulfill({json: release});
    }
    if (url.pathname === '/assets/js/config.js') {
      const cfg = configOverride || {...good, version: 'v1.0.0', sha256: 'ab'.repeat(32)};
      return route.fulfill({
        contentType: 'application/javascript',
        body: `window.MAGPIE_SITE_CONFIG=${JSON.stringify(cfg)}`
      });
    }
    const relPath =
      url.pathname === '/'
        ? 'index.html'
        : url.pathname.endsWith('/')
          ? `${url.pathname}index.html`
          : url.pathname;
    return route.fulfill({path: path.join(root, relPath)});
  });
  await page.goto(`https://site.test${routePath}`, {waitUntil: 'networkidle'});
  return page;
}

const unconfigured = {
  version: 'v1.0.0',
  apkUrl: 'https://YOUR-GITHUB-USERNAME.github.io/app.apk',
  sha256: ''
};
for (const [name, data, configOverride] of [
  ['unconfigured demo', null, unconfigured],
  ['HTTP', {...good, apkUrl: 'http://download.example.org/app.apk'}, null],
  ['placeholder', {...good, apkUrl: 'https://YOUR-GITHUB-USERNAME.github.io/app.apk'}, null],
  ['missing URL', {...good, apkUrl: ''}, null]
]) {
  test(`${name} offers no APK, QR or hash copy`, async (t) => {
    const page = await load(t, data, {configOverride});
    assert.equal(
      await page.locator('[data-apk-link][href], #qrCode svg, .hash-copy:visible').count(),
      0
    );
  });
}

for (const [lang, routePath] of [
  ['zh-Hant', '/'],
  ['zh-CN', '/zh-CN/']
]) {
  test(`missing digest on ${lang} keeps download and QR, hides hash block and shows warning note`, async (t) => {
    const page = await load(t, {...good, sha256: ''}, {routePath});
    assert.equal(await page.locator('#download [data-apk-link]').getAttribute('href'), good.apkUrl);
    assert.ok(await page.locator('#download [data-apk-link]').isVisible());
    assert.ok(await page.locator('#qrCode svg').isVisible());
    assert.equal(await page.locator('.hash-block:visible, .hash-copy:visible').count(), 0);
    const note = page.locator('[data-sha-missing]');
    assert.ok(await note.isVisible());
    const expectedLabel = await page.locator('html').getAttribute('data-sha-missing-label');
    assert.equal((await note.innerText()).trim(), expectedLabel);
  });
}

test('complete release displays matching download, QR, digest and JSON-LD version', async (t) => {
  const page = await load(t, good);
  assert.equal(await page.locator('#download [data-apk-link]').getAttribute('href'), good.apkUrl);
  assert.equal(await page.locator('[data-sha]').innerText(), good.sha256);
  assert.ok(await page.locator('#qrCode svg').isVisible());
  assert.equal(await page.locator('[data-sha-missing]:visible').count(), 0);
  const jsonLd = JSON.parse(await page.locator('script[type="application/ld+json"]').textContent());
  assert.equal(jsonLd.softwareVersion, '1.2.3');
});

test('client examples toggle cleanly between LAN default and loopback', async (t) => {
  const page = await load(t, good);
  assert.match(await page.locator('#connectCode').innerText(), /192\.168\./);
  assert.match(await page.locator('#codeLabel').innerText(), /區網共用/);
  await page.locator('[data-host="local"]').click();
  assert.match(await page.locator('#connectCode').innerText(), /127\.0\.0\.1/);
  assert.match(await page.locator('#codeLabel').innerText(), /本機回環/);
  await page.locator('[data-host="lan"]').click();
  assert.match(await page.locator('#connectCode').innerText(), /192\.168\./);
});

test('live GitHub sync prefers APK asset digest, merges history, and updates JSON-LD', async (t) => {
  const assetSha = 'cd'.repeat(32);
  const page = await load(
    t,
    {
      ...good,
      releases: [{version: 'v1.2.3', notes: 'Static v1.2.3'}]
    },
    {
      configOverride: {
        ...good,
        repoUrl: 'https://github.com/demo/app'
      },
      githubReleases: [
        {
          tag_name: 'v1.4.0',
          published_at: '2026-12-21T00:00:00Z',
          body: 'Other file: ' + '85'.repeat(32) + '\n- Live v1.4.0 note',
          assets: [
            {
              name: 'Magpie_v1.4.0.apk',
              digest: `sha256:${assetSha}`,
              browser_download_url: 'https://github.com/demo/app/releases/download/v1.4.0/Magpie_v1.4.0.apk',
              size: 105 * 1048576
            }
          ]
        },
        {
          tag_name: 'v1.3.0',
          published_at: '2026-12-20T00:00:00Z',
          body: '- Live history v1.3.0',
          assets: []
        }
      ]
    }
  );
  assert.equal(await page.locator('#download .dl-version').innerText(), 'v1.4.0');
  assert.equal(await page.locator('[data-sha]').innerText(), assetSha);
  const jsonLd = JSON.parse(await page.locator('script[type="application/ld+json"]').textContent());
  assert.equal(jsonLd.softwareVersion, '1.4.0');
  const versions = await page.locator('.release-list .release-ver .mono').allInnerTexts();
  assert.deepEqual(versions, ['v1.4.0', 'v1.3.0', 'v1.2.3']);
});

test('older cached or prerelease live data never downgrades newer static release.json', async (t) => {
  const page = await load(
    t,
    {...good, version: 'v1.2.3'},
    {
      configOverride: {
        ...good,
        repoUrl: 'https://github.com/demo/app'
      },
      localStorageInit: {
        'magpie-live-release': {
          at: Date.now(),
          data: {
            version: 'v1.1.0',
            apkUrl: 'https://download.example.org/old.apk',
            sha256: 'aa'.repeat(32)
          }
        }
      },
      githubReleases: [
        {
          tag_name: 'v1.2.3-beta.1',
          published_at: '2026-12-20T00:00:00Z',
          body: '- Prerelease',
          assets: [
            {
              name: 'Magpie_v1.2.3-beta.1.apk',
              digest: 'sha256:' + 'bb'.repeat(32),
              browser_download_url: 'https://github.com/demo/app/releases/download/v1.2.3-beta.1/app.apk',
              size: 100 * 1048576
            }
          ]
        }
      ]
    }
  );
  assert.equal(await page.locator('#download .dl-version').innerText(), 'v1.2.3');
  assert.equal(await page.locator('[data-sha]').innerText(), good.sha256);
});

test('optional mirrors in release.json override config downloadMirrors', async (t) => {
  const page = await load(
    t,
    {
      ...good,
      mirrors: [{name: 'custom-mirror.test', prefix: 'https://custom-mirror.test/'}]
    },
    {
      configOverride: {
        ...good,
        downloadMirrors: [{name: 'old-mirror.test', prefix: 'https://old-mirror.test/'}]
      }
    }
  );
  const chips = await page.locator('#download [data-mirror-list] .mirror-chip').allInnerTexts();
  assert.deepEqual(chips, ['custom-mirror.test']);
  const href = await page.locator('#download [data-mirror-list] .mirror-chip').first().getAttribute('href');
  assert.equal(href, `https://custom-mirror.test/${good.apkUrl}`);
});
