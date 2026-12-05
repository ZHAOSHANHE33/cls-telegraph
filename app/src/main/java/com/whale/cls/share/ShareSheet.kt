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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.itos.coui.slider.Slider
import com.whale.cls.Telegraph
import com.whale.cls.formatCount
import com.whale.cls.formatTime
import kotlinx.coroutines.launch

private val InkColor = Color(0xFF1A1A1A)
private val SubColor = Color(0xFF7A7F88)
private val BrandColor = Color(0xFFE0403A)

/**
 * 分享面板：版式 / 画幅 / 色调 / 要素开关 / 保存相册 / 系统分享。
 */
@Composable
fun ShareSheet(item: Telegraph, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()

    var style by remember { mutableStateOf(PosterStyle.Ticket) }
    var widthDp by remember { mutableStateOf(340f) }
    var tone by remember { mutableStateOf(PosterTone.White) }
    var showQr by remember { mutableStateOf(true) }
    var showBrand by remember { mutableStateOf(true) }
    var showStats by remember { mutableStateOf(true) }

    val shareItem = remember(item.id) {
        ShareItem(
            content = item.content,
            timeText = formatTime(item.ctime),
            qrContent = clsDetailUrl(item.id),
            stats = buildStats(item),
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFFF7F8FA))
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    "图文分享",
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkColor),
                )
                Spacer(Modifier.weight(1f))
                SegmentedMini(
                    options = PosterStyle.entries.map { it.label },
                    selected = PosterStyle.entries.indexOf(style),
                    onSelect = { style = PosterStyle.entries[it] },
                )
            }

            Spacer(Modifier.height(12.dp))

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

            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("画幅宽度 (DPI)", style = TextStyle(fontSize = 11.5.sp, color = SubColor))
                Spacer(Modifier.weight(1f))
                BasicText(
                    "默认 · ${widthDp.toInt()}dp",
                    style = TextStyle(fontSize = 11.5.sp, color = SubColor),
                )
            }
            Slider(
                modifier = Modifier.fillMaxWidth(),
                value = widthDp,
                onValueChange = { widthDp = it },
                valueRange = 280f..400f,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("卡片色调", style = TextStyle(fontSize = 11.5.sp, color = SubColor))
                Spacer(Modifier.width(14.dp))
                PosterTone.All.forEach { t ->
                    val on = t == tone
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(t.bg)
                            .then(
                                if (on) Modifier.border(2.dp, BrandColor, CircleShape)
                                else Modifier.border(0.5.dp, Color(0xFFD9DDE3), CircleShape),
                            )
                            .clickable { tone = t },
                    )
                    Spacer(Modifier.width(10.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleChip("二维码", showQr) { showQr = !showQr }
                ToggleChip("财联社标签", showBrand) { showBrand = !showBrand }
                ToggleChip("互动数", showStats) { showStats = !showStats }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("保存相册", false, Modifier.weight(1f)) {
                    scope.launch {
                        val bmp = captureLayer(layer)
                        if (bmp != null && saveToGallery(ctx, bmp, "cls_${item.id}.png")) {
                            toast(ctx, "已保存到相册")
                        } else {
                            toast(ctx, "保存失败")
                        }
                    }
                }
                BigButton("系统分享", true, Modifier.weight(1f)) {
                    scope.launch {
                        val bmp = captureLayer(layer)
                        if (bmp != null) {
                            ShareGate.shareImage(ctx, bmp, "cls_${item.id}.png")
                            onDismiss()
                        } else {
                            toast(ctx, "生成失败，可以试试复制文字")
                        }
                    }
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
                    style = TextStyle(fontSize = 11.5.sp, color = SubColor),
                )
            }
        }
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

@Composable
private fun SegmentedMini(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFEDEFF2)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) Color.White else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                BasicText(
                    label,
                    style = TextStyle(
                        fontSize = 11.5.sp,
                        fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                        color = if (on) InkColor else SubColor,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ToggleChip(label: String, on: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (on) Color(0xFFE8F5F1) else Color(0xFFEDEFF2))
            .clickable { onToggle() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (on) Color(0xFF2FA37A) else SubColor.copy(alpha = 0.4f)),
            )
            Spacer(Modifier.width(5.dp))
            BasicText(
                label,
                style = TextStyle(
                    fontSize = 11.5.sp,
                    color = if (on) Color(0xFF1F7A5A) else SubColor,
                ),
            )
        }
    }
}

@Composable
private fun BigButton(label: String, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(13.dp))
            .background(if (filled) BrandColor else Color(0xFFEDEFF2))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (filled) Color.White else InkColor,
            ),
        )
    }
}
