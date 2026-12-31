package com.whale.cls

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.chip.ChipTabRow
import com.itos.coui.chip.CouiChipTabItem
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar

/**
 * 根容器：行情 / 信息 两个页面 + 底部悬浮导航 + 电报频道条。
 *
 * 底部导航与频道条都用 COUI 浮动组件，自己建了一个采样源：
 *  - 页面内容挂在 `.couiBackdrop(backdrop)` 上作为源
 *  - NavigationBar / ChipTabRow 是兄弟节点，消费该源做实时模糊
 * 两者必须保持兄弟关系，否则会自采样（见官方 backdrop 文档）。
 */
@Composable
fun RootScreen() {
    val dark = isSystemInDarkTheme()
    val colors = WallpaperPalette.colors(LocalContext.current, dark)
        ?: CouiPageDefaults.themeColors(dark)
    var tab by rememberSaveable { mutableStateOf(1) } // 1 = 信息，默认
    var wantSearch by rememberSaveable { mutableStateOf(false) }
    var feedTab by rememberSaveable { mutableStateOf(0) }
    var feedSearching by remember { mutableStateOf(false) }

    val backdrop = rememberCouiBackdrop()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val feedItems = remember {
        FEED_TABS.mapIndexed { index, item -> CouiChipTabItem(index, item.label) }
    }

    Box(Modifier.fillMaxSize()) {
        // 采样源：必须与底色挂在同一节点，否则采到空图层会出现黑块
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(backdrop)
                .background(colors.background)
        ) {
            androidx.compose.animation.Crossfade(
                targetState = tab,
                label = "tabSwitch",
            ) { current ->
                when (current) {
                    0 -> MarketScreen(
                        bottomInset = 104.dp,
                        onOpenSearch = {
                            wantSearch = true
                            tab = 1
                        },
                    )
                    else -> FeedScreen(
                        openSearch = wantSearch,
                        onSearchOpened = { wantSearch = false },
                        tabIndex = feedTab,
                        onTabChange = { feedTab = it },
                        onSearchActiveChange = { feedSearching = it },
                    )
                }
            }
        }

        // 频道条：位于采样源之外，采样下方列表内容做玻璃材质；顶栏高度 52dp
        // 字体与配色按原自绘样式收敛：COUI 预设 Chip 是 14sp / Medium，这里改回 12.5sp / Normal，
        // 选中态沿用主题色实心胶囊 + 白字（默认是中性玻璃底）
        if (tab == 1 && !feedSearching) {
            ChipTabRow(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusTop + 52.dp)
                    .fillMaxWidth(),
                items = feedItems,
                selectedKey = feedTab,
                onSelectedKeyChange = { feedTab = it as Int },
                backdrop = backdrop,
                dark = dark,
                itemSpacing = 7.dp,
                contentColor = colors.title.copy(alpha = 0.78f),
                selectedColor = colors.accent,
                selectedContentColor = Color.White,
                textStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Normal,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
        }

        // 消费者：底部导航（兄弟节点，浮在内容之上）
        NavigationBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            backdrop = backdrop,
            items = listOf(
                CouiNavigationItem("行情", IconChart, IconChart),
                CouiNavigationItem("信息", IconBolt, IconBolt),
            ),
            selectedIndex = tab,
            showSelectionIndicator = true,
            onSelection = { tab = it },
        )
    }
}
