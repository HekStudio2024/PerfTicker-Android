#!/usr/bin/env node
/**
 * 发布正式版：更新版本号 → 重建 → 推送 → 发 Release → 上传 APK
 *
 * 为什么用 Node 而不是 PowerShell：
 *   PowerShell 传中文到 Invoke-RestMethod 时会被按本地代码页(GBK)编码，
 *   导致 Release 说明里的中文全变成 ???。Node 全程 UTF-8，不会有这个问题。
 *
 * 用法：
 *   $env:GH_TOKEN = "ghp_xxx"
 *   node release.mjs <versionName> <versionCode>
 *   例：node release.mjs 1.7.0 10700
 */
import { execSync } from 'node:child_process';
import { readFileSync, writeFileSync, existsSync } from 'node:fs';
import { basename } from 'node:path';

const OWNER = process.env.PT_OWNER || 'HekStudio2024';
const REPO = process.env.PT_REPO || 'PerfTicker-Android';
const TOKEN = process.env.GH_TOKEN;

const [versionName, versionCodeStr] = process.argv.slice(2);
if (!TOKEN || !versionName || !versionCodeStr) {
  console.error('用法：node release.mjs <versionName> <versionCode>');
  process.exit(1);
}
const versionCode = Number(versionCodeStr);

const H = {
  Authorization: `Bearer ${TOKEN}`,
  Accept: 'application/vnd.github+json',
  'User-Agent': 'PerfTicker-Release',
};

async function api(method, url, body, extraHeaders = {}) {
  const opts = { method, headers: { ...H } };
  if (body !== undefined) {
    if (Buffer.isBuffer(body)) {
      opts.body = body;
      Object.assign(opts.headers, extraHeaders);
    } else {
      opts.body = JSON.stringify(body);
      opts.headers['Content-Type'] = 'application/json; charset=utf-8';
    }
  }
  const res = await fetch(url, opts);
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${url} -> ${res.status} ${text.slice(0, 300)}`);
  return text ? JSON.parse(text) : {};
}

// ---------- 1. 更新版本号 ----------
console.log(`[1/5] 设置版本号 ${versionName} (${versionCode}) ...`);
const gradlePath = 'app/build.gradle.kts';
let gradle = readFileSync(gradlePath, 'utf8');
gradle = gradle.replace(/versionCode\s*=\s*\d+/, `versionCode = ${versionCode}`);
gradle = gradle.replace(/versionName\s*=\s*"[^"]*"/, `versionName = "${versionName}"`);
writeFileSync(gradlePath, gradle, 'utf8');
console.log('  build.gradle.kts 已更新');

// ---------- 2. 构建 ----------
console.log('[2/5] 构建 release APK ...');
// gradlew 在代理/自签证书环境下会失败，优先用本地已安装的 gradle
const localGradle = process.env.PT_GRADLE || 'C:\\Users\\Administrator\\AppData\\Local\\gradle-8.9\\bin\\gradle.bat';
const gradleCmd = existsSync(localGradle) ? `"${localGradle}"` : '.\\gradlew.bat';
console.log(`  使用: ${gradleCmd}`);
execSync(`${gradleCmd} assembleRelease --console=plain`, { stdio: 'inherit', env: process.env });
const apkPath = 'app/build/outputs/apk/release/app-release.apk';
if (!existsSync(apkPath)) throw new Error('APK 未生成');
console.log(`  APK: ${apkPath}`);

// ---------- 3. 提交并推送 ----------
console.log('[3/5] 提交并推送 ...');
const tag = `v${versionName}`;
try {
  execSync('git add -A', { stdio: 'inherit' });
  execSync(`git -c user.name=PerfTicker -c user.email=perfticker@local commit -m "release ${versionName}"`, { stdio: 'inherit' });
} catch {
  console.log('  没有需要提交的改动');
}
const authedUrl = `https://x-access-token:${TOKEN}@github.com/${OWNER}/${REPO}.git`;
const cleanUrl = `https://github.com/${OWNER}/${REPO}.git`;
try {
  execSync('git remote remove origin', { stdio: 'ignore' });
} catch {}
execSync(`git remote add origin "${authedUrl}"`);
try {
  execSync('git push -u origin main --force', { stdio: 'inherit' });
} finally {
  execSync(`git remote set-url origin "${cleanUrl}"`);
}
console.log('  推送完成');

// ---------- 4. 创建 Release ----------
console.log(`[4/5] 创建 Release ${tag} ...`);
const NOTES = process.env.PT_NOTES_FILE
  ? readFileSync(process.env.PT_NOTES_FILE, 'utf8')
  : `## PerfTicker ${versionName}\n\n见仓库提交记录。\n`;

let release;
try {
  release = await api('POST', `https://api.github.com/repos/${OWNER}/${REPO}/releases`, {
    tag_name: tag,
    name: `PerfTicker ${versionName}`,
    body: NOTES,
    draft: false,
    prerelease: false,
  });
  console.log(`  Release: ${release.html_url}`);
} catch (e) {
  if (String(e.message).includes('422')) {
    // 已存在同 tag，改为更新
    const existing = await api('GET', `https://api.github.com/repos/${OWNER}/${REPO}/releases/tags/${tag}`);
    release = await api('PATCH', `https://api.github.com/repos/${OWNER}/${REPO}/releases/${existing.id}`, {
      name: `PerfTicker ${versionName}`,
      body: NOTES,
      prerelease: false,
    });
    console.log(`  已存在，更新为正式版: ${release.html_url}`);
  } else {
    throw e;
  }
}

// ---------- 5. 上传 APK ----------
console.log('[5/5] 上传 APK ...');
const existingAssets = release.assets || [];
for (const a of existingAssets) {
  if (a.name.endsWith('.apk')) {
    await api('DELETE', `https://api.github.com/repos/${OWNER}/${REPO}/releases/assets/${a.id}`);
    console.log(`  删除旧 asset ${a.name}`);
  }
}
const apkName = `PerfTicker-Android-${versionName}.apk`;
const buf = readFileSync(apkPath);
const asset = await api(
  'POST',
  `https://uploads.github.com/repos/${OWNER}/${REPO}/releases/${release.id}/assets?name=${encodeURIComponent(apkName)}`,
  buf,
  { 'Content-Type': 'application/vnd.android.package-archive' }
);
console.log(`  上传完成: ${asset.name} (${(asset.size / 1024 / 1024).toFixed(2)} MB)`);

console.log('');
console.log('完成');
console.log(`仓库：https://github.com/${OWNER}/${REPO}`);
console.log(`Release：${release.html_url}`);
