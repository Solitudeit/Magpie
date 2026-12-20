#!/usr/bin/env node
/**
 * 同步 GitHub Releases 與 APK 校驗資訊，寫入 assets/data/release.json。
 *
 * 用法：
 *   GITHUB_REPO=owner/repo GITHUB_TOKEN=ghp_xxx APK_URL=https://mirror.example/app.apk \
 *     node scripts/sync-release.mjs
 *
 * 選項：
 *   --repo owner/repo   覆蓋 GITHUB_REPO
 *   --apk-url URL       覆蓋 APK_URL（可選的外部鏡像網址）
 *   --download          下載 APK 到 releases/ 並計算 SHA-256 與大小（約 100 MB）
 *   --latest-only       只同步最新一個 Release
 *   --offline           不呼叫 GitHub API，沿用現有 release.json
 *
 * 若 GitHub API 失敗且已有 release.json，會保留舊資料並以 0 結束，
 * 避免官網出現空的／壞掉的下載按鈕。
 */

import { createHash } from 'node:crypto';
import { createWriteStream } from 'node:fs';
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const OUT_FILE = path.join(ROOT, 'assets', 'data', 'release.json');
const CONFIG_FILE = path.join(ROOT, 'assets', 'js', 'config.js');
const DOWNLOAD_DIR = path.join(ROOT, 'releases');

const argv = process.argv.slice(2);
const hasFlag = (name) => argv.includes(name);
const getArg = (name) => {
  const index = argv.indexOf(name);
  return index >= 0 ? argv[index + 1] : undefined;
};

const repo = getArg('--repo') || process.env.GITHUB_REPO || '';
const token = process.env.GITHUB_TOKEN || '';
const apkOverride = getArg('--apk-url') || process.env.APK_URL || '';
const offline = hasFlag('--offline') || !repo || repo.startsWith('YOUR-');
const download = hasFlag('--download') || process.env.DOWNLOAD_APK === '1';
const latestOnly = hasFlag('--latest-only');

async function readJson(file) {
  try {
    return JSON.parse(await readFile(file, 'utf8'));
  } catch (error) {
    return null;
  }
}

function formatSize(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) return null;
  const mb = bytes / 1048576;
  return mb >= 10 ? `~${Math.round(mb)} MB` : `~${mb.toFixed(1)} MB`;
}

function stripMarkdown(text) {
  return String(text || '')
    .replace(/\[([^\]]+)\]\([^)]+\)/g, '$1')
    .replace(/[`*_>#]/g, '')
    .replace(/\s+/g, ' ')
    .trim();
}

function extractChangelog(body) {
  if (!body) return '';
  const items = String(body)
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => /^[-*]\s+/.test(line))
    .map((line) => stripMarkdown(line.replace(/^[-*]\s+/, '')))
    .filter(Boolean);

  if (items.length) return items.join(' · ');
  return stripMarkdown(body).slice(0, 300);
}

/**
 * Release 說明可同時放入「繁體中文」與「简体中文」兩個小標題區段：
 *
 *   ### 繁體中文
 *   - ...
 *
 *   ### 简体中文
 *   - ...
 *
 * 沒有雙語小標題時，沿用單一 notes；簡體欄位會保留同版本既有內容。
 */
function splitLanguageSections(body) {
  if (!body) return null;
  const text = String(body);
  const heading = /^#{2,4}\s*(繁體中文|繁体中文|正體中文|简体中文|簡體中文)\s*$/gm;
  const matches = Array.from(text.matchAll(heading));
  if (matches.length < 2) return null;

  const sections = {};
  matches.forEach((match, index) => {
    const start = (match.index || 0) + match[0].length;
    const end = index + 1 < matches.length ? matches[index + 1].index : text.length;
    const key = /繁|正/.test(match[1]) ? 'hant' : 'hans';
    const notes = extractChangelog(text.slice(start, end));
    if (notes && !sections[key]) sections[key] = notes;
  });

  return sections.hant && sections.hans ? sections : null;
}

function extractSha(text) {
  if (!text) return null;
  const value = String(text);
  const labelled = value.match(
    /(?:sha[- ]?256|checksum|校驗碼|雜湊)[^\n]*?([a-fA-F0-9]{64})/i
  );
  if (labelled) return labelled[1].toLowerCase();
  const plain = value.match(/\b([a-fA-F0-9]{64})\b/);
  return plain ? plain[1].toLowerCase() : null;
}

async function fetchJson(url) {
  const response = await fetch(url, {
    headers: {
      Accept: 'application/vnd.github+json',
      'User-Agent': 'magpie-website-release-sync',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    }
  });
  if (!response.ok) {
    throw new Error(`GitHub API ${response.status} ${response.statusText}`);
  }
  return response.json();
}

async function fetchText(url) {
  const response = await fetch(url, {
    headers: { 'User-Agent': 'magpie-website-release-sync' }
  });
  if (!response.ok) throw new Error(`下載附件失敗 ${response.status}`);
  return response.text();
}

async function fetchGitHubReleases() {
  const perPage = 10;
  const list = await fetchJson(
    `https://api.github.com/repos/${repo}/releases?per_page=${perPage}`
  );

  if (!Array.isArray(list) || list.length === 0) {
    throw new Error('沒有可用的 GitHub Release');
  }

  const published = list
    .filter((release) => !release.draft)
    .map((release) => ({
      version: release.tag_name || release.name || '',
      date: (release.published_at || '').slice(0, 10),
      page: release.html_url || '',
      body: release.body || '',
      notes: extractChangelog(release.body),
      apkAsset: (release.assets || []).find((asset) => /\.apk$/i.test(asset.name)),
      shaAsset: (release.assets || []).find((asset) => /\.sha256$/i.test(asset.name))
    }));

  if (published.length === 0) {
    throw new Error('沒有可用的非草稿 GitHub Release');
  }
  return latestOnly ? published.slice(0, 1) : published;
}

