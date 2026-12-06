package com.perfticker.mobile.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub Releases 更新检查。
 *
 * 每次启动/手动点击时请求 GitHub Releases API，比较 tag 里的版本号与当前 versionCode：
 *  - 仓库有新 release 且版本更高 → 提示用户
 *  - 同时取 release 里的 apk 资源，用户确认后下载安装
 *
 * 无需任何 token（公开仓库），但未登录的 API 限流 60 次/小时，因此做了本地缓存（6 小时）。
 */
object UpdateChecker {

    /** GitHub 仓库坐标，改仓库时只需改这两行。 */
    const val OWNER = "HekStudio2024"
    const val REPO = "PerfTicker-Android"

    private const val TAG = "PerfTickerUpdate"
    private const val CACHE_MS = 6 * 60 * 60 * 1000L

    data class ReleaseInfo(
        val tagName: String,
        val name: String,
        val body: String,
        val htmlUrl: String,
        val apkUrl: String?,
        val publishedAt: String,
        val versionCode: Int
    )

    sealed class Result {
        data class Available(val info: ReleaseInfo) : Result()
        object UpToDate : Result()
        data class Failed(val message: String) : Result()
    }

    /**
     * 从 tag 名解析版本号 → versionCode（major*10000 + minor*100 + patch）。
     *
     * 支持形式：`v1.6.0`、`1.6.0`、`v1.6`、`0.9.1beta`、`0.9.1-beta`、`0.9.1-beta.2`。
     * 预发布后缀不影响版本高低判断（beta 与正式版同号视为同版本），
     * 因为客户端只关心「有没有新版本可装」。
     */
    fun parseVersionCode(tag: String): Int {
        val cleaned = tag.trim().removePrefix("v").removePrefix("V")
        // 用正则取前三段纯数字，忽略 alpha / beta / rc 等后缀
        val match = Regex("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?").find(cleaned) ?: return 0
        val major = match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
        val minor = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
        val patch = match.groupValues.getOrNull(3)?.toIntOrNull() ?: 0
        return major * 10000 + minor * 100 + patch
    }

    /**
     * 检查更新。
     * @param force true 时忽略缓存
     */
    suspend fun check(context: Context, owner: String, repo: String, currentVersionCode: Int, force: Boolean = false): Result =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("perfticker_update", Context.MODE_PRIVATE)
            val cachedAt = prefs.getLong("checkedAt", 0L)
            if (!force && System.currentTimeMillis() - cachedAt < CACHE_MS) {
                val cachedTag = prefs.getString("latestTag", null)
                if (cachedTag != null) {
                    val code = parseVersionCode(cachedTag)
                    if (code > currentVersionCode) {
                        return@withContext Result.Available(
                            ReleaseInfo(
                                tagName = cachedTag,
                                name = prefs.getString("latestName", "") ?: "",
                                body = prefs.getString("latestBody", "") ?: "",
                                htmlUrl = prefs.getString("latestUrl", "") ?: "",
                                apkUrl = prefs.getString("latestApk", null),
                                publishedAt = "",
                                versionCode = code
                            )
                        )
                    }
                    return@withContext Result.UpToDate
                }
            }

            try {
                // 注意：不能用 releases/latest —— 它按「创建时间」排序，补发的旧版本 tag 会被误当成最新。
                // 这里拉最近若干条 release，自己按版本号取最大。
                val api = "https://api.github.com/repos/$owner/$repo/releases?per_page=20"
                val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "PerfTicker-Android")
                }
                val code = conn.responseCode
                if (code != 200) {
                    conn.disconnect()
                    return@withContext Result.Failed("GitHub 返回 $code")
                }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val arr = JSONArray(text)
                var best: JSONObject? = null
                var bestCode = -1
                for (i in 0 until arr.length()) {
                    val rel = arr.optJSONObject(i) ?: continue
                    if (rel.optBoolean("draft", false)) continue
                    val rc = parseVersionCode(rel.optString("tag_name", ""))
                    if (rc > bestCode) {
                        bestCode = rc
                        best = rel
                    }
                }
                if (best == null) {
                    return@withContext Result.Failed("仓库还没有 Release")
                }

                val json = best
                val tag = json.optString("tag_name", "")
                val name = json.optString("name", tag)
                val body = json.optString("body", "")
                val htmlUrl = json.optString("html_url", "")
                val published = json.optString("published_at", "")

                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val n = a.optString("name", "")
                        if (n.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", null)
                            break
                        }
                    }
                }

                val remoteCode = bestCode
                prefs.edit()
                    .putLong("checkedAt", System.currentTimeMillis())
                    .putString("latestTag", tag)
                    .putString("latestName", name)
                    .putString("latestBody", body)
                    .putString("latestUrl", htmlUrl)
                    .putString("latestApk", apkUrl)
                    .putLong("latestCode", remoteCode.toLong())
                    .apply()

                if (remoteCode > currentVersionCode) {
                    Result.Available(ReleaseInfo(tag, name, body, htmlUrl, apkUrl, published, remoteCode))
                } else {
                    Result.UpToDate
                }
            } catch (e: Exception) {
                Log.w(TAG, "check update failed", e)
                Result.Failed(e.message ?: "网络错误")
            }
        }

    /** 打开浏览器（用于下载 APK 或查看 release 页面）。 */
    fun openUrl(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            Log.w(TAG, "open url failed", e)
        }
    }
}
