const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.resolve(__dirname, '..');
const release = JSON.parse(fs.readFileSync(path.join(root, 'assets/data/release.json'), 'utf8'));

function loadSiteConfig() {
  const code = fs.readFileSync(path.join(root, 'assets/js/config.js'), 'utf8');
  const context = {window: {}};
  vm.runInNewContext(code, context);
  return context.window.MAGPIE_SITE_CONFIG;
}

function extractAll(html, regex) {
  return Array.from(html.matchAll(regex), (match) => match[1]);
}

function parsePageMeta(relPath) {
  const html = fs.readFileSync(path.join(root, relPath), 'utf8');
  const jsonLdMatch = html.match(/<script\s+type="application\/ld\+json">([\s\S]*?)<\/script>/i);
  assert.ok(jsonLdMatch, `${relPath} should contain JSON-LD`);
  const jsonLd = JSON.parse(jsonLdMatch[1]);
  const versions = extractAll(html, /<span\b[^>]*\bdata-version\b[^>]*>([^<]*)<\/span>/g);
  const sizes = extractAll(html, /<span\b[^>]*\bdata-size\b[^>]*>([^<]*)<\/span>/g);
  const shas = extractAll(html, /<code\b[^>]*\bdata-sha\b[^>]*>([^<]*)<\/code>/g);
  const ids = extractAll(html, /\bid="([^"]+)"/g);
  const apkLinks = Array.from(html.matchAll(/<a\b[^>]*\bdata-apk-link\b[^>]*>/g), (match) => {
    const hrefMatch = match[0].match(/\bhref="([^"]*)"/);
    return hrefMatch ? hrefMatch[1] : '';
  });
  return {html, jsonLd, versions, sizes, shas, ids, apkLinks};
}

test('release.json and config.js stay consistent', () => {
  assert.match(release.version, /^v\d+\.\d+\.\d+/);
  assert.match(release.apkUrl, /^https:\/\//);
  assert.doesNotMatch(release.apkUrl, /YOUR-/);
  assert.match(release.sha256, /^([a-f0-9]{64})?$/);
  assert.ok(Array.isArray(release.releases) && release.releases.length > 0);
  for (const item of release.releases) {
    assert.ok(item.version, 'release entry should have version');
    assert.ok(item.notes, `${item.version} should have Traditional notes`);
    assert.ok(item.notesSimplified, `${item.version} should have Simplified notes`);
  }

  const cfg = loadSiteConfig();
  assert.equal(cfg.version, release.version);
  assert.equal(cfg.size, release.size);
  assert.equal(cfg.apkUrl, release.apkUrl);
  assert.equal(cfg.sha256, release.sha256);
});

test('both HTML pages match release.json across version, size, SHA, links and JSON-LD', () => {
  const expectedSoftwareVersion = release.version.replace(/^v/i, '');
  const zhHant = parsePageMeta('index.html');
  const zhHans = parsePageMeta('zh-CN/index.html');

  for (const [relPath, page] of [['index.html', zhHant], ['zh-CN/index.html', zhHans]]) {
    assert.ok(page.versions.length >= 4, `${relPath} data-version count`);
    assert.ok(page.sizes.length >= 2, `${relPath} data-size count`);
    assert.ok(page.shas.length >= 1, `${relPath} data-sha count`);
    assert.ok(page.apkLinks.length >= 2, `${relPath} data-apk-link count`);

    for (const v of page.versions) assert.equal(v, release.version, `${relPath} version`);
    for (const s of page.sizes) assert.equal(s, release.size, `${relPath} size`);
    for (const h of page.shas) assert.equal(h, release.sha256, `${relPath} sha256`);
    for (const url of page.apkLinks) assert.equal(url, release.apkUrl, `${relPath} apkUrl`);
    assert.equal(page.jsonLd.softwareVersion, expectedSoftwareVersion, `${relPath} JSON-LD softwareVersion`);
    assert.match(page.html, /data-sha-missing-label="[^"]+"/, `${relPath} data-sha-missing-label`);
    assert.match(page.html, /data-sha-missing\b/, `${relPath} [data-sha-missing]`);
    assert.match(page.html, /class="sha-missing-note"/, `${relPath} .sha-missing-note`);
  }

  assert.equal(zhHant.jsonLd.softwareVersion, zhHans.jsonLd.softwareVersion);
  assert.deepEqual(zhHant.shas, zhHans.shas);
  assert.deepEqual(zhHant.versions, zhHans.versions);
  assert.deepEqual(zhHant.sizes, zhHans.sizes);
  assert.deepEqual(zhHant.apkLinks, zhHans.apkLinks);
});

test('bilingual HTML pages keep matching unique IDs and valid local asset paths', () => {
  const zhHant = parsePageMeta('index.html');
  const zhHans = parsePageMeta('zh-CN/index.html');

  for (const [relPath, page] of [['index.html', zhHant], ['zh-CN/index.html', zhHans]]) {
    const dupes = page.ids.filter((id, idx) => page.ids.indexOf(id) !== idx);
    assert.deepEqual(dupes, [], `${relPath} should have no duplicate IDs`);

    const baseDir = path.dirname(path.join(root, relPath));
    const refs = extractAll(page.html, /\b(?:src|href)="((?:\.\.\/)?assets\/[^"#?]+)"/g);
    assert.ok(refs.length > 0, `${relPath} should reference local assets`);
    for (const ref of refs) {
      const full = path.resolve(baseDir, ref);
      assert.ok(fs.existsSync(full), `${relPath} missing local asset: ${ref}`);
    }
  }

  const cnWithoutClientExamples = zhHans.ids.filter((id) => id !== 'clientExamples');
  assert.deepEqual(zhHant.ids, cnWithoutClientExamples);
});

test('no leftover standalone SHA checksum file or outdated index.zh-CN.html reference', () => {
  assert.equal(fs.existsSync(path.join(root, 'Magpie_0.7.3.apk.sha256')), false);
  for (const relPath of ['scripts/publish-release.mjs', 'scripts/sync-release.mjs']) {
    const text = fs.readFileSync(path.join(root, relPath), 'utf8');
    assert.doesNotMatch(text, /index\.zh-CN\.html/, `${relPath} should use zh-CN/index.html`);
  }
});
