# PerfTicker · 性能行情终端（Android 版）

把桌面版 `PerfTicker.exe` 的「以股票行情终端呈现系统性能」这一核心玩法搬到 Android 上。

**仓库**：https://github.com/HekStudio2024/PerfTicker-Android
**下载**：https://github.com/HekStudio2024/PerfTicker-Android/releases/latest

## 版本 1.7.0 更新

### 新增：内置背景音乐
- 内置曲目 `title.mp3`（128kbps / 48kHz，约 5 分 25 秒），打包在 `assets/bgm/` 下
- 设置 → **背景音乐** → 播放开关，**默认关闭**（不打扰）
- 曲目列表可选（多曲时单选；单曲时显示曲名、来源与时长）
- 播放特性：
  - 循环播放，音量固定在 35%（背景级，不盖过系统提示音）
  - 切到后台自动暂停，回到前台自动续播
  - 懒加载：只有开启时才初始化播放器，不拖慢启动
  - 任何播放异常都静默降级，绝不影响主功能
- 新增音乐：把文件放进 `app/src/main/assets/bgm/`，再在 `BgmPlayer.TRACKS` 里登记一行即可

### 修复：预发布版本号解析
`1.6.1beta`、`1.6.1-beta.2`、`1.6.1rc1` 这类带后缀的 tag 之前会解析错误（`1beta` 转数字失败导致 patch 被吞成 0），
现在改用正则只取前三段纯数字。

### 发布流程说明
Release 说明**必须用 Node 脚本发布**（`release.mjs`），不要用 PowerShell 的 `Invoke-RestMethod`：
PowerShell 会把中文按本地代码页（GBK）编码，导致 GitHub 上的中文全部变成 `???`。

```powershell
$env:GH_TOKEN = "ghp_xxx"
$env:PT_NOTES_FILE = "$PWD\release-notes.md"   # UTF-8 的发布说明
node --use-system-ca release.mjs 1.7.0 10700
```

（`--use-system-ca` 是代理/自签证书环境必需的）

---

## 版本 1.6.0 更新

### 修复：网络上下行读不到

Android 14+ 在非 root 设备上会拒绝对 `/proc/net/dev` 的读取。现在改为三级降级：

| 顺序 | 数据源 | 说明 |
|---|---|---|
| 1 | `/proc/net/dev` | 最准，含全部接口明细 |
| 2 | `TrafficStats.getTotalRxBytes/TxBytes` | 平台 API，全局累计 |
| 3 | `TrafficStats.getUidRxBytes/TxBytes` | 本进程兜底 |

任一级可用即出数；**全部不可用时显示 `--` 而不是 0**，不会误导成「当前没网速」。

### 修复：CPU 各核频率 / GPU 频率读不到

同样受 SELinux 影响，`/sys/.../cpufreq/scaling_cur_freq` 经常不可读。现在的降级链：

**CPU 频率**
1. `scaling_cur_freq`
2. `cpuinfo_cur_freq`
3. `cpufreq/stats/time_in_state` —— 按各频点驻留时间加权，换算出**真实运行频率**（这一步在多数被限制的机型上仍然可读）
4. `cpuinfo_max_freq` 兜底

同时：
- `CPU 综合指数` 从「最大频率」改为**各核当前频率的平均值**，更贴近实际
- 自选行情里每个核心行右侧会显示该核真实频率（如 `1200M`）
- 不再伪造 `2.8GHz`，读不到就显示 `--`

**GPU 频率**：KGSL / devfreq / mali 共 7 条路径轮询，并新增了 `gpuMaxFreqMhz`。

### 新增：营收中心可手动开关

设置 → 显示 → **营收中心**，一键显示/隐藏底部的营收数字与负载进度条。开关会持久化，下次启动保持。右上角的「营收」按钮同样可快速切换。

### 新增：GitHub Release 自动更新检测

- 启动时自动检查一次（结果本地缓存 6 小时，避免触发 GitHub 未登录限流）
- 设置页 → **检查更新** 可手动强制检查
- 有新版本时弹窗展示版本号、更新日志，可直接跳转下载 APK
- 版本比较按 `major*10000 + minor*100 + patch` 编码，与 `versionCode` 严格对齐

