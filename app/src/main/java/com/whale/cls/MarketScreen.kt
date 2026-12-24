package com.whale.cls

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import kotlinx.coroutines.delay
import kotlin.math.abs
import com.whale.cls.update.UpdateSheet

private val UpRed = Color(0xFFE0403A)
private val DownGreen = Color(0xFF2FA05A)

@Composable
fun MarketScreen(
    bottomInset: Dp = 104.dp,
    onOpenSearch: () -> Unit = {},
) {
    val dark = isSystemInDarkTheme()
    val colors = WallpaperPalette.colors(LocalContext.current, dark)
        ?: CouiPageDefaults.themeColors(dark)
    val context = LocalContext.current

    var data by remember { mutableStateOf<MarketOverview?>(null) }
    var pinnedIndex by remember { mutableStateOf<String?>(null) }
    var pinCount by remember { mutableStateOf(false) }
    var pinTemp by remember { mutableStateOf(false) }
    var alertOn by remember { mutableStateOf(false) }
    var alertCode by remember { mutableStateOf("sh000001") }
    var thresholdText by remember { mutableStateOf("0.5") }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val threshold = thresholdText.toFloatOrNull()?.takeIf { it > 0f } ?: 0.5f

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) pendingAction?.invoke()
        pendingAction = null
    }

    fun withPermission(action: () -> Unit) {
        if (MarketNotify.canPost(context)) {
            action()
        } else {
            pendingAction = action
            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 统一刷新循环：数据 + 已钉住的胶囊 + 异动检查
    LaunchedEffect(alertOn, threshold, alertCode) {
        var basePrice = 0f
        var baseTime = 0L
        while (true) {
            val snap = runCatching { ClsApi.marketOverview() }.getOrNull()
            if (snap != null) {
                data = snap

                if (pinCount) {
                    MarketNotify.pinChangeCount(context, snap.upCount, snap.downCount)
                }
                if (pinTemp) {
                    MarketNotify.pinHeat(
                        context,
                        snap.heat,
                        heatLabel(snap.heat),
                        snap.cards.joinToString("  ") { "${it.name} ${pct(it.changePct)}" },
                    )
                }
                pinnedIndex?.let { code ->
                    snap.cards.firstOrNull { it.code == code }?.let {
                        MarketNotify.pinIndex(context, it.name, it.changePct)
                    }
                }

                if (alertOn) {
                    val target = snap.cards.firstOrNull { it.code == alertCode }
                    if (target != null && target.price > 0f) {
                        val now = System.currentTimeMillis()
                        if (baseTime == 0L) {
                            basePrice = target.price
                            baseTime = now
                        } else if (now - baseTime >= 5 * 60_000L) {
                            val delta = (target.price - basePrice) / basePrice * 100f
                            if (abs(delta) >= threshold) {
                                MarketNotify.pinAlert(context, target.name, delta, threshold)
                            }
                            basePrice = target.price
                            baseTime = now
                        }
                    }
                }
            }
            delay(60_000)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "行情",
                style = TextStyle(
                    fontSize = 30.sp,
                    color = colors.title,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.title.copy(alpha = 0.05f))
                    .clickable { onOpenSearch() },
                contentAlignment = Alignment.Center,
            ) {
                SearchGlyph(colors.title.copy(alpha = 0.65f), Modifier.size(16.dp))
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomInset + 24.dp),
        ) {
            item("index-cards") {
                IndexCardsRow(
                    cards = data?.cards,
                    colors = colors,
                    pinned = pinnedIndex,
                    onClick = { card ->
                        if (pinnedIndex == card.code) {
                            pinnedIndex = null
                            pinCount = false
                            MarketNotify.cancel(context)
                        } else {
                            withPermission {
                                pinnedIndex = card.code
                                pinCount = false
                                MarketNotify.pinIndex(context, card.name, card.changePct)
                            }
                        }
                    },
                )
            }

            item("overview") {
                Spacer(Modifier.height(10.dp))
                OverviewCard(
                    data = data,
                    colors = colors,
                    countPinned = pinCount,
                    tempPinned = pinTemp,
                    onToggleTemp = {
                        if (pinTemp) {
                            pinTemp = false
                            if (!pinCount && pinnedIndex == null) MarketNotify.cancel(context)
                        } else {
                            withPermission {
                                pinTemp = true
                                pinCount = false
                                pinnedIndex = null
                                data?.let {
                                    MarketNotify.pinHeat(
                                        context,
                                        it.heat,
                                        heatLabel(it.heat),
                                        it.cards.joinToString("  ") { c ->
                                            "${c.name} ${pct(c.changePct)}"
                                        },
                                    )
                                }
                            }
                        }
                    },
                    onToggleCount = {
                        if (pinCount) {
                            pinCount = false
                            pinnedIndex = null
                            MarketNotify.cancel(context)
                        } else {
                            withPermission {
                                pinCount = true
                                pinnedIndex = null
                                data?.let {
                                    MarketNotify.pinChangeCount(context, it.upCount, it.downCount)
                                }
                            }
                        }
                    },
                )
            }

            item("alert") {
                Spacer(Modifier.height(10.dp))
                AlertCard(
                    colors = colors,
                    enabled = alertOn,
                    selectedCode = alertCode,
                    onSelectCode = { alertCode = it },
                    thresholdText = thresholdText,
                    onThresholdChange = { thresholdText = it },
                    onToggle = {
                        if (alertOn) {
                            alertOn = false
                            MarketNotify.cancel(context)
                        } else {
                            withPermission { alertOn = true }
                        }
                    },
                )
            }

            item("sectors") {
                Spacer(Modifier.height(10.dp))
                SectorCard(data?.sectors, colors)
            }

            item("settings") {
                Spacer(Modifier.height(10.dp))
                ThemeCard(colors)
            }

            item("update") {
                Spacer(Modifier.height(10.dp))
                UpdateRow(colors)
            }

            item("note") {
                Spacer(Modifier.height(12.dp))
                DataNote(colors)
            }
        }
    }
}

