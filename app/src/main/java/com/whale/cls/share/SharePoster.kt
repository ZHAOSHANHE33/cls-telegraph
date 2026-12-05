package com.whale.cls.share

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF1A1A1A)
private val Muted = Color(0xFF9AA0A8)
private val Brand = Color(0xFFE0403A)
private val Hairline = Color(0xFFEDEFF2)

/**
 * 分享海报：白底圆角卡片，品牌头 + 正文 + 底部二维码。
 * 内容正常绘制到屏幕，同时用 [GraphicsLayer] 录一份，导出成 PNG。
 */
@Composable
fun SharePoster(
    content: String,
    timeText: String,
    qrContent: String,
    layer: GraphicsLayer,
    modifier: Modifier = Modifier,
) {
    val qr: ImageBitmap? = remember(qrContent) {
        QrCode.bitmap(qrContent, 512)?.asImageBitmap()
    }

    Box(
        modifier
            .width(340.dp)
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawContent()
            }
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Brand))
                Spacer(Modifier.width(7.dp))
                BasicText(
                    text = "财联社电报",
                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Ink),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = timeText,
                    style = TextStyle(fontSize = 10.5.sp, color = Muted),
                )
            }

            Spacer(Modifier.height(14.dp))

            BasicText(
                text = content,
                style = TextStyle(fontSize = 15.sp, lineHeight = 25.sp, color = Ink),
            )

            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    BasicText(
                        text = "扫码查看原文",
                        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Ink),
                    )
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = "财联社 · 电报",
                        style = TextStyle(fontSize = 9.5.sp, color = Muted),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (qr != null) {
                    Image(
                        bitmap = qr,
                        contentDescription = "二维码",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(4.dp)),
                    )
                }
            }
        }
    }
}

/** 财联社详情页地址，用于二维码 */
fun clsDetailUrl(id: Long): String = "https://www.cls.cn/detail/$id"
