const {test, before, after} = require('node:test');
const assert = require('node:assert/strict');
const {chromium} = require('playwright');
const fs = require('node:fs/promises');
const path = require('node:path');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const good = {version:'v1.2.3', apkUrl:'https://download.example.org/app.apk', sha256:'f1'.repeat(32)};
let browser;
before(async () => {browser = await chromium.launch()});
after(async () => {await browser.close()});

async function load(t, release, width=390) {
  const page = await browser.newPage({viewport:{width,height:844}, reducedMotion:'reduce'});
  const errors=[];
  page.on('pageerror', e=>errors.push(e.message));
  page.on('console', m=>{if(m.type()==='error') errors.push(m.text())});
  t.after(async()=>{await page.close(); assert.deepEqual(errors,[])});
  await page.route('**/*', async route=>{
    const url = new URL(route.request().url());
    if(url.origin!=='https://site.test') return route.abort();
    if(release && url.pathname==='/assets/data/release.json') return route.fulfill({json:release});
    if(release && url.pathname==='/assets/js/config.js') return route.fulfill({contentType:'application/javascript',body:`window.MAGPIE_SITE_CONFIG=${JSON.stringify({...good,version:'v1.0.0',sha256:'ab'.repeat(32)})}`});
    return route.fulfill({path:path.join(root,url.pathname==='/'?'index.html':url.pathname)});
  });
  await page.goto('https://site.test/',{waitUntil:'networkidle'});
  return page;
}

for (const [name,data] of [['unconfigured demo',null],['missing digest',{...good,sha256:''}],['HTTP',{...good,apkUrl:'http://download.example.org/app.apk'}],['placeholder',{...good,apkUrl:'https://YOUR-GITHUB-USERNAME.github.io/app.apk'}],['missing URL',{...good,apkUrl:''}]]) {
  test(`${name} offers no APK, QR or hash copy`, async t=>{
    const page=await load(t,data);
    assert.equal(await page.locator('[data-apk-link][href], #qrCode svg, .hash-copy:visible').count(),0);
  });
}
test('complete release displays matching download, QR and digest', async t=>{
  const page=await load(t,good);
  assert.equal(await page.locator('#download [data-apk-link]').getAttribute('href'),good.apkUrl);
  assert.equal(await page.locator('[data-sha]').innerText(),good.sha256);
  assert.ok(await page.locator('#qrCode svg').isVisible());
});
test('client examples start on loopback and LAN warning tracks selection',async t=>{
  const page=await load(t);
  assert.match(await page.locator('#connectCode').innerText(),/127\.0\.0\.1/);
  await page.locator('[data-host="lan"]').click();
  assert.match(await page.locator('#connectCode').innerText(),/192\.168\./);
  assert.match(await page.locator('#connect').innerText(),/HTTP.*未加密/);
  await page.locator('[data-host="local"]').click();
  assert.doesNotMatch(await page.locator('#connect').innerText(),/HTTP.*未加密/);
});
async function syncFixture(args, fixture = '') {
  const dir=await fs.mkdtemp(path.join(require('node:os').tmpdir(),'magpie-test-'));
  await fs.mkdir(path.join(dir,'scripts'));
  await fs.mkdir(path.join(dir,'assets/data'),{recursive:true});
  const out=path.join(dir,'assets/data/release.json');
  await fs.writeFile(out,JSON.stringify({...good,releases:[{version:good.version}]}));
  await fs.copyFile(path.join(root,'scripts/sync-release.mjs'),path.join(dir,'scripts/sync-release.mjs'));
  await fs.writeFile(path.join(dir,'fixture.mjs'),fixture);
  const result=spawnSync(process.execPath,['--import','./fixture.mjs','scripts/sync-release.mjs',...args],{cwd:dir,encoding:'utf8',env:{}});
  const data=JSON.parse(await fs.readFile(out));
  return {data,result};
}
test('offline URL override cannot inherit a different file digest',async()=>{
  const {data,result}=await syncFixture(['--offline','--apk-url','https://cdn.example.org/other.apk']);
  assert.equal(data.apkUrl,good.apkUrl);
  assert.notEqual(result.status,0);
});
const github = `globalThis.fetch=async url=>String(url).startsWith('https://api.github.com/')?Response.json([{
  tag_name:'v2.0.0',body:'Other file: '+ '85'.repeat(32),assets:[{name:'new.apk',digest:'sha256:'+'cd'.repeat(32),browser_download_url:'https://github.com/demo/app/releases/download/v2.0.0/new.apk',size:1024}]
}]):new Response('different file');`;
test('prefer digest of the APK to unrelated release text',async()=>{
  const {data,result}=await syncFixture(['--repo','demo/app'],github);
  assert.equal(result.status,0,result.stderr);
  assert.equal(data.version,'v2.0.0');
  assert.equal(data.sha256,'cd'.repeat(32));
});
test('a mirror mismatch preserves the previous release',async()=>{
  const {data,result}=await syncFixture(['--repo','demo/app','--apk-url','https://cdn.example.org/new.apk','--download'],github);
  assert.notEqual(result.status,0);
  assert.equal(data.version,good.version);
});
