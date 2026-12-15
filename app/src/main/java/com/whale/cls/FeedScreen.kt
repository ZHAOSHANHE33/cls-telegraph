package com.whale.cls

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import com.itos.coui.layout.Scaffold
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarColors
import com.itos.coui.topappbar.TopAppBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.whale.cls.share.ShareSheet

// ============ 配色 ============
private val RedAccent = Color(0xFFE0403A)
private val GreenDown = Color(0xFF2FA05A)

// ============ 财联社官方频道 ============
data class FeedTab(val label: String, val category: String)

private val FEED_TABS = listOf(
    FeedTab("全部", ""),
    FeedTab("金十", "jin10"),
    FeedTab("加红", "red"),
    FeedTab("公司", "announcement"),
    FeedTab("看盘", "watch"),
    FeedTab("港美股", "hk_us"),
    FeedTab("基金", "fund"),
    FeedTab("提醒", "remind"),
)

// ============ 日期筛选 ============
data class DateTab(val label: String, val startTs: Long, val endTs: Long)

private fun dayStart(daysAgo: Int): Long {
    val c = java.util.Calendar.getInstance()
    c.add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
    c.set(java.util.Calendar.HOUR_OF_DAY, 0)
    c.set(java.util.Calendar.MINUTE, 0)
    c.set(java.util.Calendar.SECOND, 0)
    c.set(java.util.Calendar.MILLISECOND, 0)
    return c.timeInMillis / 1000
}

private fun buildDateTabs(): List<DateTab> {
    val now = System.currentTimeMillis() / 1000
    return listOf(
        DateTab("今天", dayStart(0), now),
        DateTab("昨天", dayStart(1), dayStart(0) - 1),
        DateTab("前天", dayStart(2), dayStart(1) - 1),
        DateTab("近3天", dayStart(2), now),
        DateTab("近7天", dayStart(6), now),
    )
}

