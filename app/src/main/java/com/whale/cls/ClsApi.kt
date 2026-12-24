package com.whale.cls

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Calendar

/** 一条财联社电报 */
data class Telegraph(
    val id: Long,
    val content: String,
    val title: String,
    val ctime: Long,
    val level: String,
    val bold: Boolean,
    val subjects: List<String>,
    val stocks: List<String>,
    val readingNum: Int,
    val images: List<String>,
    val commentNum: Int = 0,
) {
    /** 重要电报：A/B 级或编辑加红 */
    val isImportant: Boolean get() = level == "A" || level == "B" || bold

    /** 公告体：以【标题】开头且带标题字段 */
    val isAnnouncement: Boolean
        get() = subjects.any { it.contains("公告") } ||
            (content.startsWith("【") && title.isNotEmpty())

    fun hasSubject(keyword: String): Boolean =
        subjects.any { it.contains(keyword, ignoreCase = true) }

    val displayText: String
        get() = when {
            title.isEmpty() -> content
            content.startsWith("【$title】") -> content
            else -> "【$title】$content"
        }
}

data class SearchResult(val total: Int, val items: List<Telegraph>)

/** 大盘指数快照 */
data class IndexQuote(val name: String, val price: Float, val changePct: Float)

/** 市场温度快照 */
data class MarketSnapshot(
    val heat: Float,
    val indices: List<IndexQuote>,
    val updatedAt: Long,
) {
    /** 温度档位描述 */
    val label: String
        get() = when {
            heat < 20f -> "极冷"
            heat < 40f -> "偏冷"
            heat < 60f -> "中性"
            heat < 80f -> "偏热"
            else -> "过热"
        }
}

/** 行情页单张指数卡 */
data class IndexCard(
    val code: String,
    val name: String,
    val price: Float,
    val change: Float,
    val changePct: Float,
    val spark: List<Float>,
    val positive: Boolean,
)

/** 热门板块条目 */
data class SectorItem(
    val name: String,
    val changePct: Float,
    val leaderName: String,
    val leaderPct: Float,
)

/** 行情页总览（均为真实可得数据，无估算） */
data class MarketOverview(
    val cards: List<IndexCard>,
    val totalTurnover: Float,
    val heat: Float,
    val upCount: Int,
    val downCount: Int,
    val mainInflow: Float,
    val sectors: List<SectorItem>,
    val updatedAt: Long,
)

/** 一条评论（子回复复用同一结构，replyTo 为被回复者昵称） */
data class Comment(
    val id: Long,
    val name: String,
    val region: String,
    val time: Long,
    val content: String,
    val zan: Int,
    val replyCount: Int,
    val replyTo: String = "",
)

object ClsApi {

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val BASE_QUERY = "app=CailianpressWeb&os=web&sv=8.4.6"

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    /** 财联社签名：md5(sha1(排序后的 query)) */
    private fun sign(query: String): String {
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest(query.toByteArray(Charsets.UTF_8)).toHex()
        return MessageDigest.getInstance("MD5")
            .digest(sha1.toByteArray(Charsets.UTF_8)).toHex()
    }

