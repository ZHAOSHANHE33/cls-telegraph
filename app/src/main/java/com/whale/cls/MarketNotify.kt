package com.whale.cls

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * 行情胶囊（Live Updates）。
 *
 * 四个入口共用同一个通知 ID，同一时刻只有一个胶囊：
 *  1. 盯盘模式（市场温度）
 *  2. 指数异动（阈值触发）
 *  3. 涨跌家数
 *  4. 单个指数
 *
 * Android 16 QPR1+ 会提升为 Live Updates（状态栏胶囊 / 锁屏常驻）：
 *  - 权限 POST_PROMOTED_NOTIFICATIONS（Manifest 已声明，非运行时权限）
 *  - setRequestPromotedOngoing(true) 主动请求提升
 *  - setShortCriticalText 提供胶囊里的极短文本
 *  低版本退化为普通常驻通知。
 */
object MarketNotify {

    private const val CHANNEL_ID = "market_watch"
    private const val NOTIFY_ID = 1001

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "行情胶囊",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "市场温度、指数异动、涨跌家数的实时更新"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun canPost(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun supportsLiveUpdate(): Boolean = Build.VERSION.SDK_INT >= 36

    /** 把任意一条行情钉到胶囊上 */
    @SuppressLint("NewApi")
    fun pin(
        ctx: Context,
        title: String,
        text: String,
        criticalText: String,
        progress: Int? = null,
    ) {
        if (!canPost(ctx)) return
        ensureChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return

        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        val pi = launch?.let {
            PendingIntent.getActivity(
                ctx,
                0,
                it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

        val builder = Notification.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_market)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(pi)

        if (supportsLiveUpdate()) {
            runCatching {
                if (progress != null) {
                    builder.setStyle(
                        Notification.ProgressStyle().setProgress(progress.coerceIn(0, 1000))
                    )
                }
                builder.setRequestPromotedOngoing(true)
                builder.setShortCriticalText(criticalText)
            }
        }

        runCatching { nm.notify(NOTIFY_ID, builder.build()) }
    }

    /** 盯盘模式：温度 + 指数 */
    fun update(ctx: Context, snap: MarketSnapshot) {
        val heat = snap.heat.coerceIn(0f, 100f).toInt()
        val indexText = snap.indices.joinToString("  ") { "${it.name} ${pct(it.changePct)}" }
        pin(
            ctx = ctx,
            title = "市场温度 $heat° ${snap.label}",
            text = indexText,
            criticalText = "$heat° ${snap.label}",
            progress = heat * 10,
        )
    }

    /** 市场温度单独上胶囊 */
    fun pinHeat(ctx: Context, heat: Float, label: String, indexText: String) {
        val h = heat.coerceIn(0f, 100f).toInt()
        pin(
            ctx = ctx,
            title = "市场温度 $h° $label",
            text = indexText,
            criticalText = "$h° $label",
            progress = h * 10,
        )
    }

    /** 涨跌家数 */
    fun pinChangeCount(ctx: Context, up: Int, down: Int) {
        pin(
            ctx = ctx,
            title = "涨 $up　跌 $down",
            text = "两市涨跌家数 · 每 60 秒更新",
            criticalText = "跌 $down",
            progress = if (up + down > 0) (up * 1000 / (up + down)) else 0,
        )
    }

    /** 单个指数 */
    fun pinIndex(ctx: Context, name: String, changePct: Float) {
        val hm = java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA)
            .format(java.util.Date())
        pin(
            ctx = ctx,
            title = "$name ${pct(changePct)}",
            text = "截至 $hm",
            criticalText = "$name ${pct(changePct)}",
        )
    }

    /** 指数异动 */
    fun pinAlert(ctx: Context, name: String, delta: Float, threshold: Float) {
        pin(
            ctx = ctx,
            title = "$name 快速波动 ${pct(delta)}",
            text = "已超过设定阈值 ${"%.1f".format(threshold)}%",
            criticalText = pct(delta),
        )
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTIFY_ID)
    }

    private fun pct(v: Float): String = (if (v >= 0) "+" else "") + "%.2f%%".format(v)
}