@Composable
fun FeedScreen(
    demoItems: List<Telegraph>? = null,
    openSearch: Boolean = false,
    onSearchOpened: () -> Unit = {},
) {
    val dark = isSystemInDarkTheme()
    val colors = WallpaperPalette.colors(LocalContext.current, dark)
        ?: CouiPageDefaults.themeColors(dark)
    val scope = rememberCoroutineScope()
    val feedState = rememberLazyListState()
    val searchState = rememberLazyListState()
    val focus = remember { FocusRequester() }
    // —— 浏览流 ——
    var pool by remember { mutableStateOf(demoItems.orEmpty()) }
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    var dateIndex by rememberSaveable { mutableStateOf(0) }
    // 每次重组现算：不能 remember，否则「今天」的时间基准会冻结在启动时刻
    val dates = buildDateTabs()
    var loading by remember { mutableStateOf(demoItems == null) }
    var loadingMore by remember { mutableStateOf(false) }
    var feedEnd by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<List<Telegraph>>(emptyList()) }
    var toast by remember { mutableStateOf<String?>(null) }

    // —— 搜索 ——
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Telegraph>>(emptyList()) }
    var searchTotal by remember { mutableStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var searchMore by remember { mutableStateOf(false) }
    var searchEnd by remember { mutableStateOf(false) }

    /** 切换频道或日期：清空旧数据，从最新重新拉取 */
    /** 统一取数：金十频道走 flash-api（按股票代码筛 A 股），其余走财联社 */
    suspend fun page(cat: String, cursor: Long?, rn: Int): List<Telegraph> =
        if (cat == "jin10") ClsApi.jin10Flash(cursor?.let { ClsApi.tsToJin10(it) })
        else ClsApi.fetch(cat, cursor, rn)

    suspend fun reload(showLoading: Boolean) {
        if (showLoading) {
            loading = true
            error = null
        }
        feedEnd = false
        pending = emptyList()
        // 清空后列表项归零，滚动位置会自然回到顶部；
        // 切勿在这里调 scrollToItem ——列表为空时它会一直挂起，导致后面的请求发不出去
        pool = emptyList()

        val tab = FEED_TABS[tabIndex]
        // 现算时间窗，避免沿用旧的时间戳
        val tabs = buildDateTabs()
        val date = tabs.getOrElse(dateIndex) { tabs.first() }

        // 「今天」直接拉最新；只有历史日期才用 endTs 定位
        val first = if (dateIndex == 0) {
            page(tab.category, null, 20)
        } else {
            page(tab.category, date.endTs, 20)
        }
        pool = first.filter { it.ctime <= date.endTs }

        if (showLoading) {
            error = if (first.isEmpty()) "这个频道暂时没有内容" else null
            loading = false
        }
    }

    suspend fun refresh(silent: Boolean) {
        if (dateIndex != 0) return
        if (!silent) {
            loading = true
            error = null
        }
        val tab = FEED_TABS[tabIndex]
        val fresh = page(tab.category, null, 20)
        if (fresh.isEmpty()) {
            if (pool.isEmpty()) error = "没拿到电报，检查网络后重试"
        } else {
            val ids = pool.map { it.id }.toSet()
            val newOnes = fresh.filter { it.id !in ids }
            if (silent) {
                if (newOnes.isNotEmpty()) {
                    // 停留在顶部时直接插入，否则才用浮层提示，避免列表长期停在旧数据
                    if (feedState.firstVisibleItemIndex <= 1) {
                        pool = (newOnes + pool).distinctBy { it.id }
                    } else {
                        pending = (newOnes + pending).distinctBy { it.id }
                    }
                }
            } else {
                pool = (newOnes + pool).distinctBy { it.id }
                pending = emptyList()
                toast = "已更新 · " + formatTime(System.currentTimeMillis() / 1000)
            }
        }
        if (!silent) loading = false
    }

    fun loadMore() {
        if (loadingMore || feedEnd) return
        val cursor = pool.lastOrNull()?.ctime ?: return
        val tab = FEED_TABS[tabIndex]
        val tabs = buildDateTabs()
        val date = tabs.getOrElse(dateIndex) { tabs.first() }
        if (cursor <= date.startTs) {
            feedEnd = true
            return
        }
        scope.launch {
            loadingMore = true
            val more = page(tab.category, cursor, 20)
            val ids = pool.map { it.id }.toSet()
            val add = more.filter {
                it.id !in ids && it.ctime >= date.startTs && it.ctime <= date.endTs
            }
            if (add.isNotEmpty()) pool = pool + add
            if (more.isEmpty() || more.last().ctime <= date.startTs) feedEnd = true
            loadingMore = false
        }
    }

    fun runSearch(keyword: String) {
        val kw = keyword.trim()
        if (kw.isEmpty()) return
        submitted = kw
        results = emptyList()
        searchTotal = 0
        searchEnd = false
        scope.launch {
            searching = true
            val r = ClsApi.search(kw, null)
            results = r.items
            searchTotal = r.total
            searchEnd = r.items.isEmpty()
            searching = false
            searchState.scrollToItem(0)
        }
    }

    fun loadMoreSearch() {
        if (searchMore || searchEnd || submitted.isEmpty()) return
        val cursor = results.lastOrNull()?.ctime ?: return
        scope.launch {
            searchMore = true
            val r = ClsApi.search(submitted, cursor)
            val ids = results.map { it.id }.toSet()
            val add = r.items.filter { it.id !in ids }
            if (add.isEmpty()) searchEnd = true else results = results + add
            if (r.total > 0) searchTotal = r.total
            searchMore = false
        }
    }

    // 切换频道 / 日期时重新拉取
    LaunchedEffect(tabIndex, dateIndex) {
        if (demoItems == null) reload(true)
    }

    // 仅在「今天」轮询新电报（不打断阅读，只攒到 pending）
    LaunchedEffect(tabIndex, dateIndex) {
        if (demoItems != null || dateIndex != 0) return@LaunchedEffect
        while (true) {
            delay(45_000)
            refresh(true)
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2200)
            toast = null
        }
    }

    // 从行情页点搜索图标过来时自动展开搜索
    LaunchedEffect(openSearch) {
        if (openSearch) {
            searchOpen = true
            onSearchOpened()
        }
    }

    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(120)
            runCatching { focus.requestFocus() }
        }
    }

    val feedNearBottom by remember(pool.size, feedEnd) {
        derivedStateOf {
            if (pool.isEmpty() || feedEnd) false
            else {
                val last = feedState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                last >= pool.size - 3
            }
        }
    }
    LaunchedEffect(feedNearBottom, pool.size) {
        if (feedNearBottom) loadMore()
    }

    val searchNearBottom by remember(results.size, searchEnd) {
        derivedStateOf {
            if (results.isEmpty() || searchEnd) false
            else {
                val last = searchState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                last >= results.size - 3
            }
        }
    }
    LaunchedEffect(searchNearBottom, results.size) {
        if (searchNearBottom) loadMoreSearch()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            Column(Modifier.background(colors.background)) {
                TopAppBar(
                    colors = CouiTopAppBarColors(
                        backgroundColor = colors.background,
                        titleColor = colors.title,
                        navigationIconColor = colors.title,
                        actionIconColor = colors.title.copy(alpha = 0.78f),
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(RedAccent)
                            )
                            Spacer(Modifier.width(8.dp))
                            BasicText(text = "电报", style = LocalCouiTextStyle.current)
                        }
                    },
                    actions = {
                        TopIconButton(
                            tint = colors.title.copy(alpha = if (searchOpen) 1f else 0.78f),
                            onClick = {
                                if (searchOpen) {
                                    searchOpen = false
                                    query = ""
                                    submitted = ""
                                    results = emptyList()
                                } else {
                                    searchOpen = true
                                }
                            },
                        ) { c -> SearchIcon(c, Modifier.fillMaxSize()) }
                        TopIconButton(
                            tint = colors.title.copy(alpha = 0.78f),
                            onClick = { scope.launch { refresh(false) } },
                        ) { c -> RefreshIcon(c, Modifier.fillMaxSize()) }
                    },
                )

                // COUI 官方频道条：自带惯性滚动与选中胶囊光效
                if (submitted.isEmpty()) {
                    FilterRow(
                        tabs = FEED_TABS,
                        selected = tabIndex,
                        colors = colors,
                        onSelect = { tabIndex = it },
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            if (searchOpen) {
                SearchField(
                    query = query,
                    focus = focus,
                    colors = colors,
                    onQueryChange = { query = it },
                    onSubmit = { runSearch(query) },
                    onClose = {
                        searchOpen = false
                        query = ""
                        submitted = ""
                        results = emptyList()
                    },
                )
            }

            if (submitted.isEmpty()) {
                DateRow(
                    dates = dates,
                    selected = dateIndex,
                    colors = colors,
                    onSelect = { dateIndex = it },
                )
            } else {
                SearchHeader(
                    keyword = submitted,
                    total = searchTotal,
                    loaded = results.size,
                    colors = colors,
                )
            }

            Box(Modifier.weight(1f)) {
                if (submitted.isNotEmpty()) {
                    when {
                        searching && results.isEmpty() -> LoadingState(colors, "正在搜索历史电报…")
                        results.isEmpty() -> EmptyState(colors, "没搜到「$submitted」相关的电报")
                        else -> LazyColumn(
                            state = searchState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                top = 4.dp,
                                bottom = padding.calculateBottomPadding() + 104.dp,
                            ),
                        ) {
                            items(results, key = { it.id }) { item ->
                                TelegraphCard(item, colors, highlight = submitted)
                            }
                            if (searchMore) item("smore") { LoadingMore(colors) }
                            if (searchEnd && results.isNotEmpty()) {
                                item("send") { ListEnd(colors, "已到底部") }
                            }
                        }
                    }
                } else {
                    when {
                        loading && pool.isEmpty() -> LoadingState(colors, "正在接入电报线路…")
                        error != null && pool.isEmpty() -> ErrorState(colors, error!!) {
                            scope.launch { refresh(false) }
                        }
                        pool.isEmpty() -> EmptyState(colors, "这个频道当天没有电报")
                        else -> LazyColumn(
                            state = feedState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                top = 4.dp,
                                bottom = padding.calculateBottomPadding() + 104.dp,
                            ),
                        ) {
                            items(pool, key = { it.id }) { item ->
                                TelegraphCard(item, colors)
                            }
                            if (loadingMore) item("fmore") { LoadingMore(colors) }
                            if (feedEnd && pool.isNotEmpty()) {
                                item("fend") { ListEnd(colors, "翻到底了") }
                            }
                        }
                    }
                }

                if (pending.isNotEmpty()) {
                    NewBanner(
                        count = pending.size,
                        colors = colors,
                        modifier = Modifier.align(Alignment.TopCenter),
                        onClick = {
                            pool = (pending + pool).distinctBy { it.id }
                            pending = emptyList()
                            scope.launch { feedState.animateScrollToItem(0) }
                        },
                    )
                }

                toast?.let { ToastBar(it, colors, Modifier.align(Alignment.TopCenter)) }
            }
        }
    }
}

