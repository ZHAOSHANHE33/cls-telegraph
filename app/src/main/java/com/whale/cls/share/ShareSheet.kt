package com.whale.cls.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.foundation.text.BasicText
import com.whale.cls.Telegraph
import com.whale.cls.formatTime
import kotlinx.coroutines.launch

/**
 * 分享面板：海报预览 + 分享图片 / 复制文字。
 * 图片通过 GraphicsLayer 离屏录制导出，不截屏。
 */
@Composable
fun ShareSheet(
    item: Telegraph,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val qrUrl = remember(item.id) { clsDetailUrl(item.id) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text = "分享这条电报",
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1A1A1A)),
            )
            Spacer(Modifier.height(14.dp))

            Box(Modifier.clip(RoundedCornerShape(18.dp))) {
                SharePoster(
                    content = item.content,
                    timeText = formatTime(item.ctime),
                    qrContent = qrUrl,
                    layer = layer,
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ActionButton("复制文字", false, Modifier.weight(1f)) {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("电报", item.content))
                    toast(ctx, "已复制")
                    onDismiss()
                }
                ActionButton("分享图片", true, Modifier.weight(1f)) {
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
        }
    }
}

/** 等两帧确保图层录制完整，再转 Bitmap */
private suspend fun captureLayer(layer: GraphicsLayer): android.graphics.Bitmap? = runCatching {
    withFrameNanos { }
    withFrameNanos { }
    layer.toImageBitmap().asAndroidBitmap()
}.getOrNull()

private fun toast(ctx: Context, msg: String) {
    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
private fun ActionButton(
    label: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (filled) Color(0xFFE0403A) else Color(0xFFF1F3F6))
            .clickable { onClick() }
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (filled) Color.White else Color(0xFF1A1A1A),
            ),
        )
    }
}


