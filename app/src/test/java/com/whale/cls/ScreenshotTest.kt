package com.whale.cls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.itos.coui.theme.CouiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun feedLight() {
        composeRule.setContent {
            CouiTheme {
                FeedScreen(demoItems = samples())
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/feed_light.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun feedDark() {
        composeRule.setContent {
            CouiTheme {
                FeedScreen(demoItems = samples())
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/screenshots/feed_dark.png")
    }
}

private fun samples(): List<Telegraph> {
    val base = System.currentTimeMillis() / 1000
    return listOf(
        Telegraph(
            id = 1,
            content = "财联社11月18日电，LME伦铜跌幅扩大，现跌3%，最新报12826美元/吨。",
            title = "",
            ctime = base - 60,
            level = "C",
            bold = false,
            subjects = listOf("期货市场情报", "有色金属"),
            stocks = emptyList(),
            readingNum = 4089,
            images = emptyList(),
        ),
        Telegraph(
            id = 2,
            content = "外交部发言人表示，中方注意到有关报道。美方泛化国家安全概念、滥用出口管制，干扰全球半导体产业链稳定，这种做法损人不利己。中方将采取必要措施维护自身合法权益。",
            title = "英伟达停止向中国供应H200芯片 外交部回应",
            ctime = base - 300,
            level = "B",
            bold = true,
            subjects = listOf("半导体芯片", "外交动态"),
            stocks = emptyList(),
            readingNum = 18420,
            images = emptyList(),
        ),
        Telegraph(
            id = 3,
            content = "利通电子公告，公司算力资源均通过合法合规商业渠道获取，与相关方签署的算力服务合同正常履行。截至目前，公司在手算力订单充足，产能利用率维持高位。",
            title = "利通电子：公司算力资源均通过合法合规商业渠道获取",
            ctime = base - 900,
            level = "C",
            bold = false,
            subjects = listOf("A股公告", "算力"),
            stocks = listOf("利通电子", "鸿博股份"),
            readingNum = 2310,
            images = emptyList(),
        ),
        Telegraph(
            id = 4,
            content = "财联社11月18日电，央行今日开展4000亿元中期借贷便利（MLF）操作，中标利率2.00%，与此前持平。本月MLF到期3000亿元，实现净投放1000亿元。",
            title = "",
            ctime = base - 1800,
            level = "C",
            bold = false,
            subjects = listOf("宏观政策", "货币政策"),
            stocks = emptyList(),
            readingNum = 8930,
            images = emptyList(),
        ),
        Telegraph(
            id = 5,
            content = "财联社11月18日电，恒生科技指数涨幅扩大至2.3%，腾讯控股涨超3%，阿里巴巴涨2.8%，美团涨2.1%。南向资金今日净买入超60亿港元。",
            title = "",
            ctime = base - 3600,
            level = "C",
            bold = false,
            subjects = listOf("港股动态", "盘面直播"),
            stocks = listOf("腾讯控股"),
            readingNum = 5120,
            images = emptyList(),
        ),
        Telegraph(
            id = 6,
            content = "财联社11月18日电，国家统计局数据显示，10月份社会消费品零售总额同比增长4.8%，增速比上月加快1.2个百分点。其中，餐饮收入增长5.3%，商品零售增长4.6%。",
            title = "",
            ctime = base - 7200,
            level = "C",
            bold = false,
            subjects = listOf("宏观经济", "消费"),
            stocks = emptyList(),
            readingNum = 3400,
            images = emptyList(),
        ),
    )
}
