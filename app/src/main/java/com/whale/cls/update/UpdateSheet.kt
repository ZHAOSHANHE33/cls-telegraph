package com.whale.cls.update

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.BasicText
import kotlinx.coroutines.launch

private enum class Stage { Checking, UpToDate, Available, Downloading, Ready, Failed }

/**
 * 更新面板：检查 → 展示新版本 → 下载（带进度）→ 安装。
 * 安装前会校验 canRequestPackageInstalls()，没权限先引导去设置页。
 */
@Composable
fun UpdateSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(Stage.Checking) }
    var release by remember { mutableStateOf<ReleaseInfo?>(null) }
    var progress by remember { mutableStateOf(0) }
    var sourceLabel by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var downloadedMb by remember { mutableStateOf(0.0) }
    var speedKb by remember { mutableStateOf(0) }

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

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White)
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "检查更新",
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1A1A1A)),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = "当前 v${AppUpdate.currentVersion}",
                    style = TextStyle(fontSize = 11.sp, color = Color(0xFF9AA0A8)),
                )
            }

            Spacer(Modifier.height(14.dp))

            when (stage) {
                Stage.Checking -> Hint("正在查询最新版本…")

                Stage.UpToDate -> Hint("已经是最新版了")

                Stage.Failed -> Hint("检查失败：$message")

                Stage.Available -> {
                    val r = release
                    BasicText(
                        text = "发现 v${r?.version ?: ""}",
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFFE0403A)),
                    )
                    Spacer(Modifier.height(10.dp))
                    BasicText(
                        text = "更新内容",
                        style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Color(0xFF7A7F88)),
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        text = r?.notes?.take(400)?.ifBlank { "（本次更新未填写说明）" } ?: "（无）",
                        style = TextStyle(fontSize = 11.5.sp, lineHeight = 18.sp, color = Color(0xFF5F5E5A)),
                    )
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("下载并安装") {
                        val url = r?.apkUrl ?: return@PrimaryButton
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
                }

                Stage.Downloading -> {
                    BasicText(
                        text = if (progress > 0) "下载中 $progress%" else "下载中…",
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1A1A1A)),
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        text = buildString {
                            append(String.format("%.2f MB", downloadedMb))
                            if (speedKb > 0) append(" · $speedKb KB/s")
                            if (sourceLabel.isNotBlank()) append(" · $sourceLabel")
                        },
                        style = TextStyle(fontSize = 11.sp, color = Color(0xFF7A7F88)),
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFFEDEFF2)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(if (progress > 0) progress / 100f else 0.08f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFFE0403A)),
                        )
                    }
                }

                Stage.Ready -> {
                    Hint(message.ifBlank { "安装包已下载，请在弹出的安装器中确认" })
                    if (!AppUpdate.canInstall(ctx)) {
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton("去开启安装权限") {
                            AppUpdate.openInstallSettings(ctx)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    BasicText(
        text = text,
        style = TextStyle(fontSize = 12.sp, lineHeight = 19.sp, color = Color(0xFF5F5E5A)),
    )
}

@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(Color(0xFFE0403A))
            .clickable { onClick() }
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White),
        )
    }
}