// ============ 卡片 ============
@Composable
private fun TelegraphCard(
    item: Telegraph,
    colors: CouiPageColors,
    highlight: String = "",
) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    var comments by remember(item.id) { mutableStateOf<List<Comment>?>(null) }
    var loadingComments by remember(item.id) { mutableStateOf(false) }
    var showShare by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(expanded, item.id) {
        if (expanded && comments == null && !loadingComments) {
            loadingComments = true
            comments = ClsApi.comments(item.id)
            loadingComments = false
        }
    }

    Group(colors = colors) {
        Column(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { expanded = !expanded },
                    onLongClick = { showShare = true },
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = formatTime(item.ctime),
                    style = TextStyle(
                        fontSize = 11.5.sp,
                        color = colors.summary,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                if (item.isImportant) {
                    Spacer(Modifier.width(7.dp))
                    MiniBadge("重要", RedAccent, Color.White)
                }
                if (item.isAnnouncement && !item.isImportant) {
                    Spacer(Modifier.width(7.dp))
                    MiniBadge("公告", colors.accent.copy(alpha = 0.14f), colors.accent)
                }
                Spacer(Modifier.weight(1f))
                if (item.readingNum > 0) {
                    BasicText(
                        text = formatCount(item.readingNum) + " 阅读",
                        style = TextStyle(
                            fontSize = 10.5.sp,
                            color = colors.summary.copy(alpha = 0.72f),
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                BasicText(
                    text = "${item.commentNum} 评论",
                    style = TextStyle(
                        fontSize = 10.5.sp,
                        color = if (item.commentNum > 0) colors.accent.copy(alpha = 0.85f)
                        else colors.summary.copy(alpha = 0.62f),
                    ),
                )
            }

            Spacer(Modifier.height(7.dp))

            BasicText(
                text = if (highlight.isBlank()) AnnotatedString(item.displayText)
                else highlightText(item.displayText, highlight, RedAccent),
                style = TextStyle(
                    fontSize = 14.5.sp,
                    lineHeight = 22.sp,
                    color = colors.title,
                ),
                maxLines = if (expanded) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis,
            )

            if (item.subjects.isNotEmpty()) {
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.subjects.take(3).forEach { s -> SoftTag(s, colors) }
                }
            }

            if (item.stocks.isNotEmpty()) {
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.stocks.take(4).forEach { s -> StockTag(s, colors) }
                }
            }

            if (expanded) {
                Spacer(Modifier.height(11.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.divider)
                )
                Spacer(Modifier.height(9.dp))
                when {
                    loadingComments -> BasicText(
                        text = "评论加载中…",
                        style = TextStyle(fontSize = 11.5.sp, color = colors.summary),
                    )
                    comments.isNullOrEmpty() -> BasicText(
                        text = "暂无评论",
                        style = TextStyle(
                            fontSize = 11.5.sp,
                            color = colors.summary.copy(alpha = 0.7f),
                        ),
                    )
                    else -> Column {
                        comments!!.forEach { c -> CommentRow(c, colors, item.id) }
                    }
                }
            }
        }
    }

    if (showShare) {
        ShareSheet(item) { showShare = false }
    }
}

