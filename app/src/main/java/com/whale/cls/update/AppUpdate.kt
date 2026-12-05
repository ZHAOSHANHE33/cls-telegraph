package com.whale.cls.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.whale.cls.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** GitHub 仓库坐标 */
object Repo {
    const val OWNER = "ZHAOSHANHE33"
    const val NAME = "cls-telegraph"
    val latestReleaseApi: String get() = "https://api.github.com/repos/$OWNER/$NAME/releases/latest"
    val releasesUrl: String get() = "https://github.com/$OWNER/$NAME/releases"
}

data class ReleaseInfo(
    val version: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    val apkSize: Long,
)

/**
 * 自更新：查 GitHub Releases → 下载 APK → 交给系统安装器。
 *
 * 关键点（lumaga 踩过的坑）：
 * 1. Manifest 必须有 REQUEST_INSTALL_PACKAGES
 * 2. 安装前必须检查 canRequestPackageInstalls()，没有就引导用户去设置页
 * 3. 下载的 APK 要放私有目录，经 FileProvider 授权给系统安装器
 * 4. 国内直连 Release 很慢，走几个公共镜像，失败回落官方直连
 */
object AppUpdate {

    private const val TIMEOUT = 20_000

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    suspend fun fetchLatest(): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(Repo.latestReleaseApi).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT
                readTimeout = TIMEOUT
                setRequestProperty("User-Agent", "ClsTelegraph/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parse(JSONObject(body))
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun parse(json: JSONObject): ReleaseInfo {
        val tag = json.optString("tag_name").ifBlank { throw IllegalStateException("no tag") }
        var apkUrl: String? = null
        var apkSize = 0L
        val assets = json.optJSONArray("assets")
        for (i in 0 until (assets?.length() ?: 0)) {
            val a = assets?.optJSONObject(i) ?: continue
            val name = a.optString("name")
            if (!name.endsWith(".apk", true)) continue
            apkUrl = a.optString("browser_download_url").takeIf { it.isNotBlank() } ?: continue
            apkSize = a.optLong("size")
            break
        }
        return ReleaseInfo(
            version = tag.trimStart('v', 'V'),
            tagName = tag,
            title = json.optString("name").ifBlank { tag },
            notes = json.optString("body").trim(),
            pageUrl = json.optString("html_url").ifBlank { Repo.releasesUrl },
            apkUrl = apkUrl,
            apkSize = apkSize,
        )
    }

    fun isNewer(latest: String, current: String = currentVersion): Boolean =
        compare(latest, current) > 0

    fun compare(a: String, b: String): Int {
        val l = nums(a)
        val r = nums(b)
        for (i in 0 until maxOf(l.size, r.size)) {
            val x = l.getOrElse(i) { 0 }
            val y = r.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun nums(v: String): List<Int> =
        v.trim().trimStart('v', 'V').takeWhile { it.isDigit() || it == '.' }
            .split('.').mapNotNull { it.toIntOrNull() }

    enum class Source(val label: String, val prefix: String) {
        GhFast("ghfast.top", "https://ghfast.top/"),
        GhProxyNet("ghproxy.net", "https://ghproxy.net/"),
        GhProxyCom("gh-proxy.com", "https://gh-proxy.com/"),
        Moeyy("moeyy.xyz", "https://github.moeyy.xyz/"),
        Direct("GitHub 直连", ""),
    }

    /** 下载进度：源 / 百分比(-1 表示未知) / 已下载字节 / 速度(字节每秒) */
    data class Progress(val source: Source, val percent: Int, val bytes: Long, val speedBps: Long)

    /**
     * 下载 APK 到 cacheDir。
     *
     * 卡住检测：每 8 秒检查一次下载量，低于 25KB/s 直接放弃当前源换下一个。
     * 光有 readTimeout 不够——慢速而持续的数据流不会触发超时，会一直爬。
     */
    suspend fun download(
        ctx: Context,
        apkUrl: String,
        onProgress: (Progress) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        val outDir = File(ctx.cacheDir, "update").apply { mkdirs() }
        var lastError: Throwable? = null

        for (src in Source.entries) {
            val url = src.prefix + apkUrl
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "ClsTelegraph/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    lastError = IllegalStateException("HTTP $code")
                    continue
                }

                val total = conn.contentLengthLong
                val file = File(outDir, "cls-update-${System.currentTimeMillis()}.apk")

                conn.inputStream.use { input ->
                    FileOutputStream(file).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastReport = 0L
                        var lastCheckBytes = 0L
                        var lastCheckAt = System.currentTimeMillis()
                        var aborted = false

                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastCheckAt
                            if (elapsed >= 8000) {
                                val speed = (done - lastCheckBytes) * 1000 / elapsed
                                if (speed < 25 * 1024) {
                                    aborted = true
                                    break
                                }
                                lastCheckBytes = done
                                lastCheckAt = now
                            }

                            if (done - lastReport >= 64 * 1024) {
                                lastReport = done
                                val pct = if (total > 0) ((done * 100) / total).toInt() else -1
                                val speed = if (elapsed > 0) (done - lastCheckBytes) * 1000 / maxOf(elapsed, 1) else 0
                                onProgress(Progress(src, pct, done, speed))
                            }
                        }

                        if (aborted) {
                            out.flush()
                        }
                    }
                }
                conn.disconnect()

                if (file.length() < 100 * 1024) {
                    file.delete()
                    lastError = IllegalStateException("下载中断")
                    continue
                }
                if (total > 0 && file.length() < total * 9 / 10) {
                    file.delete()
                    lastError = IllegalStateException("下载不完整")
                    continue
                }
                return@withContext Result.success(file)
            } catch (e: Throwable) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("所有下载源均失败"))
    }

    /** 是否已获得「安装未知来源应用」权限 */
    fun canInstall(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.packageManager.canRequestPackageInstalls()
        } else true

    /** 跳到「安装未知来源应用」设置页 */
    fun openInstallSettings(ctx: Context) {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${ctx.packageName}"),
            ).apply {
                if (ctx !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }
    }

    /** 触发系统安装器 */
    fun install(ctx: Context, file: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}
