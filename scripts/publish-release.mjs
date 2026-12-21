#!/usr/bin/env node
/**
 * 覆蓋式發佈（單一 Release 政策）。
 *
 * 官網倉庫在 GitHub 上**只保留一個 Release**：每次拿到新 APK，
 * 直接把現有那個 Release 改成最新版本（換 tag、換標題與說明、換掉 APK 與 .sha256 附件），
 * 其餘舊 Release 與舊 tag 一律刪除，不留版本迭代紀錄。
 *
 * 用法：
 *   GITHUB_REPO=Solitudeit/Magpie GITHUB_TOKEN=ghp_xxx \
 *   node scripts/publish-release.mjs \
 *     --apk /sdcard/Download/DSH-Go/Magpie_v0.7.5-debug.apk \
 *     --version v0.7.5 \
 *     --title "Magpie Android v0.7.5" \
 *     --notes-zh-hant "新增 X · 修正 Y" \
 *     --notes-zh-hans "新增 X · 修正 Y"
 *
 * 選項：
 *   --apk PATH            新版 APK 路徑（必填）
 *   --version vX.Y.Z      新版 tag（必填）
 *   --title TEXT          Release 標題（預設 Magpie Android <version>）
 *   --notes-zh-hant TEXT  繁體說明；可用換行或「·」分隔多條，會轉成條列
 *   --notes-zh-hans TEXT  簡體說明；同上
 *   --notes-file PATH     直接指定整份 Release body（會覆蓋上面兩個 notes 選項）
 *   --asset-name NAME     上傳後的檔名（預設取 APK 原始檔名）
 *   --repo owner/repo     覆蓋 GITHUB_REPO
 *   --token TOKEN         覆蓋 GITHUB_TOKEN
 *   --keep-history        保留其他舊 Release（預設刪除，只留一個）
 *   --prune-only          只把多餘的舊 Release 與舊 tag 刪掉，保留最新那一個不動
 *                         （不需要 --apk / --version）
 *   --dry-run             只印出將執行的動作，不做任何寫入
 *
 * 發佈完成後記得同步官網：
 *   assets/js/config.js（version / size / apkUrl / sha256）、
 *   assets/data/release.json、index.html 與 index.zh-CN.html 的版本與 SHA 文案。
 */

import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { readFileSync, statSync } from 'node:fs';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const argv = process.argv.slice(2);
const hasFlag = (name) => argv.includes(name);
const getArg = (name) => {
  const index = argv.indexOf(name);
  return index >= 0 ? argv[index + 1] : undefined;
};

const repo = getArg('--repo') || process.env.GITHUB_REPO || '';
const token = getArg('--token') || process.env.GITHUB_TOKEN || '';
const apkPath = getArg('--apk');
const version = getArg('--version');
const title = getArg('--title') || (version ? `Magpie Android ${version}` : '');
const notesHant = getArg('--notes-zh-hant') || '';
const notesHans = getArg('--notes-zh-hans') || '';
const notesFile = getArg('--notes-file');
const assetName = getArg('--asset-name') || (apkPath ? path.basename(apkPath) : '');
const dryRun = hasFlag('--dry-run');
const keepHistory = hasFlag('--keep-history');
const pruneOnly = hasFlag('--prune-only');

const API = 'https://api.github.com';
const UPLOAD = 'https://uploads.github.com';
const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const SELF_FILE = path.relative(REPO_ROOT, fileURLToPath(import.meta.url));

function fail(message) {
  console.error(`發佈失敗：${message}`);
  process.exit(1);
}

/* 發佈前護欄：內部開發文件不得進入公開倉庫。
 * 這類文件會跟著 tag 一起被打進 Release 自動產生的 Source code 壓縮包，
 * 也會被 GitHub Pages 直接發佈到官網，所以發佈前一律擋下。 */
const INTERNAL_DOC_PATTERNS = [
  /^docs\//i,
  /(^|\/)WEBSITE_DEV_SPEC\.md$/i,
  /(^|\/)RELEASE_RUNBOOK\.md$/i
];
const INTERNAL_DOC_MARKERS = ['WEBSITE_DEV_SPEC', 'RELEASE_RUNBOOK'];

function isInternalDoc(file) {
  return INTERNAL_DOC_PATTERNS.some((pattern) => pattern.test(file));
}