/** 财联社评论里的 [强] 一类占位符 → emoji */
private val EMOJI_MAP = mapOf(
    "[强]" to "👍",
    "[赞]" to "👍",
    "[微笑]" to "😊",
    "[大笑]" to "😄",
    "[笑哭]" to "😂",
    "[捂脸]" to "🤦",
    "[吃瓜]" to "🍉",
    "[机智]" to "🤔",
    "[思考]" to "🤔",
    "[狗头]" to "🐶",
    "[流泪]" to "😭",
    "[加油]" to "💪",
    "[握手]" to "🤝",
    "[爱心]" to "❤️",
    "[玫瑰]" to "🌹",
    "[鼓掌]" to "👏",
    "[庆祝]" to "🎉",
    "[红包]" to "🧧",
    "[咖啡]" to "☕",
    "[太阳]" to "☀️",
    "[月亮]" to "🌙",
    "[偷笑]" to "😏",
    "[害羞]" to "😊",
    "[得意]" to "😎",
    "[惊讶]" to "😲",
    "[委屈]" to "🥺",
    "[可怜]" to "🥺",
    "[发怒]" to "😡",
    "[撇嘴]" to "😏",
    "[白眼]" to "🙄",
    "[大哭]" to "😭",
    "[奋斗]" to "💪",
    "[疑问]" to "❓",
    "[睡]" to "😴",
    "[晕]" to "😵",
    "[衰]" to "😞",
    "[敲打]" to "🔨",
    "[再见]" to "👋",
    "[擦汗]" to "😓",
    "[抠鼻]" to "🤏",
    "[坏笑]" to "😏",
    "[呲牙]" to "😁",
    "[调皮]" to "😜",
    "[憨笑]" to "😄",
    "[亲亲]" to "😘",
    "[色]" to "😍",
    "[闭嘴]" to "🤐",
)

