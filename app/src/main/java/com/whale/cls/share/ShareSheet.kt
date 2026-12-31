package com.whale.cls.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.chip.Chip
import com.itos.coui.chip.CouiChipColors
import com.itos.coui.chip.CouiChipDefaults
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.whale.cls.Telegraph
import com.whale.cls.WallpaperPalette
import com.whale.cls.formatCount
import com.whale.cls.formatTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 分享面板：版式 / 画幅 / 色调 / 要素开关 / 保存相册 / 系统分享。
 * 用 COUI BottomSheet（大屏居中）承载，控件全部走 COUI 主题。
 */
@Composable
fun ShareSheet(item: Telegraph, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val dark = isSystemInDarkTheme()
    val colors = WallpaperPalette.colors(ctx, dark) ?: CouiPageDefaults.themeColors(dark)
    val wide = LocalWindowInfo.current.containerDpSize.width >= 600.dp

    var style by remember { mutableStateOf(PosterStyle.Ticket) }
    var widthDp by remember { mutableStateOf(340f) }
    var tone by remember { mutableStateOf(PosterTone.White) }
    var showQr by remember { mutableStateOf(true) }
    var showBrand by remember { mutableStateOf(true) }
    var showStats by remember { mutableStateOf(true) }
    val visible = remember { mutableStateOf(true) }

    val shareItem = remember(item.id) {
        ShareItem(
            content = item.content,
            timeText = formatTime(item.ctime),
            qrContent = clsDetailUrl(item.id),
            stats = buildStats(item),
        )
    }

    fun dismiss() {
        if (!visible.value) return
        visible.value = false
        scope.launch {
            delay(240)
            onDismiss()
        }
    }

    BottomSheet(
        visible = visible,
        onDismissRequest = { dismiss() },
        placement = if (wide) CouiDialogPlacement.Center else CouiDialogPlacement.Bottom,
        titleContent = { Text(text = "图文分享", kind = CouiTextKind.SheetTitle) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                SharePoster(
                    item = shareItem,
                    style = style,
                    widthDp = widthDp.dp,
                    tone = tone,
                    showQr = showQr,
                    showBrand = showBrand,
                    showStats = showStats,
                    layer = layer,
                )
            }

            Spacer(Modifier.height(10.dp))

            BasicText("海报版式", style = TextStyle(fontSize = 11.5.sp, color = colors.summary))
            Spacer(Modifier.height(6.dp))
            SegmentedControl(
                modifier = Modifier.fillMaxWidth(),
                labels = PosterStyle.entries.map { it.label },
                selectedIndex = PosterStyle.entries.indexOf(style),
                onSelected = { style = PosterStyle.entries[it] },
            )

            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("画幅宽度 (DPI)", style = TextStyle(fontSize = 11.5.sp, color = colors.summary))
                Spacer(Modifier.weight(1f))
                BasicText(
                    "默认 · ${widthDp.toInt()}dp",
                    style = TextStyle(fontSize = 11.5.sp, color = colors.summary),
                )
            }
            Slider(
                modifier = Modifier.fillMaxWidth(),
                value = widthDp,
                onValueChange = { widthDp = it },
                valueRange = 280f..400f,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("卡片色调", style = TextStyle(fontSize = 11.5.sp, color = colors.summary))
                Spacer(Modifier.width(14.dp))
                PosterTone.All.forEach { t ->
                    val on = t == tone
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(t.bg)
                            .then(
                                if (on) Modifier.border(2.dp, colors.accent, CircleShape)
                                else Modifier.border(0.5.dp, colors.divider, CircleShape),
                            )
                            .clickable { tone = t },
                    )
                    Spacer(Modifier.width(10.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            val chipColors = CouiChipDefaults.colors(dark)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareChip("二维码", showQr, chipColors, colors) { showQr = !showQr }
                ShareChip("财联社标签", showBrand, chipColors, colors) { showBrand = !showBrand }
                ShareChip("互动数", showStats, chipColors, colors) { showStats = !showStats }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        scope.launch {
                            val bmp = captureLayer(layer)
                            if (bmp != null && saveToGallery(ctx, bmp, "cls_${item.id}.png")) {
                                toast(ctx, "已保存到相册")
                            } else {
                                toast(ctx, "保存失败")
                            }
                        }
                    },
                    style = CouiButtonStyle.Secondary,
                ) {
                    Text(text = "保存相册", kind = CouiTextKind.Button)
                }
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        scope.launch {
                            val bmp = captureLayer(layer)
                            if (bmp != null) {
                                ShareGate.shareImage(ctx, bmp, "cls_${item.id}.png")
                                dismiss()
                            } else {
                                toast(ctx, "生成失败，可以试试复制文字")
                            }
                        }
                    },
                    style = CouiButtonStyle.Primary,
                ) {
                    Text(text = "系统分享", kind = CouiTextKind.Button)
                }
            }

            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("电报", item.content))
                        toast(ctx, "已复制文字")
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "复制文字",
                    style = TextStyle(fontSize = 11.5.sp, color = colors.summary),
                )
            }
        }
    }
}

@Composable
private fun ShareChip(
    label: String,
    on: Boolean,
    base: CouiChipColors,
    colors: CouiPageColors,
    onToggle: () -> Unit,
) {
    Chip(
        onClick = onToggle,
        colors = base.copy(
            container = if (on) colors.accent.copy(alpha = 0.16f) else base.container,
            content = if (on) colors.accent else colors.summary,
        ),
    ) {
        Text(text = label, kind = CouiTextKind.Chip)
    }
}

private fun buildStats(item: Telegraph): String {
    val parts = mutableListOf<String>()
    val read = formatCount(item.readingNum)
    if (read.isNotBlank()) parts += "$read 阅读"
    if (item.commentNum > 0) parts += "${item.commentNum} 评论"
    return parts.joinToString(" · ")
}

private suspend fun captureLayer(layer: GraphicsLayer): Bitmap? = runCatching {
    withFrameNanos { }
    withFrameNanos { }
    layer.toImageBitmap().asAndroidBitmap()
}.getOrNull()

private fun saveToGallery(ctx: Context, bitmap: Bitmap, name: String): Boolean = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/财联社电报")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = ctx.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    resolver.openOutputStream(uri)?.use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }
    true
}.getOrDefault(false)

private fun toast(ctx: Context, msg: String) {
    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
}
