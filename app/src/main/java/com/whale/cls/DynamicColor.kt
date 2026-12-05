package com.whale.cls

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.itos.coui.layout.CouiPageColors

/**
 * 壁纸取色（Material You）。
 *
 * 系统在 Android 12+ 会从壁纸提取五组色，通过 android.R.color.system_* 暴露。
 * 这里把它们映射到 COUI 的页面配色，让卡片/背景/强调色跟随壁纸。
 *
 * 语义色（涨红跌绿、温度色阶）不参与映射，始终固定。
 */
object UiConfig {
    private const val PREF = "ui_prefs"
    private const val KEY_FOLLOW = "follow_wallpaper"

    /** 是否跟随壁纸配色（Compose 状态，改动会触发重组） */
    var followWallpaper by mutableStateOf(true)

    fun load(ctx: Context) {
        followWallpaper = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getBoolean(KEY_FOLLOW, true)
    }

    fun save(ctx: Context, on: Boolean) {
        followWallpaper = on
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FOLLOW, on).apply()
    }
}

object WallpaperPalette {

    fun supported(): Boolean = android.os.Build.VERSION.SDK_INT >= 31

    /** 用系统壁纸色构造页面配色；不支持或用户关闭时返回 null */
    fun colors(ctx: Context, dark: Boolean): CouiPageColors? {
        if (!supported() || !UiConfig.followWallpaper) return null

        fun c(resId: Int) = Color(ctx.getColor(resId))

        val bg = c(
            if (dark) android.R.color.system_neutral1_900
            else android.R.color.system_neutral1_50
        )
        val card = c(
            if (dark) android.R.color.system_neutral1_800
            else android.R.color.system_neutral1_100
        )
        val title = c(
            if (dark) android.R.color.system_neutral1_50
            else android.R.color.system_neutral1_900
        )
        val summary = c(
            if (dark) android.R.color.system_neutral2_400
            else android.R.color.system_neutral2_700
        )
        val disabled = c(
            if (dark) android.R.color.system_neutral2_600
            else android.R.color.system_neutral2_400
        )
        val accent = c(
            if (dark) android.R.color.system_accent1_200
            else android.R.color.system_accent1_600
        )
        val divider = c(
            if (dark) android.R.color.system_neutral2_700
            else android.R.color.system_neutral2_200
        )

        return CouiPageColors(
            background = bg,
            card = card,
            title = title,
            summary = summary,
            disabled = disabled,
            accent = accent,
            divider = divider,
        )
    }
}
