const {test} = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const {spawnSync} = require('node:child_process');

const root = path.resolve(__dirname, '..');
const good = {
  version: 'v1.2.3',
  apkUrl: 'https://download.example.org/app.apk',
  sha256: 'f1'.repeat(32)
};

async function syncFixture(args, {fixture = '', initial = null, copySite = false} = {}) {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'magpie-sync-test-'));
  try {
    await fs.mkdir(path.join(dir, 'scripts'), {recursive: true});
    await fs.mkdir(path.join(dir, 'assets/data'), {recursive: true});
    const out = path.join(dir, 'assets/data/release.json');
    await fs.writeFile(
      out,
      JSON.stringify(initial || {...good, releases: [{version: good.version}]})
    );
    await fs.copyFile(
      path.join(root, 'scripts/sync-release.mjs'),
      path.join(dir, 'scripts/sync-release.mjs')
    );
    if (copySite) {
      await fs.mkdir(path.join(dir, 'assets/js'), {recursive: true});
      await fs.mkdir(path.join(dir, 'zh-CN'), {recursive: true});
      await fs.copyFile(
        path.join(root, 'assets/js/config.js'),
        path.join(dir, 'assets/js/config.js')
      );
      await fs.copyFile(path.join(root, 'index.html'), path.join(dir, 'index.html'));
      await fs.copyFile(
        path.join(root, 'zh-CN/index.html'),
        path.join(dir, 'zh-CN/index.html')
      );
    }
    await fs.writeFile(path.join(dir, 'fixture.mjs'), fixture);
    const result = spawnSync(
      process.execPath,
      ['--import', './fixture.mjs', 'scripts/sync-release.mjs', ...args],
      {cwd: dir, encoding: 'utf8', env: {}}
    );
    const data = JSON.parse(await fs.readFile(out, 'utf8'));
    const site = copySite
      ? {
          config: await fs.readFile(path.join(dir, 'assets/js/config.js'), 'utf8'),
          tw: await fs.readFile(path.join(dir, 'index.html'), 'utf8'),
          cn: await fs.readFile(path.join(dir, 'zh-CN/index.html'), 'utf8')
        }
      : null;
    let downloadedFiles = [];
    try {
      downloadedFiles = await fs.readdir(path.join(dir, 'releases'));
    } catch {
      downloadedFiles = [];
    }
    return {data, result, site, downloadedFiles};
  } finally {
    await fs.rm(dir, {recursive: true, force: true});
  }
}

const githubFixture = `globalThis.fetch=async url=>String(url).startsWith('https://api.github.com/')?Response.json([{
  tag_name:'v2.0.0',
  body:'Other file: '+ '85'.repeat(32),
  assets:[{
    name:'new.apk',
    digest:'sha256:'+'cd'.repeat(32),
    browser_download_url:'https://github.com/demo/app/releases/download/v2.0.0/new.apk',
    size:1024
  }]
}]):new Response('different file');`;

test('offline URL override cannot inherit a different file digest', async () => {
  const {data, result} = await syncFixture([
    '--offline',
    '--apk-url',
    'https://cdn.example.org/other.apk'
  ]);
  assert.equal(data.apkUrl, good.apkUrl);
  assert.equal(data.sha256, good.sha256);
  assert.notEqual(result.status, 0);
});

test('prefer digest of the APK to unrelated release text and preserve mirrors', async () => {
  const mirrors = [{name: 'mirror-a', prefix: 'https://mirror-a.example/'}];
  const {data, result} = await syncFixture(['--repo', 'demo/app'], {
    fixture: githubFixture,
    initial: {...good, mirrors, releases: [{version: good.version}]}
  });
  assert.equal(result.status, 0, result.stderr);
  assert.equal(data.version, 'v2.0.0');
  assert.equal(data.sha256, 'cd'.repeat(32));
  assert.deepEqual(data.mirrors, mirrors);
});

test('a mirror mismatch preserves the previous release and removes bad download', async () => {
  const {data, result, downloadedFiles} = await syncFixture(
    ['--repo', 'demo/app', '--apk-url', 'https://cdn.example.org/new.apk', '--download'],
    {fixture: githubFixture}
  );
  assert.notEqual(result.status, 0);
  assert.equal(data.version, good.version);
  assert.equal(downloadedFiles.length, 0);
});