> 仓库坐标在 `update/UpdateChecker.kt` 的 `OWNER` / `REPO` 两个常量，换仓库只改这两行。
>
> 实现细节：拉取最近 20 条 release 后**按版本号取最大**，而不是用 `releases/latest`
> —— 后者按创建时间排序，补发的旧 tag 会被误判为最新。

### 新增：采样通道诊断

设置页底部会列出每条采样路径的实时状态（可读 / 被系统限制 / 本机不存在 / 不支持），
便于定位「这台机器为什么读不到某项」。带说明：「被系统限制」在 Android 14+ 非 root 设备上属于正常限制。

### 其它修复

- 进程列表不再因为读不到 `/proc/<pid>/stat` 就整条丢弃——内存/线程仍可读的进程会保留
- `/proc` 完全不可读时至少显示本应用一行，不再空白
- 读不到的指标不再产生 `NaN` 污染 K 线与涨跌计算

---

## 安装

```
adb install -r PerfTicker-Android-1.7.0.apk
```

- 包名：`com.perfticker.mobile`
- 版本：1.7.0（versionCode 10700）
- minSdk 24（Android 7.0） / targetSdk 36
- 签名：`perfticker.keystore`（别名/口令均为 `perfticker`，可用环境变量 `PT_STORE_PASS` / `PT_KEY_ALIAS` / `PT_KEY_PASS` 覆盖）

## 界面还原

| 桌面版 | Android 版 |
|---|---|
| 标题栏（Logo / 实时采样 / 周期 / 营收 / 暂停 / 挂件 / 置顶） | 标题栏 + 第二行周期条（竖屏）/ 内联周期条（横屏） |
| 7 项指数指标条（含迷你 K 线） | 同名 7 项 |
| 左「自选行情」分组列表 | 同结构，含代码、名称、逐核频率、走势迷你图、现价、涨跌 |
| 中央 K 线 + MA5/10/20 + 成交量 | 蜡烛图、三条均线、成交量、拖动十字光标 + OHLC 读数卡 |
| 右侧「主力」五档 + 「逐笔」 | 卖5~买5 盘口 + 逐笔成交 |
| 底部「营收中心」+ 负载进度条 | 可开关 |
| 底部「个股列表」进程表 | 进程列表 + 搜索框 |
| 设置：主题 / 采样间隔 / 关于 | 主题、采样间隔、营收开关、设备信息、检查更新、通道诊断 |

## 自适应布局

- **竖屏手机**：详情图 → 自选 → 逐笔/盘口 → 营收 → 进程
- **横屏手机**：自选 ｜ 详情+营收 ｜ 盘口+逐笔，底部进程
- **平板 / ≥900dp**：三栏 + 底部进程的完整桌面式布局

## 已知平台限制

- **GPU 指标**：Android 无统一 GPU 接口，按多条 sysfs 路径尽力读取；多数机型读不到负载/频率，此时显示 `--`（GPU 温度通常可读）
- **进程 CPU%**：非 root 无法读取其它进程的 CPU 时间，可读的进程给出真实值，其余显示 0
- **显卡功耗/风扇、挂件、置顶、自启动**：桌面专属，移动端未提供

「营收」「逐笔」「盘口」沿用原版的趣味化呈现（由真实系统指标换算），不是真实金额或交易数据。

## 从源码构建

```bash
export ANDROID_HOME=/path/to/Android/Sdk
./gradlew assembleRelease
```

验证环境：Gradle 8.9 + AGP 8.7.3 + Kotlin 2.1.21 + JDK 21。

## 测试

```bash
# 采样降级健壮性 + 版本解析
./gradlew testDebugUnitTest --tests "com.perfticker.mobile.SamplerRobustnessTest" \
                           --tests "com.perfticker.mobile.UpdateVersionTest"

# 离线渲染出图（无需模拟器）→ app/build/screenshots/
./gradlew testDebugUnitTest --tests "com.perfticker.mobile.ScreenshotTest"
```

## 发布新版本

1. 改 `app/build.gradle.kts` 的 `versionCode`（按 major*10000+minor*100+patch）与 `versionName`
2. `./gradlew assembleRelease`
3. 在 GitHub 建 Release，tag 用 `v1.6.0` 这种格式，上传 `app-release.apk` 作为 asset
4. 客户端下次启动即会检测到并提示更新
