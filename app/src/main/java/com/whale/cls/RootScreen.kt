package com.whale.cls

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar

/**
 * 根容器：行情 / 信息 两个页面 + 底部悬浮导航。
 *
 * 底部导航用 COUI 的 NavigationBar，自己建了一个采样源：
 *  - 页面内容挂在 `.couiBackdrop(backdrop)` 上作为源
 *  - NavigationBar 是兄弟节点，消费该源做实时模糊
 * 两者必须保持兄弟关系，否则会自采样（见官方 backdrop 文档）。
 */
@Composable
fun RootScreen() {
    val dark = isSystemInDarkTheme()
    val colors = WallpaperPalette.colors(LocalContext.current, dark)
        ?: CouiPageDefaults.themeColors(dark)
    var tab by rememberSaveable { mutableStateOf(1) } // 1 = 信息，默认
    var wantSearch by rememberSaveable { mutableStateOf(false) }

    val backdrop = rememberCouiBackdrop()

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
                    )
                }
            }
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
            onSelection = { tab = it },
        )
    }
}
