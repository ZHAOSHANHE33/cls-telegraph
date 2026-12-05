package com.whale.cls.share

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 两种版式 */
enum class PosterStyle(val label: String) {
    Ticket("双联票卡"),
    Editorial("纸墨刊物"),
}

/** 四种色调 */
data class PosterTone(
    val label: String,
    val bg: Color,
    val ink: Color,
    val sub: Color,
    val line: Color,
    val accent: Color,
) {
    companion object {
        val White = PosterTone(
            "白", Color(0xFFFFFFFF), Color(0xFF1A1A1A),
            Color(0xFF9AA0A8), Color(0xFFEDEFF2), Color(0xFFE0403A),
        )
        val Cream = PosterTone(
            "暖白", Color(0xFFF7F4EF), Color(0xFF2A2620),
            Color(0xFF9A9086), Color(0xFFE4DDD2), Color(0xFFC4553C),
        )
        val InkTone = PosterTone(
            "墨黑", Color(0xFF14161A), Color(0xFFF0F2F5),
            Color(0xFF8B929C), Color(0xFF2A2E36), Color(0xFFE05A50),
        )
        val Navy = PosterTone(
            "深蓝", Color(0xFF0F1B2D), Color(0xFFE6EDF7),
            Color(0xFF7F8CA0), Color(0xFF22314A), Color(0xFF5B8DEF),
        )
        val All = listOf(White, Cream, InkTone, Navy)
    }
}

/**
 * 分享海报：同一棵子树既用于预览，也由 [GraphicsLayer] 录制导出。
 */
@Composable
fun SharePoster(
    item: ShareItem,
    style: PosterStyle,
    widthDp: Dp,
    tone: PosterTone,
    showQr: Boolean,
    showBrand: Boolean,
    showStats: Boolean,
    layer: GraphicsLayer,
    modifier: Modifier = Modifier,
) {
    val qr: ImageBitmap? = remember(item.qrContent, showQr) {
        if (showQr) QrCode.bitmap(item.qrContent, 512)?.asImageBitmap() else null
    }

    Box(
        modifier
            .width(widthDp)
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawContent()
            }
            .clip(RoundedCornerShape(if (style == PosterStyle.Ticket) 18.dp else 6.dp))
            .background(tone.bg)
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        when (style) {
            PosterStyle.Ticket -> TicketBody(item, tone, qr, showBrand, showStats)
            PosterStyle.Editorial -> EditorialBody(item, tone, qr, showBrand, showStats)
        }
    }
}

/* ---------------- 双联票卡 ---------------- */
@Composable
private fun TicketBody(
    item: ShareItem,
    tone: PosterTone,
    qr: ImageBitmap?,
    showBrand: Boolean,
    showStats: Boolean,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showBrand) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(tone.accent))
                Spacer(Modifier.width(7.dp))
                BasicText(
                    text = "财联社电报",
                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tone.ink),
                )
            }
            Spacer(Modifier.weight(1f))
            BasicText(item.timeText, style = TextStyle(fontSize = 10.5.sp, color = tone.sub))
        }

        Spacer(Modifier.height(14.dp))

        BasicText(
            text = item.content,
            style = TextStyle(fontSize = 15.sp, lineHeight = 25.sp, color = tone.ink),
        )

        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (showStats && item.stats.isNotBlank()) {
                    BasicText(item.stats, style = TextStyle(fontSize = 10.5.sp, color = tone.sub))
                    Spacer(Modifier.height(3.dp))
                }
                BasicText(
                    "财联社 · 电报",
                    style = TextStyle(fontSize = 9.5.sp, color = tone.sub.copy(alpha = 0.8f)),
                )
            }
            if (qr != null) {
                Image(
                    bitmap = qr,
                    contentDescription = "二维码",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(62.dp).clip(RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

/* ---------------- 纸墨刊物 ---------------- */
@Composable
private fun EditorialBody(
    item: ShareItem,
    tone: PosterTone,
    qr: ImageBitmap?,
    showBrand: Boolean,
    showStats: Boolean,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showBrand) {
                BasicText(
                    "财联社 · 电报",
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = tone.ink,
                        letterSpacing = 1.5.sp,
                    ),
                )
            }
            Spacer(Modifier.weight(1f))
            BasicText(
                item.timeText,
                style = TextStyle(fontSize = 9.5.sp, color = tone.sub, letterSpacing = 0.5.sp),
            )
        }

        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(tone.ink.copy(alpha = 0.22f)))
        Spacer(Modifier.height(14.dp))

        if (item.title.isNotBlank()) {
            BasicText(
                item.title,
                style = TextStyle(
                    fontSize = 18.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    color = tone.ink,
                ),
            )
            Spacer(Modifier.height(10.dp))
        }

        BasicText(
            item.body,
            style = TextStyle(
                fontSize = 14.sp,
                lineHeight = 24.sp,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Normal,
                color = tone.ink.copy(alpha = 0.92f),
            ),
        )

        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText("扫码查看原文", style = TextStyle(fontSize = 10.5.sp, color = tone.sub))
                if (showStats && item.stats.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    BasicText(
                        item.stats,
                        style = TextStyle(fontSize = 9.5.sp, color = tone.sub.copy(alpha = 0.75f)),
                    )
                }
            }
            if (qr != null) {
                Image(
                    bitmap = qr,
                    contentDescription = "二维码",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}

/** 海报数据：从正文里拆出标题与主体 */
data class ShareItem(
    val content: String,
    val timeText: String,
    val qrContent: String,
    val stats: String,
) {
    val title: String = run {
        val t = content.trim()
        if (t.startsWith("【")) {
            val end = t.indexOf('】')
            if (end in 1..40) t.substring(1, end) else ""
        } else ""
    }

    val body: String = run {
        val t = content.trim()
        if (t.startsWith("【") && title.isNotBlank()) {
            val rest = t.substring(title.length + 2)
            rest.trimStart('】', ' ', '，', '、')
        } else t
    }
}

/** 财联社详情页地址，用于二维码 */
fun clsDetailUrl(id: Long): String = "https://www.cls.cn/detail/$id"