// ============ 指数卡 ============
@Composable
private fun IndexCardsRow(
    cards: List<IndexCard>?,
    colors: CouiPageColors,
    pinned: String?,
    onClick: (IndexCard) -> Unit,
) {
    if (cards == null) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(3) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(120.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.title.copy(alpha = 0.04f))
                )
            }
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cards.forEach { card ->
            IndexCardView(
                card = card,
                colors = colors,
                pinned = pinned == card.code,
                modifier = Modifier.weight(1f),
                onClick = { onClick(card) },
            )
        }
    }
}

@Composable
private fun IndexCardView(
    card: IndexCard,
    colors: CouiPageColors,
    pinned: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val tone = if (card.positive) UpRed else DownGreen
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(tone.copy(alpha = if (colors.background.luminance() > 0.5f) 0.07f else 0.12f))
            .then(if (pinned) Modifier.drawRing(colors.accent) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 11.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = card.name,
                    style = TextStyle(fontSize = 11.sp, color = colors.summary),
                )
                Spacer(Modifier.weight(1f))
                if (pinned) {
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(tone)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = "%.2f".format(card.price),
                style = TextStyle(
                    fontSize = 18.sp,
                    color = tone,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                text = "${signed(card.change)}  ${pct(card.changePct)}",
                style = TextStyle(fontSize = 10.sp, color = tone),
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            Sparkline(card.spark, tone, Modifier.fillMaxWidth().height(32.dp))
        }
    }
}

private fun Modifier.drawRing(color: Color): Modifier = drawBehind {
    drawRoundRect(
        color = color.copy(alpha = 0.85f),
        cornerRadius = CornerRadius(18.dp.toPx()),
        style = Stroke(width = 1.6.dp.toPx()),
    )
}

private fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue

