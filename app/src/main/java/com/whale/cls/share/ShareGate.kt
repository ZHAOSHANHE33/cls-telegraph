package com.whale.cls.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream

/** 分享通道：文字 / 图片，走系统选择器 */
object ShareGate {

    fun shareText(ctx: Context, text: String, title: String = "分享电报") {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            launchChooser(ctx, send, title)
        }
    }

    fun shareImage(ctx: Context, bitmap: Bitmap, fileName: String = "cls_share.png") {
        runCatching {
            val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri: Uri =
                FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            launchChooser(ctx, send, "分享海报")
        }
    }

    private fun launchChooser(ctx: Context, send: Intent, title: String) {
        val chooser = Intent.createChooser(send, title).apply {
            if (ctx !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(chooser)
    }
}

/** 二维码生成（ZXing），返回可绘制的 Bitmap */
object QrCode {

    fun bitmap(content: String, sizePx: Int = 480): Bitmap? = runCatching {
        if (content.isBlank()) return null
        val size = sizePx.coerceAtLeast(96)
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(size * size)
        val black = android.graphics.Color.BLACK
        val white = android.graphics.Color.WHITE
        for (y in 0 until size) {
            val base = y * size
            for (x in 0 until size) {
                pixels[base + x] = if (matrix.get(x, y)) black else white
            }
        }
        Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }.getOrNull()

    /** 把 Bitmap 画到 Canvas 上（供 Compose 无法直接量测的场合使用） */
    fun drawTo(canvas: Canvas, bitmap: Bitmap, left: Float, top: Float, size: Float) {
        val src = android.graphics.Rect(0, 0, bitmap.width, bitmap.height)
        val dst = android.graphics.RectF(left, top, left + size, top + size)
        canvas.drawBitmap(bitmap, src, dst, null)
    }
}
