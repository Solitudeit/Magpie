#!/usr/bin/env node
/**
 * 覆蓋式發佈（單一 Release 政策，Draft-first 原子切換）。
 *
 * 官網倉庫在 GitHub 上**只保留一個已發佈 Release**：每次拿到新 APK，
 * 先建立 Draft Release 並上傳 APK 與 .sha256 附件，驗證附件大小與雜湊無誤後，
 * 再把 Draft 轉為正式發佈（穩定觸發 release.published workflow），最後才刪除舊 Release 與舊 tag。
 * 若上傳或驗證中途失敗，會自動清除剛建立的 Draft，線上舊版完全不受影響。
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
 *                         （不動 Draft；不需要 --apk / --version）
 *   --dry-run             只印出將執行的動作，不做任何寫入
 *
 * 發佈完成後會自動觸發 Sync release data workflow；如需在本機立即同步官網，可執行：
 *   GITHUB_REPO=Solitudeit/Magpie node scripts/sync-release.mjs --apply-site
 * 以同步 assets/data/release.json、assets/js/config.js、index.html 與 zh-CN/index.html。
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

function parseAssetDigest(digest) {
  if (!digest) return null;
  const match = String(digest).trim().match(/^(?:sha256:)?([a-fA-F0-9]{64})$/i);
  return match ? match[1].toLowerCase() : null;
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

async function resolveTagCommitSha(tagObject) {
  if (!tagObject || !tagObject.sha) return null;
  if (tagObject.type === 'tag') {
    const annotated = await must('GET', `/repos/${repo}/git/tags/${tagObject.sha}`);
    if (annotated && annotated.object && annotated.object.sha) {
      return annotated.object.sha;
    }
  }
  return tagObject.sha;
}

async function guardRemoteDocs() {
  const repoInfo = await must('GET', `/repos/${repo}`);
  const branch = repoInfo.default_branch || 'main';
  const targets = [];

  const head = await must('GET', `/repos/${repo}/commits/${encodeURIComponent(branch)}`);
  targets.push({ label: `${branch}@${head.sha.slice(0, 7)}`, tree: head.commit.tree.sha });

  const tagRef = await api('GET', `/repos/${repo}/git/ref/tags/${encodeURIComponent(version)}`);
  if (tagRef.ok && tagRef.json && tagRef.json.object) {
    const commitSha = await resolveTagCommitSha(tagRef.json.object);
    if (commitSha) {
      const tagCommit = await must('GET', `/repos/${repo}/commits/${commitSha}`);
      targets.push({ label: `tag ${version}@${tagCommit.sha.slice(0, 7)}`, tree: tagCommit.commit.tree.sha });
    }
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

  return { defaultBranch: branch, headSha: head.sha };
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
    throw new Error(`${method} ${url} → ${result.status} ${result.text.slice(0, 300)}`);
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
    throw new Error(`刪除 tag ${tag} 失敗：${result.status} ${result.text.slice(0, 200)}`);
  }
}

async function deleteRelease(release) {
  if (!release || !release.id) return;
  const result = await api('DELETE', `/repos/${repo}/releases/${release.id}`);
  if (!result.ok && result.status !== 404) {
    throw new Error(`刪除 Release ${release.tag_name || release.id} 失敗：${result.status} ${result.text.slice(0, 200)}`);
  }
}

async function cleanupDraft(draftId) {
  if (!draftId) return;
  try {
    const result = await api('DELETE', `/repos/${repo}/releases/${draftId}`);
    if (result.ok || result.status === 404) {
      console.error(`  已自動清除失敗的 Draft Release（id ${draftId}），線上舊版不受影響。`);
    } else {
      console.error(`  注意：自動清除 Draft（id ${draftId}）失敗（${result.status}），請手動刪除。`);
    }
  } catch (cleanupError) {
    console.error(`  注意：自動清除 Draft（id ${draftId}）發生錯誤：${cleanupError.message}`);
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
  if (!response.ok) {
    throw new Error(`上傳 ${name} 失敗：${response.status} ${text.slice(0, 300)}`);
  }
  return JSON.parse(text);
}

function verifyUploadedAsset(asset, expectedName, expectedSize, expectedSha) {
  if (!asset || typeof asset !== 'object') {
    throw new Error(`附件 ${expectedName} 上傳回應無效`);
  }
  if (asset.state && asset.state !== 'uploaded') {
    throw new Error(`附件 ${expectedName} 上傳狀態異常（${asset.state}）`);
  }
  if (typeof asset.size === 'number' && asset.size !== expectedSize) {
    throw new Error(`附件 ${expectedName} 大小不符（遠端 ${asset.size} bytes，本機 ${expectedSize} bytes）`);
  }
  if (expectedSha) {
    const remoteSha = parseAssetDigest(asset.digest);
    if (remoteSha && remoteSha !== expectedSha) {
      throw new Error(`附件 ${expectedName} SHA-256 不符（遠端 ${remoteSha}，本機 ${expectedSha}）`);
    }
  }
}

async function main() {
  if (pruneOnly) {
    const list = await must('GET', `/repos/${repo}/releases?per_page=100`);
    const all = Array.isArray(list) ? list : [];
    const published = all.filter((release) => release && !release.draft);
    const drafts = all.filter((release) => release && release.draft);
    const keep = published[0] || null;
    const others = published.slice(1);
    console.log(`現有已發佈 Release：${published.map((r) => r.tag_name).join('、') || '（無）'}`);
    if (drafts.length) {
      console.log(`略過 ${drafts.length} 個 Draft Release（不會刪除草稿）。`);
    }
    if (!others.length) {
      console.log('已經只有一個已發佈 Release，無需處理。');
      return;
    }
    if (dryRun) {
      console.log(`（--dry-run）將刪除：${others.map((r) => r.tag_name).join('、')}`);
      return;
    }
    for (const old of others) {
      console.log(`刪除舊 Release：${old.tag_name}（id ${old.id}）`);
      await deleteRelease(old);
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
  const shaBuffer = Buffer.from(`${sha}  ${assetName}\n`, 'utf8');

  console.log(`APK：${apkPath}`);
  console.log(`版本：${version}　檔名：${assetName}`);
  console.log(`大小：${buffer.length} bytes（~${Math.round(sizeMb)} MB）`);
  console.log(`SHA-256：${sha}`);
  if (dryRun) console.log('（--dry-run：不會做任何寫入）');
  console.log('');

  const { defaultBranch, headSha } = await guardRemoteDocs();

  const list = await must('GET', `/repos/${repo}/releases?per_page=100`);
  const all = Array.isArray(list) ? list : [];
  const published = all.filter((release) => release && !release.draft);
  const drafts = all.filter((release) => release && release.draft);
  const sameTagRelease = published.find((release) => release.tag_name === version) || null;
  const oldPublished = published.filter((release) => !sameTagRelease || release.id !== sameTagRelease.id);

  console.log(`現有已發佈 Release：${published.map((r) => r.tag_name).join('、') || '（無）'}`);
  if (drafts.length) {
    console.log(`現有 Draft Release：${drafts.length} 個（不主動刪除既有的草稿）`);
  }

  if (sameTagRelease && keepHistory) {
    throw new Error(`已存在同名已發佈 Release（${version}），無法同時使用 --keep-history`);
  }

  if (dryRun) {
    console.log('');
    console.log(`1) 建立 Draft Release：tag ${version} → ${defaultBranch}@${headSha.slice(0, 7)}`);
    console.log(`2) 上傳附件至 Draft 並驗證大小／雜湊：${assetName}、${assetName}.sha256`);
    if (sameTagRelease) {
      console.log(`3) 釋放同名舊 Release：${sameTagRelease.tag_name}（id ${sameTagRelease.id}）`);
      console.log(`4) 將 Draft 轉為正式發佈（觸發 release.published）`);
    } else {
      console.log(`3) 將 Draft 轉為正式發佈（觸發 release.published）`);
    }
    if (oldPublished.length) {
      if (keepHistory) {
        console.log(`--keep-history：保留其餘 ${oldPublished.length} 個舊 Release`);
      } else {
        console.log(`清理舊已發佈 Release 與舊 tag：${oldPublished.map((r) => r.tag_name).join('、')}`);
      }
    }
    console.log('');
    console.log(`Release body：\n${body}`);
    return;
  }

  // 1) 建立 Draft Release（不公開、不觸發 release 事件）
  console.log(`建立 Draft Release（tag ${version} → ${defaultBranch}@${headSha.slice(0, 7)}）…`);
  const draft = await must('POST', `/repos/${repo}/releases`, {
    tag_name: version,
    target_commitish: headSha,
    name: title,
    body,
    draft: true,
    prerelease: false
  });
  const draftId = draft.id;
  let switchedToPublished = false;
  let apkAsset = null;

  try {
    // 2) 上傳新附件到 Draft 並驗證大小與 digest
    console.log(`上傳 ${assetName}（~${Math.round(sizeMb)} MB）至 Draft…`);
    apkAsset = await uploadAsset(
      draftId,
      assetName,
      buffer,
      'application/vnd.android.package-archive'
    );
    verifyUploadedAsset(apkAsset, assetName, buffer.length, sha);

    const shaAsset = await uploadAsset(
      draftId,
      `${assetName}.sha256`,
      shaBuffer,
      'text/plain'
    );
    const shaFileDigest = createHash('sha256').update(shaBuffer).digest('hex');
    verifyUploadedAsset(shaAsset, `${assetName}.sha256`, shaBuffer.length, shaFileDigest);
    console.log('附件上傳與校驗通過 ✓');

    // 3) 若重發完全相同 tag，在附件都已就緒後才釋放舊同名 Release，將空窗縮到最低
    if (sameTagRelease) {
      console.log(`移除同名舊 Release：${sameTagRelease.tag_name}（id ${sameTagRelease.id}）`);
      await deleteRelease(sameTagRelease);
    }

    // 4) 將 Draft 轉為正式發佈（GitHub 會自動建立 tag 並觸發 release.published）
    console.log(`正式發佈 ${version}（draft: false）…`);
    const publishedRelease = await must('PATCH', `/repos/${repo}/releases/${draftId}`, {
      tag_name: version,
      target_commitish: headSha,
      name: title,
      body,
      draft: false,
      prerelease: false,
      make_latest: 'true'
    });
    switchedToPublished = true;

    // 5) 確認新 tag 存在；PATCH 通常會自動建立，沒有就手動補指向已檢查的 headSha
    const ref = await api('GET', `/repos/${repo}/git/ref/tags/${encodeURIComponent(version)}`);
    if (!ref.ok) {
      await must('POST', `/repos/${repo}/git/refs`, {
        ref: `refs/tags/${version}`,
        sha: headSha
      });
      console.log(`  已補建 tag：${version} → ${headSha.slice(0, 7)}`);
    }

    const publishedApkAsset =
      (publishedRelease && Array.isArray(publishedRelease.assets)
        ? publishedRelease.assets.find((asset) => asset.name === assetName)
        : null) || apkAsset;

    // 6) 最後再刪除舊已發佈 Release 與舊 tag（零空窗）
    if (oldPublished.length) {
      if (keepHistory) {
        console.log(`--keep-history：保留其餘 ${oldPublished.length} 個舊 Release`);
      } else {
        for (const old of oldPublished) {
          console.log(`刪除舊 Release：${old.tag_name}（id ${old.id}）`);
          await deleteRelease(old);
          if (old.tag_name && old.tag_name !== version) {
            await deleteTag(old.tag_name);
          }
        }
      }
    }

    const downloadUrl =
      (publishedApkAsset && publishedApkAsset.browser_download_url) ||
      `https://github.com/${repo}/releases/download/${version}/${assetName}`;
    console.log('');
    console.log('✅ 已透過 Draft-first 原子切換發佈完成');
    console.log(`版本：${version}`);
    console.log(`下載：${downloadUrl}`);
    console.log(`SHA-256：${sha}`);
    console.log(`大小：~${Math.round(sizeMb)} MB`);
    console.log('');
    console.log('GitHub Actions 將自動同步官網；如需本機立即同步：');
    console.log(
      `  GITHUB_REPO=${repo} node scripts/sync-release.mjs --apply-site`
    );
    console.log('（同步 assets/data/release.json、assets/js/config.js、index.html 與 zh-CN/index.html）');
  } catch (error) {
    if (!switchedToPublished) {
      await cleanupDraft(draftId);
    }
    throw error;
  }
}

main().catch((error) => fail(error.message));
