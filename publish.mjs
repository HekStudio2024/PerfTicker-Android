#!/usr/bin/env node
/**
 * GitHub 一键发布：建仓库 → 推送 → 发 Release 上传 APK
 *
 * 用法：
 *   set GH_TOKEN=ghp_你的token        (Windows cmd)
 *   $env:GH_TOKEN = "ghp_你的token"   (PowerShell)
 *   node publish.mjs
 *
 * 完成后请立刻到 GitHub 吊销该 Token。
 */
import { execSync } from 'node:child_process';
import { readFileSync, existsSync } from 'node:fs';
import { basename } from 'node:path';

const OWNER = process.env.PT_OWNER || 'HekStudio2024';
const REPO = 'PerfTicker-Android';
const TAG = 'v1.6.0';
const VERSION = '1.6.0';
const APK = '../PerfTicker-Android-1.6.0.apk';

const TOKEN = process.env.GH_TOKEN;
if (!TOKEN) {
  console.error('缺少环境变量 GH_TOKEN');
  console.error('PowerShell: $env:GH_TOKEN = "ghp_xxxx"');
  process.exit(1);
}

const H = {
  Authorization: `Bearer ${TOKEN}`,
  Accept: 'application/vnd.github+json',
  'User-Agent': 'PerfTicker-Publish',
};

async function api(method, url, body, extraHeaders = {}) {
  const opts = { method, headers: { ...H, ...extraHeaders } };
  if (body !== undefined) {
    if (body instanceof Buffer) {
      opts.body = body;
    } else {
      opts.body = JSON.stringify(body);
      opts.headers['Content-Type'] = 'application/json';
    }
  }
  const res = await fetch(url, opts);
  const text = await res.text();
  if (!res.ok) {
    throw new Error(`${method} ${url} -> ${res.status} ${text.slice(0, 300)}`);
  }
  return text ? JSON.parse(text) : {};
}

const NOTES = `## 性能行情终端 v${VERSION}

### 修复
- 修复网络上下行无法读取（Android 14+ 对 /proc/net/dev 的限制），改为三级降级：
  /proc/net/dev → TrafficStats 全局 → 本进程
- 修复 CPU 各核频率、GPU 频率无法读取：新增 time_in_state 加权推算，
  读不到时显示 -- 而不是伪造数值
- 进程列表不再因单个进程不可读而整条丢弃

### 新增
- 营收中心可手动开关（设置 → 显示），状态持久化
- GitHub Release 自动更新检测：启动自动检查 + 设置页手动检查，可直接下载 APK
- 设置页新增「采样通道状态」诊断，一眼看出哪条采样路径被系统限制

### 安装
下载下方 APK 安装。首次安装需允许「安装未知来源应用」。
`;

// ---------- 0. 校验 Token ----------
console.log('[0/3] 校验 Token ...');
const me = await api('GET', 'https://api.github.com/user');
console.log(`  已登录为：${me.login}`);

// ---------- 1. 创建仓库 ----------
console.log(`[1/3] 创建仓库 ${OWNER}/${REPO} ...`);
let exists = true;
try {
  await api('GET', `https://api.github.com/repos/${OWNER}/${REPO}`);
  console.log('  仓库已存在，跳过创建');
} catch {
  exists = false;
}
if (!exists) {
  try {
    await api('POST', 'https://api.github.com/user/repos', {
      name: REPO,
      description: '性能行情终端 · 把系统性能做成股票行情终端的 Android 应用',
      private: false,
      has_issues: true,
      has_wiki: false,
    });
  } catch (e) {
    if (String(e.message).includes('403')) {
      console.error('  创建仓库失败：Token 缺少「Administration: Read and write」权限。');
      console.error('  去 GitHub → Settings → Developer settings → Fine-grained tokens');
      console.error('  → 编辑该 Token → Repository permissions → Administration 改为 Read and write。');
      process.exit(1);
    }
    throw e;
  }
  console.log('  仓库创建成功');
  await new Promise((r) => setTimeout(r, 3000));
}

// ---------- 2. 推送代码 ----------
console.log('[2/3] 推送代码 ...');
const authedUrl = `https://x-access-token:${TOKEN}@github.com/${OWNER}/${REPO}.git`;
const cleanUrl = `https://github.com/${OWNER}/${REPO}.git`;
try {
  execSync('git remote remove origin', { stdio: 'ignore' });
} catch {}
execSync(`git remote add origin "${authedUrl}"`);
try {
  execSync('git push -u origin main --force', { stdio: 'inherit' });
} finally {
  // 无论成败都把 token 从 .git/config 里抹掉
  execSync(`git remote set-url origin "${cleanUrl}"`);
}
console.log('  推送完成（远程地址已还原为不含 Token 的形式）');

// ---------- 3. 创建 Release ----------
console.log(`[3/3] 创建 Release ${TAG} ...`);
let release;
try {
  release = await api('POST', `https://api.github.com/repos/${OWNER}/${REPO}/releases`, {
    tag_name: TAG,
    name: `PerfTicker v${VERSION}`,
    body: NOTES,
    draft: false,
    prerelease: false,
  });
  console.log(`  Release 已创建：${release.html_url}`);
} catch (e) {
  console.error(`  Release 创建失败：${e.message}`);
  process.exit(1);
}

if (existsSync(APK)) {
  const name = basename(APK);
  console.log(`  上传 ${name} ...`);
  try {
    const buf = readFileSync(APK);
    await api(
      'POST',
      `https://uploads.github.com/repos/${OWNER}/${REPO}/releases/${release.id}/assets?name=${encodeURIComponent(name)}`,
      buf,
      { 'Content-Type': 'application/vnd.android.package-archive' }
    );
    console.log('  APK 上传完成');
  } catch (e) {
    console.error(`  APK 上传失败：${e.message}`);
    console.log(`  可手动到 ${release.html_url} 拖拽上传`);
  }
} else {
  console.log(`  未找到 APK：${APK}`);
}

console.log('');
console.log('全部完成！');
console.log(`仓库：https://github.com/${OWNER}/${REPO}`);
console.log(`Release：${release.html_url}`);
console.log('');
console.log('提醒：建议现在去 GitHub 吊销本次使用的 Token。');