test('matching mirror download with --apply-site updates config.js and both HTML pages', async () => {
  const payload = 'matching-apk-payload-bytes';
  const expectedSha = crypto.createHash('sha256').update(payload).digest('hex');
  const matchFixture = `globalThis.fetch=async url=>String(url).startsWith('https://api.github.com/')?Response.json([{
    tag_name:'v2.1.0',
    body:'- Feature A',
    assets:[{
      name:'Magpie_v2.1.0.apk',
      digest:'sha256:${expectedSha}',
      browser_download_url:'https://github.com/demo/app/releases/download/v2.1.0/Magpie_v2.1.0.apk',
      size:${payload.length}
    }]
  }]):new Response(${JSON.stringify(payload)});`;

  const {data, result, site} = await syncFixture(
    [
      '--repo',
      'demo/app',
      '--apk-url',
      'https://cdn.example.org/Magpie_v2.1.0.apk',
      '--download',
      '--apply-site'
    ],
    {fixture: matchFixture, copySite: true}
  );
  assert.equal(result.status, 0, result.stderr);
  assert.equal(data.version, 'v2.1.0');
  assert.equal(data.sha256, expectedSha);
  assert.match(site.config, /version:\s*"v2\.1\.0"/);
  assert.match(site.config, /apkUrl:\s*"https:\/\/cdn\.example\.org\/Magpie_v2\.1\.0\.apk"/);
  assert.match(site.config, new RegExp(`sha256:\\s*"${expectedSha}"`));
  for (const [label, html] of [['index.html', site.tw], ['zh-CN/index.html', site.cn]]) {
    assert.match(html, /"softwareVersion":\s*"2\.1\.0"/, `${label} JSON-LD`);
    assert.match(html, /data-version>v2\.1\.0<\/span>/, `${label} data-version`);
    assert.match(html, new RegExp(`data-sha>${expectedSha}<\\/code>`), `${label} data-sha`);
    assert.match(
      html,
      /data-apk-link href="https:\/\/cdn\.example\.org\/Magpie_v2\.1\.0\.apk"/,
      `${label} data-apk-link`
    );
  }
});

test('--offline --apply-site syncs existing release.json into config.js and both HTML pages', async () => {
  const {result, site} = await syncFixture(['--offline', '--apply-site'], {
    initial: {...good, size: '~99 MB', releases: [{version: good.version}]},
    copySite: true
  });
  assert.equal(result.status, 0, result.stderr);
  assert.match(site.config, /version:\s*"v1\.2\.3"/);
  assert.match(site.config, /size:\s*"~99 MB"/);
  assert.match(site.tw, /"softwareVersion":\s*"1\.2\.3"/);
  assert.match(site.cn, /"softwareVersion":\s*"1\.2\.3"/);
});

async function publishFixture(args, {failUpload = false, sameTag = false} = {}) {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'magpie-pub-test-'));
  try {
    await fs.mkdir(path.join(dir, 'scripts'), {recursive: true});
    await fs.copyFile(
      path.join(root, 'scripts/publish-release.mjs'),
      path.join(dir, 'scripts/publish-release.mjs')
    );
    const apkFile = path.join(dir, 'Magpie_v0.8.0.apk');
    await fs.writeFile(apkFile, 'fake-apk-binary-data');
    const logFile = path.join(dir, 'calls.json');
    const mockScript = `
import fs from 'node:fs';
const calls = [];
const save = () => fs.writeFileSync(${JSON.stringify(logFile)}, JSON.stringify(calls));
globalThis.fetch = async (url, opts = {}) => {
  const method = opts.method || 'GET';
  const u = String(url);
  const body = typeof opts.body === 'string' ? JSON.parse(opts.body) : null;
  calls.push({ method, url: u, draft: body?.draft, tag_name: body?.tag_name });
  save();
  if (method === 'GET' && u.endsWith('/repos/demo/app')) return Response.json({ default_branch: 'main' });
  if (method === 'GET' && u.includes('/commits/main')) return Response.json({ sha: 'aaaaaaa1111111', commit: { tree: { sha: 'tree1' } } });
  if (method === 'GET' && u.includes('/git/ref/tags/')) return new Response('not found', { status: 404 });
  if (method === 'GET' && u.includes('/git/trees/tree1')) return Response.json({ truncated: false, tree: [{ type: 'blob', path: 'index.html' }] });
  if (method === 'GET' && u.includes('/releases?per_page=100')) {
    return Response.json([
      { id: 10, tag_name: ${sameTag ? "'v0.8.0'" : "'v0.7.5'"}, draft: false, assets: [] },
      { id: 9, tag_name: 'v0.7.4', draft: false, assets: [] },
      { id: 8, tag_name: 'v0.9.0-wip', draft: true, assets: [] }
    ]);
  }
  if (method === 'POST' && u.endsWith('/repos/demo/app/releases')) return Response.json({ id: 99, draft: true });
  if (method === 'POST' && u.includes('/releases/99/assets')) {
    if (${failUpload}) return new Response('boom', { status: 500 });
    const name = new URL(u).searchParams.get('name');
    return Response.json({
      id: 500,
      name,
      size: opts.body.length,
      browser_download_url: 'https://github.com/demo/app/releases/download/v0.8.0/' + name
    });
  }
  if (method === 'PATCH' && u.endsWith('/releases/99')) {
    return Response.json({
      id: 99,
      draft: false,
      assets: [{ name: 'Magpie_v0.8.0.apk', browser_download_url: 'https://github.com/demo/app/releases/download/v0.8.0/Magpie_v0.8.0.apk' }]
    });
  }
  if (method === 'POST' && u.endsWith('/git/refs')) return Response.json({ ref: 'refs/tags/v0.8.0' });
  if (method === 'DELETE') return new Response(null, { status: 204 });
  return new Response('unexpected ' + method + ' ' + u, { status: 500 });
};
`;
    await fs.writeFile(path.join(dir, 'fixture.mjs'), mockScript);
    const finalArgs = args.map((arg) => (arg === '__APK__' ? apkFile : arg));
    const result = spawnSync(
      process.execPath,
      ['--import', './fixture.mjs', 'scripts/publish-release.mjs', ...finalArgs],
      {cwd: dir, encoding: 'utf8', env: {GITHUB_REPO: 'demo/app', GITHUB_TOKEN: 'tok'}}
    );
    let calls = [];
    try {
      calls = JSON.parse(await fs.readFile(logFile, 'utf8'));
    } catch {
      calls = [];
    }
    return {result, calls};
  } finally {
    await fs.rm(dir, {recursive: true, force: true});
  }
}