async function resolveSha(release) {
  let sha = extractSha(release.body);
  if (sha) return sha;

  if (release.shaAsset) {
    try {
      sha = extractSha(await fetchText(release.shaAsset.browser_download_url));
    } catch (error) {
      console.warn(`讀取 .sha256 附件失敗：${error.message}`);
    }
  }
  return sha || null;
}

async function downloadAndHash(url) {
  const response = await fetch(url, {
    redirect: 'follow',
    headers: { 'User-Agent': 'magpie-website-release-sync' }
  });
  if (!response.ok || !response.body) {
    throw new Error(`下載 APK 失敗 ${response.status} ${response.statusText}`);
  }

  await mkdir(DOWNLOAD_DIR, { recursive: true });
  const filename = path.basename(new URL(url).pathname) || 'magpie-android.apk';
  const destination = path.join(DOWNLOAD_DIR, filename);

  const hash = createHash('sha256');
  let bytes = 0;
  const stream = Readable.fromWeb(response.body);
  stream.on('data', (chunk) => {
    hash.update(chunk);
    bytes += chunk.length;
  });

  await pipeline(stream, createWriteStream(destination));
  return { sha256: hash.digest('hex'), bytes, destination };
}

async function readConfigApkUrl() {
  try {
    const text = await readFile(CONFIG_FILE, 'utf8');
    const match = text.match(/apkUrl:\s*["']([^"']+)["']/);
    return match ? match[1] : '';
  } catch (error) {
    return '';
  }
}

async function main() {
  const existing = (await readJson(OUT_FILE)) || {};
  let releases = Array.isArray(existing.releases) ? existing.releases : [];
  let latest = existing;

  if (!offline) {
    console.log(`查詢 GitHub Releases：${repo}`);
    const githubReleases = await fetchGitHubReleases();
    const existingByVersion = new Map(
      (Array.isArray(existing.releases) ? existing.releases : [])
        .map((release) => [release.version, release])
    );
    releases = githubReleases.map((release) => {
      const sections = splitLanguageSections(release.body);
      const previous = existingByVersion.get(release.version) || {};
      return {
        version: release.version,
        date: release.date,
        notes: (sections && sections.hant) || release.notes,
        notesSimplified: (sections && sections.hans) || previous.notesSimplified || '',
        page: release.page
      };
    });
    // GitHub 上只保留最新一個 Release（見 scripts/publish-release.mjs 的單一 Release 政策），
    // 因此把既有但已不在 GitHub 上的歷史版本接在後面，避免官網的版本紀錄被清空。
    const syncedVersions = new Set(releases.map((release) => release.version));
    const history = (Array.isArray(existing.releases) ? existing.releases : []).filter(
      (release) => release && release.version && !syncedVersions.has(release.version)
    );
    if (history.length) {
      releases = releases.concat(history);
    }
    latest = githubReleases[0];

    if (latest.apkAsset) {
      latest.apkSizeBytes = latest.apkAsset.size;
      latest.apkUrl = latest.apkAsset.browser_download_url;
    }
    latest.sha256 = await resolveSha(latest);
  } else {
    console.log('未設定 GITHUB_REPO 或使用 --offline，沿用現有 release.json 的版本資料。');
    if (!download && !apkOverride) {
      console.log('未指定 --download 或 --apk-url，不重寫 release.json。');
      return;
    }
  }

  if (releases.length === 0) {
    throw new Error('沒有版本資料；請先建立 assets/data/release.json 或設定 GITHUB_REPO');
  }

  const version = latest.version || existing.version || releases[0].version;
  let apkUrl =
    apkOverride ||
    latest.apkUrl ||
    existing.apkUrl ||
    (await readConfigApkUrl());

  if (!apkUrl) {
    throw new Error('找不到 APK 下載網址；請設定 APK_URL 或 assets/js/config.js 的 apkUrl');
  }

  let sha256 =
    latest.sha256 ||
    (existing.version === version ? existing.sha256 : '') ||
    '';
  let size =
    formatSize(latest.apkSizeBytes) ||
    existing.size ||
    '';

  if (download) {
    console.log(`下載 APK 並計算 SHA-256：${apkUrl}`);
    const result = await downloadAndHash(apkUrl);
    sha256 = result.sha256;
    size = formatSize(result.bytes) || size;
    console.log(`已下載到 ${path.relative(ROOT, result.destination)}（${result.bytes} bytes）`);
  }

  if (!sha256) {
    console.warn('警告：沒有取得 SHA-256；官網會保留空白或舊值，請用 --download 重新計算。');
  }

  const output = {
    version,
    size,
    apkUrl,
    sha256,
    generatedAt: new Date().toISOString(),
    releases
  };

  await writeFile(OUT_FILE, `${JSON.stringify(output, null, 2)}\n`, 'utf8');
  console.log(`已更新 ${path.relative(ROOT, OUT_FILE)}：${version} / ${size || '大小未知'}`);
}

main().catch(async (error) => {
  console.error(`同步失敗：${error.message}`);

  const fallback = await readJson(OUT_FILE);
  if (fallback) {
    console.error('已保留現有 assets/data/release.json，官網不會出現空下載按鈕。');
    process.exitCode = 0;
  } else {
    console.error('找不到可回退的 release.json，請先手動建立。');
    process.exitCode = 1;
  }
});
