package com.whale.cls

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** 行情：折线 */
val IconChart: ImageVector by lazy {
    ImageVector.Builder(
        name = "Chart",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        ) {
            moveTo(3.5f, 16.5f)
            lineTo(9f, 10.5f)
            lineTo(13f, 14.5f)
            lineTo(20.5f, 6f)
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(16.2f, 5.4f)
            lineTo(21.2f, 5.4f)
            lineTo(21.2f, 10.4f)
            close()
        }
    }.build()
}

/** 信息：闪电 */
val IconBolt: ImageVector by lazy {
    ImageVector.Builder(
        name = "Bolt",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(13.2f, 2.5f)
            lineTo(5.5f, 13.2f)
            lineTo(11.2f, 13.2f)
            lineTo(10.2f, 21.5f)
            lineTo(18.5f, 10.4f)
            lineTo(12.6f, 10.4f)
            close()
        }
    }.build()
}

/** 顶栏：刷新（圆形箭头） */
val IconRefresh: ImageVector by lazy {
    ImageVector.Builder(
        name = "Refresh",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(19.5f, 12f)
            arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = 4.5f)
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 1.6f)
            lineTo(16.2f, 5.2f)
            lineTo(12f, 8.8f)
            close()
        }
    }.build()
}

/** 搜索：关闭 / 清除 */
val IconClose: ImageVector by lazy {
    ImageVector.Builder(
        name = "Close",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(6f, 18f)
        }
    }.build()
}