test('publish-release --dry-run runs remote guard without mutating GitHub', async () => {
  const {result, calls} = await publishFixture([
    '--apk',
    '__APK__',
    '--version',
    'v0.8.0',
    '--dry-run'
  ]);
  assert.equal(result.status, 0, result.stderr);
  assert.equal(calls.filter((c) => c.method !== 'GET').length, 0);
});

test('publish-release uses Draft-first atomic order and never deletes existing drafts', async () => {
  const {result, calls} = await publishFixture([
    '--apk',
    '__APK__',
    '--version',
    'v0.8.0',
    '--notes-zh-hant',
    '更新 A',
    '--notes-zh-hans',
    '更新 A'
  ]);
  assert.equal(result.status, 0, result.stderr);
  const mut = calls.filter((c) => c.method !== 'GET');
  assert.equal(mut[0].method, 'POST');
  assert.equal(mut[0].draft, true);
  assert.ok(mut[1].url.includes('/releases/99/assets?name=Magpie_v0.8.0.apk'));
  assert.ok(mut[2].url.includes('/releases/99/assets?name=Magpie_v0.8.0.apk.sha256'));
  assert.equal(mut[3].method, 'PATCH');
  assert.equal(mut[3].draft, false);
  assert.ok(mut.some((c) => c.method === 'DELETE' && c.url.endsWith('/releases/10')));
  assert.ok(mut.some((c) => c.method === 'DELETE' && c.url.endsWith('/releases/9')));
  assert.ok(!mut.some((c) => c.method === 'DELETE' && c.url.endsWith('/releases/8')));
});

test('publish-release same-tag republish uploads assets before deleting old release', async () => {
  const {result, calls} = await publishFixture(
    ['--apk', '__APK__', '--version', 'v0.8.0'],
    {sameTag: true}
  );
  assert.equal(result.status, 0, result.stderr);
  const mut = calls.filter((c) => c.method !== 'GET');
  const uploadIdx = mut.findIndex((c) =>
    c.url.includes('/releases/99/assets?name=Magpie_v0.8.0.apk.sha256')
  );
  const delSameIdx = mut.findIndex(
    (c) => c.method === 'DELETE' && c.url.endsWith('/releases/10')
  );
  const patchIdx = mut.findIndex(
    (c) => c.method === 'PATCH' && c.url.endsWith('/releases/99')
  );
  assert.ok(uploadIdx >= 0 && delSameIdx > uploadIdx && patchIdx > delSameIdx);
});

test('publish-release upload failure cleans up created draft and keeps live release', async () => {
  const {result, calls} = await publishFixture(
    ['--apk', '__APK__', '--version', 'v0.8.0'],
    {failUpload: true}
  );
  assert.notEqual(result.status, 0);
  const mut = calls.filter((c) => c.method !== 'GET');
  assert.ok(mut.some((c) => c.method === 'DELETE' && c.url.endsWith('/releases/99')));
  assert.ok(!mut.some((c) => c.method === 'DELETE' && c.url.endsWith('/releases/10')));
});

test('publish-release --prune-only removes older published releases while ignoring drafts', async () => {
  const {result, calls} = await publishFixture(['--prune-only']);
  assert.equal(result.status, 0, result.stderr);
  const del = calls.filter((c) => c.method === 'DELETE');
  assert.ok(del.some((c) => c.url.endsWith('/releases/9')));
  assert.ok(!del.some((c) => c.url.endsWith('/releases/10')));
  assert.ok(!del.some((c) => c.url.endsWith('/releases/8')));
});
