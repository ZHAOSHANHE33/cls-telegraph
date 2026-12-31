package com.whale.cls.update

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.progressbar.ProgressBar
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.whale.cls.WallpaperPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Stage { Checking, UpToDate, Available, Downloading, Ready, Failed }

/**
 * 更新面板：检查 → 展示新版本 → 下载（带进度）→ 安装。
 * 安装前会校验 canRequestPackageInstalls()，没权限先引导去设置页。
 * 用 COUI BottomSheet + Button + ProgressBar 承载，跟随壁纸取色与深色模式。
 */
@Composable
fun UpdateSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isSystemInDarkTheme()
    val colors = WallpaperPalette.colors(ctx, dark) ?: CouiPageDefaults.themeColors(dark)
    val wide = LocalWindowInfo.current.containerDpSize.width >= 600.dp

    var stage by remember { mutableStateOf(Stage.Checking) }
    var release by remember { mutableStateOf<ReleaseInfo?>(null) }
    var progress by remember { mutableStateOf(0) }
    var sourceLabel by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var downloadedMb by remember { mutableStateOf(0.0) }
    var speedKb by remember { mutableStateOf(0) }
    val visible = remember { mutableStateOf(true) }

    fun dismiss() {
        if (!visible.value) return
        visible.value = false
        scope.launch {
            delay(240)
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        AppUpdate.fetchLatest()
            .onSuccess { r ->
                release = r
                stage = if (AppUpdate.isNewer(r.version) && r.apkUrl != null) Stage.Available else Stage.UpToDate
            }
            .onFailure {
                message = it.message ?: "网络异常"
                stage = Stage.Failed
            }
    }

    BottomSheet(
        visible = visible,
        onDismissRequest = { dismiss() },
        placement = if (wide) CouiDialogPlacement.Center else CouiDialogPlacement.Bottom,
        titleContent = { Text(text = "检查更新", kind = CouiTextKind.SheetTitle) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            BasicText(
                text = "当前 v${AppUpdate.currentVersion}",
                style = TextStyle(fontSize = 11.sp, color = colors.summary),
            )

            Spacer(Modifier.height(10.dp))

            when (stage) {
                Stage.Checking -> Hint("正在查询最新版本…", colors)

                Stage.UpToDate -> Hint("已经是最新版了", colors)

                Stage.Failed -> Hint("检查失败：$message", colors)

                Stage.Available -> {
                    val r = release
                    BasicText(
                        text = "发现 v${r?.version ?: ""}",
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.accent),
                    )
                    Spacer(Modifier.height(10.dp))
                    BasicText(
                        text = "更新内容",
                        style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = colors.summary),
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        text = r?.notes?.take(400)?.ifBlank { "（本次更新未填写说明）" } ?: "（无）",
                        style = TextStyle(fontSize = 11.5.sp, lineHeight = 18.sp, color = colors.title.copy(alpha = 0.78f)),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val url = release?.apkUrl
                            if (url != null) {
                                stage = Stage.Downloading
                                scope.launch {
                                    AppUpdate.download(ctx, url) { pg ->
                                        sourceLabel = pg.source.label
                                        if (pg.percent >= 0) progress = pg.percent
                                        downloadedMb = pg.bytes / 1024.0 / 1024.0
                                        speedKb = (pg.speedBps / 1024).toInt()
                                    }.onSuccess { file ->
                                        if (!AppUpdate.canInstall(ctx)) {
                                            message = "需要先允许安装未知来源应用"
                                            stage = Stage.Ready
                                        } else {
                                            AppUpdate.install(ctx, file)
                                            stage = Stage.Ready
                                        }
                                    }.onFailure {
                                        message = it.message ?: "下载失败"
                                        stage = Stage.Failed
                                    }
                                }
                            }
                        },
                        style = CouiButtonStyle.Primary,
                    ) {
                        Text(text = "下载并安装", kind = CouiTextKind.Button)
                    }
                }

                Stage.Downloading -> {
                    BasicText(
                        text = if (progress > 0) "下载中 $progress%" else "下载中…",
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.title),
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        text = buildString {
                            append(String.format("%.2f MB", downloadedMb))
                            if (speedKb > 0) append(" · $speedKb KB/s")
                            if (sourceLabel.isNotBlank()) append(" · $sourceLabel")
                        },
                        style = TextStyle(fontSize = 11.sp, color = colors.summary),
                    )
                    Spacer(Modifier.height(8.dp))
                    ProgressBar(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                        progress = progress.coerceIn(0, 100) / 100f,
                        playing = true,
                        onSeek = null,
                    )
                }

                Stage.Ready -> {
                    Hint(message.ifBlank { "安装包已下载，请在弹出的安装器中确认" }, colors)
                    if (!AppUpdate.canInstall(ctx)) {
                        Spacer(Modifier.height(12.dp))
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { AppUpdate.openInstallSettings(ctx) },
                            style = CouiButtonStyle.Primary,
                        ) {
                            Text(text = "去开启安装权限", kind = CouiTextKind.Button)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String, colors: CouiPageColors) {
    BasicText(
        text = text,
        style = TextStyle(fontSize = 12.sp, lineHeight = 19.sp, color = colors.summary),
    )
}