private fun emojiText(raw: String): String {
    if (!raw.contains('[')) return raw
    var out = raw
    for ((k, v) in EMOJI_MAP) {
        if (out.contains(k)) out = out.replace(k, v)
    }
    return out
}

@Composable
private fun CommentRow(
    c: Comment,
    colors: CouiPageColors,
    articleId: Long,
    depth: Int = 0,
) {
    val isReply = depth > 0
    var open by remember(c.id) { mutableStateOf(false) }
    var kids by remember(c.id) { mutableStateOf<List<Comment>?>(null) }
    var loading by remember(c.id) { mutableStateOf(false) }
    var failed by remember(c.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun toggle() {
        if (open) {
            open = false
            return
        }
        open = true
        if (loading || kids != null) return
        loading = true
        failed = false
        scope.launch {
            val got = ClsApi.replies(articleId, c.id)
            loading = false
            if (got.isEmpty()) failed = true else kids = got
        }
    }

    val avatarSize = if (isReply) 20.dp else 24.dp

    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                start = if (isReply) 2.dp else 0.dp,
                top = if (isReply) 3.5.dp else 5.dp,
                bottom = if (isReply) 3.5.dp else 5.dp,
            )
    ) {
        Box(
            Modifier
                .size(avatarSize)
                .clip(CircleShape)
                .background(avatarColor(c.name)),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = c.name.takeLast(1).uppercase(),
                style = TextStyle(
                    fontSize = if (isReply) 9.5.sp else 10.5.sp,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
        Spacer(Modifier.width(if (isReply) 7.dp else 9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 昵称 + 属地合并成一条可截断文本，只有一个 weight，
                // 时间固定在最右，不会因昵称长短左右漂移
                BasicText(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontSize = if (isReply) 10.5.sp else 11.sp,
                                color = colors.summary,
                                fontWeight = FontWeight.Medium,
                            )
                        ) { append(c.name) }
                        if (c.region.isNotEmpty()) {
                            withStyle(
                                SpanStyle(
                                    fontSize = 9.5.sp,
                                    color = colors.summary.copy(alpha = 0.62f),
                                )
                            ) {
                                append("  ")
                                append(c.region)
                            }
                        }
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                BasicText(
                    text = formatTime(c.time),
                    style = TextStyle(
                        fontSize = 9.5.sp,
                        color = colors.summary.copy(alpha = 0.62f),
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(2.dp))
            val renderedContent = emojiText(c.content)
            BasicText(
                text = if (c.replyTo.isBlank()) AnnotatedString(renderedContent)
                else buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = colors.accent.copy(alpha = 0.9f),
                            fontWeight = FontWeight.Medium,
                        )
                    ) { append("回复 @${c.replyTo}：") }
                    append(renderedContent)
                },
                style = TextStyle(
                    fontSize = if (isReply) 12.5.sp else 13.sp,
                    lineHeight = if (isReply) 18.sp else 19.sp,
                    color = colors.title,
                ),
            )
            if (c.zan > 0) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = "赞 ${c.zan}",
                    style = TextStyle(
                        fontSize = 9.5.sp,
                        color = colors.accent.copy(alpha = 0.7f),
                    ),
                )
            }

            // —— 子回复折叠区（仅一级评论）——
            val kidList = kids
            val showToggle = !isReply && (c.replyCount > 0 || !kidList.isNullOrEmpty())
            if (showToggle) {
                Spacer(Modifier.height(3.dp))
                val label = when {
                    loading -> "回复加载中…"
                    failed -> "回复加载失败，点此重试"
                    open -> "收起回复 ▴"
                    else -> {
                        val n = if (!kidList.isNullOrEmpty()) kidList.size else c.replyCount
                        "查看 $n 条回复 ▾"
                    }
                }
                BasicText(
                    text = label,
                    style = TextStyle(
                        fontSize = 11.sp,
                        color = if (failed) colors.summary.copy(alpha = 0.8f)
                        else colors.accent.copy(alpha = 0.9f),
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { toggle() }
                        .padding(vertical = 3.dp, horizontal = 1.dp),
                )
            }

            if (!isReply && open && !kidList.isNullOrEmpty()) {
                Spacer(Modifier.height(5.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.title.copy(alpha = 0.035f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    kidList.forEach { r -> CommentRow(r, colors, articleId, depth + 1) }
                }
            }
        }
    }
}