    /**
     * 拉取电报列表。
     * @param category 财联社官方频道："全部"=""、"加红"=red、"公司"=announcement、
     *                 "看盘"=watch、"港美股"=hk_us、"基金"=fund、"提醒"=remind
     * @param lastTime 游标（上一页最后一条的 ctime），null 表示从最新开始
     * 注意：refresh_type 必须恒为 1，last_time 才会被服务端认作游标；
     * 传 0 时服务端会静默忽略分页参数、永远返回最新一页（这曾导致列表像快照）。
     */
    suspend fun fetch(
        category: String = "",
        lastTime: Long? = null,
        rn: Int = 20,
    ): List<Telegraph> =
        withContext(Dispatchers.IO) {
            val params = linkedMapOf(
                "app" to "CailianpressWeb",
                "category" to category,
                "last_time" to (lastTime?.toString() ?: ""),
                "os" to "web",
                "refresh_type" to "1",
                "rn" to rn.toString(),
                "sv" to "8.4.6",
            )
            val query = params.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }
            val url = "https://www.cls.cn/v1/roll/get_roll_list?$query&sign=${sign(query)}"
            val raw = httpGet(url) ?: return@withContext emptyList()
            parseRoll(raw)
        }

    /** 全站搜索历史电报 */
    suspend fun search(keyword: String, lastTime: Long? = null): SearchResult =
        withContext(Dispatchers.IO) {
            val url = "https://www.cls.cn/api/csw?$BASE_QUERY&sign=${sign(BASE_QUERY)}"
            val body = JSONObject().apply {
                put("lastTime", lastTime ?: (System.currentTimeMillis() / 1000))
                put("keyword", keyword)
                put("category", "")
            }.toString()
            val raw = httpPost(url, body) ?: return@withContext SearchResult(0, emptyList())
            parseSearch(raw)
        }

    /** 拉取某条电报的评论 */
    suspend fun comments(articleId: Long, sortType: Int = 0): List<Comment> =
        withContext(Dispatchers.IO) {
            val query = "articleid=$articleId&os=web&refresh_type=0&rn=200&sortType=$sortType&sv=8.4.6"
            val url = "https://api3.cls.cn/v2/comment/get_list?$query&sign=${sign(query)}"
            val raw = httpGet(url, "https://api3.cls.cn/share/article/$articleId")
                ?: return@withContext emptyList()
            parseComments(raw)
        }

    /**
     * 拉取某条评论下的子回复。
     *
     * 实测：/v2/comment/get_list 只要带上 pid 参数（值随意），服务端就会为每条一级评论
     * 内联返回 reply_comment 数组，且是**完整**的（长度与 comment_num 一致，不截断）。
     * 不带 pid 时该字段不出现。签名串需按 key 排序，pid 排在 os 之后：
     * articleid=..&os=..&pid=..&refresh_type=..&rn=..&sortType=..&sv=..
     *
     * 一次请求会把整篇电报的所有回复都带回来，所以按 articleId 缓存 3 分钟，
     * 同篇电报里连续展开多条评论不会重复打网络。解析失败返回空列表。
     */
    suspend fun replies(articleId: Long, parentId: Long): List<Comment> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            synchronized(replyCache) {
                val hit = replyCache[articleId]
                if (hit != null && now - hit.at < REPLY_TTL) {
                    hit.map[parentId]?.let { return@withContext it }
                }
            }
            val params = linkedMapOf(
                "articleid" to articleId.toString(),
                "os" to "web",
                "pid" to parentId.toString(),
                "refresh_type" to "0",
                "rn" to "200",
                "sortType" to "0",
                "sv" to "8.4.6",
            )
            val query = params.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }
            val url = "https://api3.cls.cn/v2/comment/get_list?$query&sign=${sign(query)}"
            val raw = httpGet(url, "https://api3.cls.cn/share/article/$articleId")
                ?: return@withContext emptyList()
            val map = parseReplyMap(raw) ?: return@withContext emptyList()
            synchronized(replyCache) {
                if (replyCache.size >= 8) {
                    replyCache.minByOrNull { it.value.at }?.let { replyCache.remove(it.key) }
                }
                replyCache[articleId] = ReplyCacheEntry(now, map)
            }
            map[parentId].orEmpty()
        }

    private class ReplyCacheEntry(val at: Long, val map: Map<Long, List<Comment>>)

    private val replyCache = HashMap<Long, ReplyCacheEntry>()

    private const val REPLY_TTL = 180_000L

    private fun httpGet(
        url: String,
        referer: String = "https://www.cls.cn/telegraph",
    ): String? = request(url, null, referer)

    /**
     * 金十快讯（A 股相关）。
     *
     * 走 flash.jin10.com 的公开接口，按 remark 里的股票代码（.SZ/.SH/.BJ）筛选，
     * 精确度远高于关键词匹配：公司公告、板块异动都能命中，也不会混进美股。
     * VIP 锁定内容（data.lock）正文为空，直接跳过。
     */
    /**
     * 金十快讯（A 股相关）。
     *
     * 金十原始流里 A 股只占一成左右，单页 20 条常筛出 2~3 条。
     * 这里连续翻 [maxPages] 页，凑够 [target] 条就停，避免列表太短。
     * 筛选依据是 remark 里的股票代码（.SZ/.SH/.BJ），比关键词准；
     * data.lock 为 true 的是 VIP 内容，正文为空，直接跳过。
     */
    suspend fun jin10Flash(
        maxTime: String? = null,
        target: Int = 12,
        maxPages: Int = 4,
    ): List<Telegraph> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Telegraph>()
        val seen = mutableSetOf<Long>()
        var cursor = maxTime
        var pages = 0

        while (pages < maxPages && out.size < target) {
            val url = buildString {
                append("https://flash-api.jin10.com/get_flash_list?channel=-8200&vip=1")
                if (!cursor.isNullOrBlank()) {
                    append("&max_time=")
                    append(java.net.URLEncoder.encode(cursor, "UTF-8"))
                }
            }
            val raw = jin10Request(url)
            if (raw.isNullOrBlank()) break
            pages++

            var lastTime = ""
            runCatching {
                val arr = org.json.JSONObject(raw).optJSONArray("data") ?: return@runCatching
                if (arr.length() == 0) return@runCatching

                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val t = o.optString("time")
                    if (t.isNotBlank()) lastTime = t
                    if (out.size >= target) continue

                    val d = o.optJSONObject("data") ?: continue
                    if (d.optBoolean("lock")) continue

                    val names = mutableListOf<String>()
                    val remarks = o.optJSONArray("remark")
                    if (remarks != null) {
                        for (j in 0 until remarks.length()) {
                            val r = remarks.optJSONObject(j) ?: continue
                            val sym = r.optString("symbol")
                            if (Regex("\\.(SZ|SH|BJ)$", RegexOption.IGNORE_CASE).containsMatchIn(sym)) {
                                val nm = r.optString("title")
                                if (nm.isNotBlank()) names += nm
                            }
                        }
                    }
                    if (names.isEmpty()) continue

                    var text = d.optString("content").trim()
                    if (text.isBlank()) text = d.optString("title").trim()
                    if (text.isBlank()) continue
                    text = text.replace(Regex("<[^>]+>"), "").trim()

                    val idStr = o.optString("id")
                    val id = idStr.takeLast(13).toLongOrNull() ?: idStr.hashCode().toLong()
                    if (!seen.add(id)) continue

                    out += Telegraph(
                        id = id,
                        content = text,
                        title = "",
                        ctime = parseJin10Time(t),
                        level = if (o.optInt("important") > 0) "A" else "C",
                        bold = false,
                        subjects = emptyList(),
                        stocks = names.distinct(),
                        readingNum = 0,
                        images = emptyList(),
                        commentNum = 0,
                    )
                }
            }

            if (lastTime.isBlank() || lastTime == cursor) break
            cursor = lastTime
        }
        out
    }

    private fun parseJin10Time(s: String): Long = runCatching {
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA)
            .parse(s)?.time?.div(1000) ?: 0L
    }.getOrDefault(0L)

    /** 秒级时间戳转回金十的 max_time 格式 */
    fun tsToJin10(ts: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA)
            .format(java.util.Date(ts * 1000))

    private fun jin10Request(url: String): String? {
        var conn: java.net.HttpURLConnection? = null
        return try {
            conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Referer", "https://flash.jin10.com/")
                setRequestProperty("x-app-id", "bVBF4FyRTn5NJF5n")
                setRequestProperty("x-version", "1.0.0")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /**
     * 市场温度 + 三大指数。
     * 温度取自财联社首页「看盘」区块渲染出的官方热度值（形如「市场热度：11.0°」），
     * 指数走腾讯行情（财联社未开放指数接口）。
     */
    suspend fun marketSnapshot(): MarketSnapshot = withContext(Dispatchers.IO) {
        val heat = runCatching {
            val html = request("https://www.cls.cn/", null, "https://www.cls.cn/")
            Regex("市场热度[：:]\\s*<[^>]*>([\\d.]+)°").find(html.orEmpty())
                ?.groupValues?.getOrNull(1)?.toFloatOrNull()
        }.getOrNull() ?: 0f

        val indices = runCatching {
            val raw = request(
                "https://qt.gtimg.cn/q=sh000001,sz399001,sz399006",
                null,
                "https://gu.qq.com/",
                Charset.forName("GBK"),
            )
            raw.orEmpty().lineSequence().mapNotNull { line ->
                val payload = Regex("v_\\w+=\"([^\"]*)\"").find(line)?.groupValues?.getOrNull(1)
                    ?: return@mapNotNull null
                val p = payload.split("~")
                if (p.size < 33) return@mapNotNull null
                val name = p[1].removePrefix("指数")
                IndexQuote(
                    name = name,
                    price = p[3].toFloatOrNull() ?: 0f,
                    changePct = p[32].toFloatOrNull() ?: 0f,
                )
            }.toList()
        }.getOrDefault(emptyList())

        MarketSnapshot(heat, indices, System.currentTimeMillis() / 1000)
    }

    private fun httpPost(url: String, body: String): String? = request(url, body)

    private fun request(
        url: String,
        body: String?,
        referer: String = "https://www.cls.cn/telegraph",
        charset: Charset = Charsets.UTF_8,
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Referer", referer)
                setRequestProperty("Accept", "application/json, text/plain, */*")
                setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
                if (body == null) {
                    requestMethod = "GET"
                } else {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            if (conn.responseCode != 200) return null
            conn.inputStream.bufferedReader(charset).use { it.readText() }
        } catch (t: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * 行情总览：上证 / 创业板 / 科创50 三大指数 + 分时走势 + 两市成交额 + 财联社市场温度。
     * 指数与分时来自腾讯行情，成交额为沪市 + 深市相加（单位换算成亿元）。
     */
    suspend fun marketOverview(): MarketOverview = withContext(Dispatchers.IO) {
        val quoteRaw = request(
            "https://qt.gtimg.cn/q=sh000001,sz399001,sz399006,sh000688,bj899050",
            null,
            "https://gu.qq.com/",
            Charset.forName("GBK"),
        ).orEmpty()

        val fields = linkedMapOf<String, List<String>>()
        quoteRaw.lineSequence().forEach { line ->
            val m = Regex("v_(\\w+)=\"([^\"]*)\"").find(line) ?: return@forEach
            fields[m.groupValues[1]] = m.groupValues[2].split("~")
        }

        fun f(code: String, i: Int): Float =
            fields[code]?.getOrNull(i)?.toFloatOrNull() ?: 0f

        // 腾讯行情第 37 位为指数成交额（万元），沪 + 深 + 北合计作为两市成交额

        val cards = listOf(
            "sh000001" to "上证",
            "sz399006" to "创业板",
            "sh000688" to "科创50",
        ).map { (code, short) ->
            IndexCard(
                code = code,
                name = short,
                price = f(code, 3),
                change = f(code, 31),
                changePct = f(code, 32),
                spark = sparkline(code),
                positive = f(code, 32) >= 0f,
            )
        }

        val heat = runCatching {
            val html = request("https://www.cls.cn/", null, "https://www.cls.cn/")
            Regex("市场热度[：:]\\s*<[^>]*>([\\d.]+)°").find(html.orEmpty())
                ?.groupValues?.getOrNull(1)?.toFloatOrNull()
        }.getOrNull() ?: 0f

        // 全市场涨跌家数 / 成交额 / 主力净流入：优先东方财富，沪 + 深 + 北三市相加
        // f104/f105/f106 = 该市场全部个股的 涨/跌/平 家数（不是成分股）
        // f6 = 成交额（元），f62 = 主力净流入（元）
        val emRaw = request(
            "https://push2.eastmoney.com/api/qt/ulist.np/get" +
                "?secids=1.000001,0.399001,0.899050" +
                "&fields=f6,f62,f104,f105,f106&fltt=2&invt=2",
            null,
            "https://quote.eastmoney.com/",
        ).orEmpty()

        var up = 0
        var down = 0
        var emTurnoverYuan = 0.0
        var inflowYuan = 0.0
        var emOk = false

        runCatching {
            val arr = JSONObject(emRaw).getJSONObject("data").getJSONArray("diff")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                up += o.optInt("f104", 0)
                down += o.optInt("f105", 0)
                emTurnoverYuan += o.optDouble("f6", 0.0)
                inflowYuan += o.optDouble("f62", 0.0)
            }
            emOk = up + down > 0
        }

        // 东财 push2 在部分网络出口会被拦，此时用 ashareapi 当期涨跌分布兜底（沪深口径）
        if (!emOk) {
            val widthRaw = request(
                "https://api.ashareapi.com/v1/changedist",
                null,
                "https://ashareapi.com/",
            ).orEmpty()
            runCatching {
                val row = JSONObject(widthRaw).optJSONArray("structured")?.optJSONObject(0)
                if (row != null) {
                    up = row.optString("上涨").toIntOrNull() ?: 0
                    down = row.optString("下跌").toIntOrNull() ?: 0
                }
            }
        }

        // 成交额优先腾讯沪 + 深 + 北（与指数同源，不依赖东财），东财作兜底
        val tencentTurnoverYuan = listOf("sh000001", "sz399001", "bj899050")
            .sumOf { f(it, 37).toDouble() * 10_000.0 }
        val turnoverYuan = if (tencentTurnoverYuan > 0) tencentTurnoverYuan else emTurnoverYuan

        // 热门板块：腾讯申万二级板块榜，只取名称/涨幅/领涨股，不再做家数汇总（板块间有重叠）
        val sectorRaw = request(
            "http://proxy.finance.qq.com/cgi/cgi-bin/rank/pt/getRank" +
                "?board_type=hy2&sort_type=priceRatio&direct=down&offset=0&count=200",
            null,
            "http://gu.qq.com/",
        ).orEmpty()

        val sectors = ArrayList<SectorItem>(6)
        runCatching {
            val arr = JSONObject(sectorRaw)
                .getJSONObject("data")
                .getJSONArray("rank_list")
            for (i in 0 until arr.length()) {
                if (sectors.size >= 6) break
                val o = arr.getJSONObject(i)
                val lzg = o.optJSONObject("lzg")
                sectors += SectorItem(
                    name = o.optString("name"),
                    changePct = o.optString("zdf").toFloatOrNull() ?: 0f,
                    leaderName = lzg?.optString("name").orEmpty(),
                    leaderPct = lzg?.optString("zdf")?.toFloatOrNull() ?: 0f,
                )
            }
        }

        MarketOverview(
            cards = cards,
            totalTurnover = (turnoverYuan / 100_000_000.0).toFloat(),
            heat = heat,
            upCount = up,
            downCount = down,
            mainInflow = (inflowYuan / 100_000_000.0).toFloat(),
            sectors = sectors,
            updatedAt = System.currentTimeMillis() / 1000,
        )
    }

    /** 分时价格序列，用于指数卡里的迷你走势 */
    private fun sparkline(code: String): List<Float> {
        val raw = request(
            "https://web.ifzq.gtimg.cn/appstock/app/minute/query?code=$code",
            null,
            "https://gu.qq.com/",
        ) ?: return emptyList()
        return runCatching {
            val arr = JSONObject(raw)
                .getJSONObject("data")
                .getJSONObject(code)
                .getJSONObject("data")
                .getJSONArray("data")
            (0 until arr.length()).mapNotNull { i ->
                arr.optString(i).split(" ").getOrNull(1)?.toFloatOrNull()
            }
        }.getOrDefault(emptyList())
    }

    private fun parseRoll(raw: String): List<Telegraph> {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        if (root.optInt("errno", -1) != 0) return emptyList()
        val arr = root.optJSONObject("data")?.optJSONArray("roll_data") ?: return emptyList()
        val out = ArrayList<Telegraph>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optInt("is_ad", 0) == 1) continue
            out += Telegraph(
                id = o.optLong("id"),
                content = clean(o.optString("content")),
                title = clean(o.optString("title")),
                ctime = o.optLong("ctime"),
                level = o.optString("level", "C"),
                bold = o.optInt("bold", 0) == 1,
                subjects = o.optJSONArray("subjects").stringList("subject_name"),
                stocks = o.optJSONArray("stock_list").stringList("name"),
                readingNum = o.optInt("reading_num", 0),
                images = o.optJSONArray("imgs").imageUrls(),
                commentNum = o.optInt("comment_num", 0),
            )
        }
        return out
    }

    private fun parseSearch(raw: String): SearchResult {
        val root = runCatching { JSONObject(raw) }.getOrNull()
            ?: return SearchResult(0, emptyList())
        val total = root.optInt("total", 0)
        val arr = root.optJSONArray("list") ?: return SearchResult(total, emptyList())
        val out = ArrayList<Telegraph>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optLong("id")
            if (id == 0L) continue
            out += Telegraph(
                id = id,
                content = clean(o.optString("content")),
                title = clean(o.optString("title")),
                ctime = o.optLong("ctime"),
                level = "C",
                bold = false,
                subjects = emptyList(),
                stocks = emptyList(),
                readingNum = 0,
                images = emptyList(),
            )
        }
        return SearchResult(total, out)
    }

    private fun parseComments(raw: String): List<Comment> {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        if (root.optInt("errno", -1) != 0) return emptyList()
        val data = root.optJSONObject("data") ?: return emptyList()
        val arr = data.optJSONArray("list") ?: return emptyList()
        val out = ArrayList<Comment>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val content = clean(o.optString("content")).trim()
            if (content.isEmpty()) continue
            out += Comment(
                id = o.optLong("id"),
                name = o.optString("name"),
                region = o.optString("region"),
                time = o.optLong("time"),
                content = content,
                zan = o.optInt("zan", 0),
                replyCount = o.optInt("comment_num", 0),
            )
        }
        return out
    }

    /**
     * 解析带 reply_comment 的评论列表，产出 父评论id -> 子回复列表。
     * 子回复的 org_user 是被回复者：回复楼主属于默认语境，不显示 @；回复他人则带上昵称。
     */
    private fun parseReplyMap(raw: String): Map<Long, List<Comment>>? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (root.optInt("errno", -1) != 0) return null
        val arr = root.optJSONObject("data")?.optJSONArray("list") ?: return null
        val out = HashMap<Long, List<Comment>>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val parentId = o.optLong("id")
            if (parentId <= 0L) continue
            val owner = o.optString("name")
            val rc = o.optJSONArray("reply_comment") ?: continue
            val list = ArrayList<Comment>(rc.length())
            for (j in 0 until rc.length()) {
                val r = rc.optJSONObject(j) ?: continue
                val content = clean(r.optString("content")).trim()
                if (content.isEmpty()) continue
                val to = r.optJSONObject("org_user")?.optString("name").orEmpty()
                list += Comment(
                    id = r.optLong("id"),
                    name = r.optString("name"),
                    region = r.optString("region"),
                    time = r.optLong("time"),
                    content = content,
                    zan = r.optInt("zan", 0),
                    replyCount = r.optInt("comment_num", 0),
                    replyTo = if (to.isNotBlank() && to != owner) to else "",
                )
            }
            if (list.isNotEmpty()) out[parentId] = list
        }
        // 兜底：若服务端改成扁平返回子回复（pid 指向父评论），按 pid 归拢
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pid = o.optLong("pid")
            if (pid <= 0L || out.containsKey(pid)) continue
            val content = clean(o.optString("content")).trim()
            if (content.isEmpty()) continue
            out[pid] = listOf(
                Comment(
                    id = o.optLong("id"),
                    name = o.optString("name"),
                    region = o.optString("region"),
                    time = o.optLong("time"),
                    content = content,
                    zan = o.optInt("zan", 0),
                    replyCount = o.optInt("comment_num", 0),
                )
            )
        }
        return out
    }

    /** 去掉搜索结果里的高亮标签 */
    private fun clean(s: String): String =
        s.replace("<em>", "").replace("</em>", "").trim()

    private fun JSONArray?.stringList(key: String): List<String> {
        val a = this ?: return emptyList()
        val list = ArrayList<String>(a.length())
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val v = o.optString(key)
            if (v.isNotBlank()) list += v
        }
        return list
    }

    private fun JSONArray?.imageUrls(): List<String> {
        val a = this ?: return emptyList()
        val list = ArrayList<String>(a.length())
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val v = o.optString("img").ifBlank { o.optString("url") }
            if (v.isNotBlank()) list += v
        }
        return list
    }
}

/** 时间展示：HH:mm / 昨天 HH:mm / MM-dd HH:mm */
fun formatTime(ctime: Long): String {
    if (ctime <= 0) return ""
    val now = Calendar.getInstance()
    val t = Calendar.getInstance().apply { timeInMillis = ctime * 1000 }
    val hh = "%02d:%02d".format(t.get(Calendar.HOUR_OF_DAY), t.get(Calendar.MINUTE))
    val sameDay = now.get(Calendar.YEAR) == t.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return hh
    val yest = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = yest.get(Calendar.YEAR) == t.get(Calendar.YEAR) &&
        yest.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return "昨天 $hh"
    return "%02d-%02d %s".format(t.get(Calendar.MONTH) + 1, t.get(Calendar.DAY_OF_MONTH), hh)
}

/** 阅读数：4089 -> 4089，12345 -> 1.2万 */
fun formatCount(n: Int): String = when {
    n <= 0 -> ""
    n < 10_000 -> n.toString()
    else -> "%.1f万".format(n / 10_000f)
}