function guardLocalDocs() {
  let files;
  try {
    const run = (args) =>
      execFileSync('git', args, { cwd: REPO_ROOT, encoding: 'utf8', maxBuffer: 1 << 26 });
    files = [
      ...new Set([
        ...run(['ls-files']).split('\n'),
        ...run(['ls-tree', '-r', '--name-only', 'HEAD']).split('\n')
      ])
    ].filter(Boolean);
  } catch {
    console.log('（略過本機護欄：這個目錄不是 git 工作區）');
    return;
  }

  const tracked = files.filter(isInternalDoc);
  const marked = [];
  for (const file of files) {
    if (isInternalDoc(file) || file === SELF_FILE) continue; // 護欄本身會提到這些檔名
    try {
      const full = path.join(REPO_ROOT, file);
      const stat = statSync(full);
      if (!stat.isFile() || stat.size > 262144) continue;
      const text = readFileSync(full, 'utf8');
      if (text.includes('\u0000')) continue; // 二進位檔
      if (INTERNAL_DOC_MARKERS.some((marker) => text.includes(marker))) marked.push(file);
    } catch {
      /* 讀不到就跳過 */
    }
  }

  const hits = [...tracked, ...marked];
  if (hits.length) {
    fail(
      '偵測到內部開發文件仍在版本控制中，發佈中止：\n  ' +
        hits.join('\n  ') +
        '\n請先 git rm -r --cached docs，並確認 .gitattributes 含「docs/ export-ignore」。'
    );
  }
  console.log(`本機護欄：${files.length} 個追蹤檔案，沒有內部文件 ✓`);
}

async function guardRemoteDocs() {
  const repoInfo = await must('GET', `/repos/${repo}`);
  const branch = repoInfo.default_branch || 'main';
  const targets = [];

  const head = await must('GET', `/repos/${repo}/commits/${encodeURIComponent(branch)}`);
  targets.push({ label: `${branch}@${head.sha.slice(0, 7)}`, tree: head.commit.tree.sha });

  const tagRef = await api('GET', `/repos/${repo}/git/ref/tags/${encodeURIComponent(version)}`);
  if (tagRef.ok && tagRef.json && tagRef.json.object) {
    const tagCommit = await must('GET', `/repos/${repo}/commits/${tagRef.json.object.sha}`);
    targets.push({ label: `tag ${version}@${tagCommit.sha.slice(0, 7)}`, tree: tagCommit.commit.tree.sha });
  }

  for (const target of targets) {
    const tree = await must('GET', `/repos/${repo}/git/trees/${target.tree}?recursive=1`);
    if (tree.truncated) {
      console.log(`  注意：${target.label} 的檔案清單被截斷，護欄可能不完整`);
    }
    const hits = (tree.tree || []).filter((entry) => entry.type === 'blob' && isInternalDoc(entry.path));
    if (hits.length) {
      fail(
        `遠端 ${target.label} 仍含內部開發文件，發佈中止：\n  ` +
          hits.map((entry) => entry.path).join('\n  ') +
          '\n這些檔案會隨 Release 的 Source code 壓縮包外流，請先從遠端移除再發佈。'
      );
    }
    console.log(`遠端護欄：${target.label} 共 ${(tree.tree || []).length} 個項目，沒有內部文件 ✓`);
  }
}

if (!repo) fail('缺少 GITHUB_REPO 或 --repo');
if (!token) fail('缺少 GITHUB_TOKEN 或 --token');
if (!pruneOnly) {
  if (!apkPath) fail('缺少 --apk');
  if (!version) fail('缺少 --version');
}

function headers(extra = {}) {
  return {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'magpie-website-publish-release',
    Authorization: `Bearer ${token}`,
    'X-GitHub-Api-Version': '2022-11-28',
    ...extra
  };
}

async function api(method, url, body) {
  const response = await fetch(url.startsWith('http') ? url : `${API}${url}`, {
    method,
    headers: headers(body ? { 'Content-Type': 'application/json' } : {}),
    body: body ? JSON.stringify(body) : undefined
  });
  const text = await response.text();
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { status: response.status, ok: response.ok, json, text };
}