private fun avatarColor(name: String): Color {
    val palette = listOf(
        Color(0xFF5B8DEF),
        Color(0xFF7C6CF0),
        Color(0xFF2FA8A0),
        Color(0xFFE08A3C),
        Color(0xFFD45D79),
        Color(0xFF3D8FA8),
    )
    return palette[(name.hashCode() and 0x7FFFFFFF) % palette.size]
}

private fun highlightText(text: String, keyword: String, color: Color): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        val lower = text.lowercase()
        val kw = keyword.lowercase()
        while (i < text.length) {
            val idx = lower.indexOf(kw, i)
            if (idx < 0) {
                append(text.substring(i))
                break
            }
            if (idx > i) append(text.substring(i, idx))
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) {
                append(text.substring(idx, (idx + keyword.length).coerceAtMost(text.length)))
            }
            i = idx + keyword.length
        }
    }

@Composable
private fun MiniBadge(text: String, bg: Color, fg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.5.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(fontSize = 9.5.sp, color = fg, fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun SoftTag(text: String, colors: CouiPageColors) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.title.copy(alpha = 0.055f))
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        BasicText(text = text, style = TextStyle(fontSize = 10.sp, color = colors.summary))
    }
}

@Composable
private fun StockTag(text: String, colors: CouiPageColors) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.accent.copy(alpha = 0.10f))
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontSize = 10.sp,
                color = colors.accent,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