@Composable
private fun Sparkline(points: List<Float>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        var min = points[0]
        var max = points[0]
        points.forEach {
            if (it < min) min = it
            if (it > max) max = it
        }
        val range = (max - min).takeIf { it > 0.0001f } ?: 1f
        val stepX = size.width / (points.size - 1)
        val path = Path()
        points.forEachIndexed { i, v ->
            val x = i * stepX
            val y = size.height - (v - min) / range * (size.height - 2f) - 1f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color.copy(alpha = 0.85f),
            style = Stroke(
                width = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

// ============ 市场总览 ============
@Composable
private fun OverviewCard(
    data: MarketOverview?,
    colors: CouiPageColors,
    countPinned: Boolean,
    tempPinned: Boolean,
    onToggleTemp: () -> Unit,
    onToggleCount: () -> Unit,
) {
    Group(colors = colors) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "市场总览",
                    style = TextStyle(
                        fontSize = 14.sp,
                        color = colors.title,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(Modifier.weight(1f))
                if (data != null) {
                    BasicText(
                        text = "更新于 ${formatTime(data.updatedAt)}",
                        style = TextStyle(
                            fontSize = 9.5.sp,
                            color = colors.summary.copy(alpha = 0.65f),
                        ),
                    )
                }
            }

            Spacer(Modifier.height(13.dp))

            Row {
                Column {
                    BasicText(
                        text = "两市成交额",
                        style = TextStyle(fontSize = 10.sp, color = colors.summary),
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        BasicText(
                            text = if (data == null) "--" else "%.0f".format(data.totalTurnover),
                            style = TextStyle(
                                fontSize = 22.sp,
                                color = colors.title,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(Modifier.width(3.dp))
                        BasicText(
                            text = "亿",
                            style = TextStyle(fontSize = 11.sp, color = colors.summary),
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleTemp() }
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            text = "市场温度",
                            style = TextStyle(fontSize = 10.sp, color = colors.summary),
                        )
                        if (tempPinned) {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        BasicText(
                            text = if (data == null) "--" else "${data.heat.toInt()}°",
                            style = TextStyle(
                                fontSize = 22.sp,
                                color = heatTone(data?.heat ?: 50f),
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(Modifier.width(4.dp))
                        BasicText(
                            text = data?.heat?.let { heatLabel(it) } ?: "",
                            style = TextStyle(
                                fontSize = 11.sp,
                                color = heatTone(data?.heat ?: 50f),
                            ),
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (countPinned) colors.accent.copy(alpha = 0.10f)
                        else colors.title.copy(alpha = 0.035f)
                    )
                    .clickable { onToggleCount() }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            text = "涨跌家数",
                            style = TextStyle(fontSize = 10.sp, color = colors.summary),
                        )
                        Spacer(Modifier.weight(1f))
                        BasicText(
                            text = if (countPinned) "已上胶囊 · 点击取消" else "点击上胶囊",
                            style = TextStyle(
                                fontSize = 9.5.sp,
                                color = if (countPinned) colors.accent
                                else colors.summary.copy(alpha = 0.55f),
                            ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        BasicText(
                            text = "涨 ${data?.upCount ?: "--"}",
                            style = TextStyle(
                                fontSize = 15.sp,
                                color = UpRed,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(Modifier.width(12.dp))
                        BasicText(
                            text = "跌 ${data?.downCount ?: "--"}",
                            style = TextStyle(
                                fontSize = 15.sp,
                                color = DownGreen,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    if (data != null && data.upCount + data.downCount > 0) {
                        Spacer(Modifier.height(7.dp))
                        UpDownBar(data.upCount, data.downCount)
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            text = "主力净流入",
                            style = TextStyle(fontSize = 10.sp, color = colors.summary),
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicText(
                            text = if (data == null) "--" else "%.1f 亿".format(data.mainInflow),
                            style = TextStyle(
                                fontSize = 12.sp,
                                color = if ((data?.mainInflow ?: 0f) >= 0f) UpRed else DownGreen,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpDownBar(up: Int, down: Int) {
    val total = (up + down).coerceAtLeast(1)
    val ratio = up.toFloat() / total
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(5.dp)
    ) {
        val h = size.height
        drawRoundRect(
            color = DownGreen.copy(alpha = 0.55f),
            size = Size(size.width, h),
            cornerRadius = CornerRadius(h / 2f),
        )
        drawRoundRect(
            color = UpRed.copy(alpha = 0.75f),
            size = Size(size.width * ratio, h),
            cornerRadius = CornerRadius(h / 2f),
        )
    }
}

// ============ 异动监测 ============
@Composable
private fun AlertCard(
    colors: CouiPageColors,
    enabled: Boolean,
    selectedCode: String,
    onSelectCode: (String) -> Unit,
    thresholdText: String,
    onThresholdChange: (String) -> Unit,
    onToggle: () -> Unit,
) {
    Group(colors = colors) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "指数异动监测",
                    style = TextStyle(
                        fontSize = 14.sp,
                        color = colors.title,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (enabled) colors.accent.copy(alpha = 0.14f)
                            else colors.title.copy(alpha = 0.055f)
                        )
                        .clickable { onToggle() }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    BasicText(
                        text = if (enabled) "监测中" else "开启",
                        style = TextStyle(
                            fontSize = 11.sp,
                            color = if (enabled) colors.accent else colors.summary,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            // 监测标的：沪指 / 创业板 / 科创50
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "沪指" to "sh000001",
                    "创业板" to "sz399006",
                    "科创50" to "sh000688",
                ).forEach { (label, code) ->
                    val active = code == selectedCode
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                if (active) colors.accent.copy(alpha = 0.14f)
                                else colors.title.copy(alpha = 0.05f)
                            )
                            .clickable { onSelectCode(code) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = label,
                            style = TextStyle(
                                fontSize = 11.5.sp,
                                color = if (active) colors.accent else colors.summary,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "5 分钟内波动超过",
                    style = TextStyle(fontSize = 11.5.sp, color = colors.summary),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .width(58.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.title.copy(alpha = 0.06f))
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    BasicTextField(
                        value = thresholdText,
                        onValueChange = { input ->
                            onThresholdChange(
                                input.filter { it.isDigit() || it == '.' }.take(4)
                            )
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 12.5.sp,
                            color = colors.title,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                Spacer(Modifier.width(6.dp))
                BasicText(
                    text = "% 时自动上胶囊",
                    style = TextStyle(fontSize = 11.5.sp, color = colors.summary),
                )
            }
            Spacer(Modifier.height(6.dp))
            BasicText(
                text = "静默提醒，不响铃不震动；需 App 在前台运行",
                style = TextStyle(
                    fontSize = 9.5.sp,
                    color = colors.summary.copy(alpha = 0.55f),
                ),
            )
        }
    }
}

// ============ 热门板块 ============
@Composable
private fun SectorCard(sectors: List<SectorItem>?, colors: CouiPageColors) {
    Group(colors = colors) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "热门板块",
                    style = TextStyle(
                        fontSize = 14.sp,
                        color = colors.title,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = "申万二级 · 按涨幅",
                    style = TextStyle(
                        fontSize = 9.5.sp,
                        color = colors.summary.copy(alpha = 0.6f),
                    ),
                )
            }
            Spacer(Modifier.height(11.dp))

            val list = sectors.orEmpty()
            if (list.isEmpty()) {
                BasicText(
                    text = "读取中…",
                    style = TextStyle(fontSize = 11.5.sp, color = colors.summary),
                )
            } else {
                list.chunked(3).forEachIndexed { rowIndex, rowItems ->
                    if (rowIndex > 0) Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { item ->
                            SectorCell(item, colors, Modifier.weight(1f))
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectorCell(item: SectorItem, colors: CouiPageColors, modifier: Modifier) {
    val tone = if (item.changePct >= 0f) UpRed else DownGreen
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                tone.copy(alpha = if (colors.background.luminance() > 0.5f) 0.055f else 0.10f)
            )
            .padding(horizontal = 9.dp, vertical = 8.dp)
    ) {
        BasicText(
            text = item.name,
            style = TextStyle(
                fontSize = 11.sp,
                color = colors.title,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        BasicText(
            text = pct(item.changePct),
            style = TextStyle(
                fontSize = 13.sp,
                color = tone,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(Modifier.height(3.dp))
        BasicText(
            text = item.leaderName,
            style = TextStyle(
                fontSize = 9.sp,
                color = colors.summary.copy(alpha = 0.8f),
            ),
            maxLines = 1,
        )
        BasicText(
            text = pct(item.leaderPct),
            style = TextStyle(fontSize = 9.5.sp, color = tone.copy(alpha = 0.9f)),
        )
    }
}

// ============ 外观设置 ============
@Composable
private fun ThemeCard(colors: CouiPageColors) {
    val ctx = LocalContext.current
    val on = UiConfig.followWallpaper
    val supported = WallpaperPalette.supported()

    Group(colors = colors) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = "跟随壁纸配色",
                    style = TextStyle(
                        fontSize = 13.5.sp,
                        color = colors.title,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = if (supported) "卡片与强调色取系统壁纸主题色"
                    else "当前系统不支持壁纸取色（需 Android 12+）",
                    style = TextStyle(
                        fontSize = 9.5.sp,
                        color = colors.summary.copy(alpha = 0.6f),
                    ),
                )
            }
            Box(
                Modifier
                    .width(44.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        when {
                            !supported -> colors.title.copy(alpha = 0.06f)
                            on -> colors.accent
                            else -> colors.title.copy(alpha = 0.12f)
                        }
                    )
                    .clickable(enabled = supported) { UiConfig.save(ctx, !on) },
            ) {
                Box(
                    Modifier
                        .padding(3.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .align(if (on) Alignment.CenterEnd else Alignment.CenterStart)
                )
            }
        }
    }
}

// ============ 更新入口 ============
@Composable
private fun UpdateRow(colors: CouiPageColors) {
    var show by remember { mutableStateOf(false) }

    Group(colors = colors) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { show = true }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = "检查更新",
                    style = TextStyle(
                        fontSize = 13.5.sp,
                        color = colors.title,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = "当前 v" + BuildConfig.VERSION_NAME,
                    style = TextStyle(fontSize = 9.5.sp, color = colors.summary.copy(alpha = 0.6f)),
                )
            }
            BasicText(
                text = "›",
                style = TextStyle(fontSize = 18.sp, color = colors.summary.copy(alpha = 0.5f)),
            )
        }
    }

    if (show) {
        UpdateSheet { show = false }
    }
}

// ============ 说明 ============
@Composable
private fun DataNote(colors: CouiPageColors) {
    Column(Modifier.padding(horizontal = 22.dp)) {
        BasicText(
            text = "数据说明",
            style = TextStyle(
                fontSize = 10.5.sp,
                color = colors.summary.copy(alpha = 0.8f),
                fontWeight = FontWeight.Medium,
            ),
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = "指数、分时与成交额：腾讯行情　·　涨跌家数：东方财富 / ashareapi　·　主力净流入：东方财富　·　市场温度：财联社首页",
            style = TextStyle(
                fontSize = 10.sp,
                color = colors.summary.copy(alpha = 0.55f),
                lineHeight = 15.sp,
            ),
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = "热门板块：腾讯板块榜按涨幅前 6（含领涨股）",
            style = TextStyle(
                fontSize = 10.sp,
                color = colors.summary.copy(alpha = 0.55f),
                lineHeight = 15.sp,
            ),
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = "涨停/跌停家数、北向资金、龙虎榜无公开接口，故不展示（不做估算）。",
            style = TextStyle(
                fontSize = 10.sp,
                color = colors.summary.copy(alpha = 0.55f),
                lineHeight = 15.sp,
            ),
        )
    }
}

private fun heatTone(heat: Float): Color = when {
    heat < 20f -> Color(0xFF4AA8C8)
    heat < 40f -> Color(0xFF5B8DEF)
    heat < 60f -> Color(0xFFE0A03C)
    heat < 80f -> Color(0xFFE07A3C)
    else -> Color(0xFFE0403A)
}

private fun heatLabel(heat: Float): String = when {
    heat < 20f -> "极冷"
    heat < 40f -> "偏冷"
    heat < 60f -> "中性"
    heat < 80f -> "偏热"
    else -> "过热"
}

private fun signed(v: Float): String = (if (v >= 0) "+" else "") + "%.2f".format(v)

private fun pct(v: Float): String = (if (v >= 0) "+" else "") + "%.2f%%".format(v)

@Composable
private fun SearchGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val sw = 1.9.dp.toPx()
        drawCircle(
            color = color,
            radius = size.minDimension * 0.33f,
            center = Offset(size.width * 0.42f, size.height * 0.42f),
            style = Stroke(width = sw),
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.66f, size.height * 0.66f),
            end = Offset(size.width * 0.92f, size.height * 0.92f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
    }
}