async function must(method, url, body) {
  const result = await api(method, url, body);
  if (!result.ok) {
    fail(`${method} ${url} → ${result.status} ${result.text.slice(0, 300)}`);
  }
  return result.json;
}

function toBullets(text) {
  const lines = String(text || '')
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean);
  if (!lines.length) return '';
  if (lines.some((line) => /^[-*]\s+/.test(line))) return lines.join('\n');
  const items = lines
    .flatMap((line) => line.split('·'))
    .map((item) => item.trim())
    .filter(Boolean);
  return items.map((item) => `- ${item}`).join('\n');
}

async function buildBody(sha) {
  let body = '';
  if (notesFile) {
    body = (await readFile(notesFile, 'utf8')).trim();
  } else {
    const parts = [];
    if (notesHant) parts.push(`### 繁體中文\n\n${toBullets(notesHant)}`);
    if (notesHans) parts.push(`### 简体中文\n\n${toBullets(notesHans)}`);
    body = parts.join('\n\n');
  }
  // SHA-256 放在條列之外：sync-release.mjs 會從 body 解析雜湊，
  // 但 extractChangelog 只收「- 」條列，所以不會混進官網的版本說明。
  return `${body}\n\nSHA-256: ${sha}\n`;
}

async function deleteTag(tag) {
  if (!tag) return;
  const result = await api('DELETE', `/repos/${repo}/git/refs/tags/${encodeURIComponent(tag)}`);
  if (result.ok) {
    console.log(`  已刪除舊 tag：${tag}`);
  } else if (result.status === 404 || result.status === 422) {
    console.log(`  舊 tag 不存在或不可刪除，略過：${tag}（${result.status}）`);
  } else {
    fail(`刪除 tag ${tag} 失敗：${result.status} ${result.text.slice(0, 200)}`);
  }
}

async function uploadAsset(releaseId, name, buffer, contentType) {
  const url = `${UPLOAD}/repos/${repo}/releases/${releaseId}/assets?name=${encodeURIComponent(name)}`;
  const response = await fetch(url, {
    method: 'POST',
    headers: headers({
      'Content-Type': contentType,
      'Content-Length': String(buffer.length)
    }),
    body: buffer
  });
  const text = await response.text();
  if (!response.ok) fail(`上傳 ${name} 失敗：${response.status} ${text.slice(0, 300)}`);
  return JSON.parse(text);
}