// ============ 筛选条 ============
@Composable
private fun FilterRow(
    tabs: List<FeedTab>,
    selected: Int,
    colors: CouiPageColors,
    onSelect: (Int) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items(tabs.size) { index ->
            val active = index == selected
            val bg by animateColorAsState(
                if (active) colors.accent else colors.title.copy(alpha = 0.05f),
                label = "chipBg",
            )
            val fg by animateColorAsState(
                if (active) Color.White else colors.title.copy(alpha = 0.78f),
                label = "chipFg",
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 13.dp, vertical = 6.5.dp)
            ) {
                BasicText(
                    text = tabs[index].label,
                    style = TextStyle(
                        fontSize = 12.5.sp,
                        color = fg,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DateRow(
    dates: List<DateTab>,
    selected: Int,
    colors: CouiPageColors,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 1.dp, bottom = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dates.forEachIndexed { i, d ->
            val active = i == selected
            Column(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onSelect(i) }
                    .padding(vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = d.label,
                    style = TextStyle(
                        fontSize = 11.5.sp,
                        color = if (active) colors.accent else colors.summary.copy(alpha = 0.8f),
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier
                        .height(2.dp)
                        .width(if (active) 14.dp else 0.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (active) colors.accent else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun SearchHeader(
    keyword: String,
    total: Int,
    loaded: Int,
    colors: CouiPageColors,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "「$keyword」",
            style = TextStyle(
                fontSize = 12.5.sp,
                color = colors.title,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        BasicText(
            text = if (total > 0) "共 $total 条 · 已载 $loaded" else "搜索中…",
            style = TextStyle(fontSize = 11.sp, color = colors.summary),
        )
    }
}

// ============ 搜索框 ============
@Composable
private fun SearchField(
    query: String,
    focus: FocusRequester,
    colors: CouiPageColors,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.title.copy(alpha = 0.055f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchIcon(colors.summary, Modifier.size(15.dp))
        Spacer(Modifier.width(9.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                BasicText(
                    text = "搜历史电报、公司、事件",
                    style = TextStyle(fontSize = 13.sp, color = colors.summary.copy(alpha = 0.65f)),
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = colors.title),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(colors.summary.copy(alpha = 0.2f))
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "×",
                    style = TextStyle(
                        fontSize = 11.sp,
                        color = colors.background,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        BasicText(
            text = "取消",
            style = TextStyle(
                fontSize = 12.sp,
                color = colors.accent,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier.clickable { onClose() },
        )
    }
}

// ============ 提示与状态 ============
@Composable
private fun NewBanner(
    count: Int,
    colors: CouiPageColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.accent)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        BasicText(
            text = "↑ $count 条新电报",
            style = TextStyle(
                fontSize = 12.sp,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun ToastBar(text: String, colors: CouiPageColors, modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.title.copy(alpha = 0.86f))
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(fontSize = 11.5.sp, color = colors.background),
        )
    }
}

@Composable
private fun LoadingState(colors: CouiPageColors, text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PulsingDots(colors.accent)
            Spacer(Modifier.height(12.dp))
            BasicText(
                text = text,
                style = TextStyle(fontSize = 12.5.sp, color = colors.summary),
            )
        }
    }
}

@Composable
private fun PulsingDots(color: Color) {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(620, delayMillis = i * 170),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot$i",
            )
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alpha))
            )
        }
    }
}

@Composable
private fun ErrorState(colors: CouiPageColors, message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = message,
                style = TextStyle(fontSize = 13.sp, color = colors.summary),
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.accent)
                    .clickable { onRetry() }
                    .padding(horizontal = 20.dp, vertical = 9.dp)
            ) {
                BasicText(
                    text = "重试",
                    style = TextStyle(
                        fontSize = 13.sp,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun EmptyState(colors: CouiPageColors, text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(
            text = text,
            style = TextStyle(fontSize = 13.sp, color = colors.summary),
        )
    }
}

@Composable
private fun LoadingMore(colors: CouiPageColors) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "加载中…",
            style = TextStyle(fontSize = 11.5.sp, color = colors.summary),
        )
    }
}

@Composable
private fun ListEnd(colors: CouiPageColors, text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "— $text —",
            style = TextStyle(fontSize = 11.sp, color = colors.summary.copy(alpha = 0.7f)),
        )
    }
}

// ============ 顶栏按钮与图标 ============
@Composable
private fun TopIconButton(
    tint: Color,
    onClick: () -> Unit,
    glyph: @Composable (Color) -> Unit,
) {
    Box(
        Modifier
            .padding(horizontal = 2.dp)
            .size(38.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(17.dp)) { glyph(tint) }
    }
}

@Composable
private fun SearchIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val sw = 1.9.dp.toPx()
        val r = size.minDimension * 0.33f
        drawCircle(
            color = color,
            radius = r,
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

@Composable
private fun RefreshIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val sw = 1.9.dp.toPx()
        val inset = sw * 1.0f
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 285f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        val path = Path().apply {
            moveTo(size.width * 0.70f, size.height * 0.02f)
            lineTo(size.width * 0.99f, size.height * 0.18f)
            lineTo(size.width * 0.68f, size.height * 0.27f)
            close()
        }
        drawPath(path, color)
    }
}