async function main() {
  if (pruneOnly) {
    const list = await must('GET', `/repos/${repo}/releases?per_page=100`);
    const published = (Array.isArray(list) ? list : []).filter((release) => !release.draft);
    const keep = published[0] || null;
    const others = published.slice(1);
    console.log(`現有 Release：${published.map((r) => r.tag_name).join('、') || '（無）'}`);
    if (!others.length) {
      console.log('已經只有一個 Release，無需處理。');
      return;
    }
    if (dryRun) {
      console.log(`（--dry-run）將刪除：${others.map((r) => r.tag_name).join('、')}`);
      return;
    }
    for (const old of others) {
      console.log(`刪除舊 Release：${old.tag_name}（id ${old.id}）`);
      const result = await api('DELETE', `/repos/${repo}/releases/${old.id}`);
      if (!result.ok && result.status !== 404) {
        fail(`刪除 Release ${old.tag_name} 失敗：${result.status} ${result.text.slice(0, 200)}`);
      }
      await deleteTag(old.tag_name);
    }
    console.log(`✅ 已收斂為單一 Release：${keep ? keep.tag_name : '（無）'}`);
    return;
  }

  guardLocalDocs();

  const buffer = await readFile(apkPath);
  const sha = createHash('sha256').update(buffer).digest('hex');
  const sizeMb = buffer.length / 1048576;
  const body = await buildBody(sha);

  console.log(`APK：${apkPath}`);
  console.log(`版本：${version}　檔名：${assetName}`);
  console.log(`大小：${buffer.length} bytes（~${Math.round(sizeMb)} MB）`);
  console.log(`SHA-256：${sha}`);
  if (dryRun) console.log('（--dry-run：不會做任何寫入）');
  console.log('');

  await guardRemoteDocs();

  const list = await must('GET', `/repos/${repo}/releases?per_page=100`);
  const published = (Array.isArray(list) ? list : []).filter((release) => !release.draft);
  const keep = published[0] || null;
  const others = published.slice(1);

  console.log(`現有 Release：${published.map((r) => r.tag_name).join('、') || '（無）'}`);

  // 1) 清掉多餘的舊 Release，只留最新那一個
  if (others.length) {
    if (keepHistory) {
      console.log(`--keep-history：保留其餘 ${others.length} 個舊 Release`);
    } else {
      for (const old of others) {
        console.log(`刪除舊 Release：${old.tag_name}（id ${old.id}）`);
        if (!dryRun) {
          const result = await api('DELETE', `/repos/${repo}/releases/${old.id}`);
          if (!result.ok && result.status !== 404) {
            fail(`刪除 Release ${old.tag_name} 失敗：${result.status} ${result.text.slice(0, 200)}`);
          }
          await deleteTag(old.tag_name);
        }
      }
    }
  }

  let releaseId;
  let oldTag = null;

  if (keep) {
    oldTag = keep.tag_name;
    releaseId = keep.id;
    console.log(`沿用既有 Release：id ${keep.id}（舊 tag ${oldTag}）`);

    // 2) 移除舊附件
    for (const asset of keep.assets || []) {
      console.log(`  刪除舊附件：${asset.name}`);
      if (!dryRun) {
        const result = await api('DELETE', `/repos/${repo}/releases/assets/${asset.id}`);
        if (!result.ok && result.status !== 404) {
          fail(`刪除附件 ${asset.name} 失敗：${result.status} ${result.text.slice(0, 200)}`);
        }
      }
    }

    // 3) 同一個 Release 改指向新版本
    if (!dryRun) {
      await must('PATCH', `/repos/${repo}/releases/${keep.id}`, {
        tag_name: version,
        name: title,
        body,
        draft: false,
        prerelease: false,
        make_latest: 'true'
      });
    }
  } else {
    console.log('沒有既有 Release，直接建立一個。');
    if (!dryRun) {
      const created = await must('POST', `/repos/${repo}/releases`, {
        tag_name: version,
        name: title,
        body,
        draft: false,
        prerelease: false,
        make_latest: 'true'
      });
      releaseId = created.id;
    }
  }

  if (dryRun) {
    console.log('');
    console.log(`將會上傳：${assetName}、${assetName}.sha256`);
    console.log(`Release body：\n${body}`);
    return;
  }

  // 4) 舊 tag 收尾（Release 已改指向新 tag，舊 tag 不留）
  if (oldTag && oldTag !== version) await deleteTag(oldTag);

  // 5) 確認新 tag 存在；PATCH 通常會自動建立，沒有就手動補
  const ref = await api('GET', `/repos/${repo}/git/ref/tags/${encodeURIComponent(version)}`);
  if (!ref.ok) {
    const repoInfo = await must('GET', `/repos/${repo}`);
    const branch = repoInfo.default_branch || 'main';
    const commit = await must('GET', `/repos/${repo}/commits/${encodeURIComponent(branch)}`);
    await must('POST', `/repos/${repo}/git/refs`, {
      ref: `refs/tags/${version}`,
      sha: commit.sha
    });
    console.log(`  已補建 tag：${version} → ${commit.sha.slice(0, 7)}`);
  }

  // 6) 上傳新附件
  console.log(`上傳 ${assetName}（${Math.round(sizeMb)} MB）…`);
  const apkAsset = await uploadAsset(releaseId, assetName, buffer, 'application/vnd.android.package-archive');
  const shaContent = `${sha}  ${assetName}\n`;
  await uploadAsset(
    releaseId,
    `${assetName}.sha256`,
    Buffer.from(shaContent, 'utf8'),
    'text/plain'
  );

  const downloadUrl = apkAsset.browser_download_url || `https://github.com/${repo}/releases/download/${version}/${assetName}`;
  console.log('');
  console.log('✅ 已覆蓋發佈完成');
  console.log(`版本：${version}`);
  console.log(`下載：${downloadUrl}`);
  console.log(`SHA-256：${sha}`);
  console.log(`大小：~${Math.round(sizeMb)} MB`);
  console.log('');
  console.log('接著同步官網：assets/js/config.js、assets/data/release.json、index.html 與 index.zh-CN.html。');
}

main().catch((error) => fail(error.message));
