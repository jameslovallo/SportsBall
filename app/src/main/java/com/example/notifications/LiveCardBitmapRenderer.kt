package com.example.notifications

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.example.ui.theme.LogoContrastAnalyzer

object LiveCardBitmapRenderer {

  fun renderCardBackgroundBitmap(
    widthPx: Int,
    heightPx: Int,
    @ColorInt baseColor: Int,
    @ColorInt awayColor: Int,
    @ColorInt homeColor: Int,
  ): Bitmap {
    val w = widthPx.coerceAtLeast(16)
    val h = heightPx.coerceAtLeast(16)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(baseColor)
    return bitmap
  }

  fun ensureLogoContrastBitmap(
    logoBitmap: Bitmap,
    @ColorInt parentSurfaceColor: Int,
    primaryHex: String?,
    isDarkTheme: Boolean,
  ): Bitmap {
    val profile = LogoContrastAnalyzer.analyzeBitmap(logoBitmap) ?: return logoBitmap
    val backdrop =
      LogoContrastAnalyzer.resolveBackdropIfLowContrast(
        profile = profile,
        parentSurface = androidx.compose.ui.graphics.Color(parentSurfaceColor),
        primaryHex = primaryHex,
        alternateHex = null,
        isDarkTheme = isDarkTheme,
      ) ?: return logoBitmap

    val size = maxOf(logoBitmap.width, logoBitmap.height, 96)
    val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val radius = size * 0.48f
    val bgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = backdrop.toArgb()
        style = Paint.Style.FILL
      }
    canvas.drawCircle(size / 2f, size / 2f, radius, bgPaint)

    val inset = (size * 0.16f).toInt()
    val dstSize = (size - inset * 2).coerceAtLeast(1)
    val aspect = logoBitmap.width.toFloat() / logoBitmap.height.coerceAtLeast(1).toFloat()
    val drawW: Int
    val drawH: Int
    if (aspect >= 1f) {
      drawW = dstSize
      drawH = (dstSize / aspect).toInt().coerceAtLeast(1)
    } else {
      drawH = dstSize
      drawW = (dstSize * aspect).toInt().coerceAtLeast(1)
    }
    val left = (size - drawW) / 2
    val top = (size - drawH) / 2
    canvas.drawBitmap(
      logoBitmap,
      null,
      Rect(left, top, left + drawW, top + drawH),
      Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
    )
    return output
  }

  fun renderDiagonalDividerBitmap(
    widthPx: Int,
    heightPx: Int,
    @ColorInt lineColor: Int,
  ): Bitmap {
    val w = widthPx.coerceAtLeast(16)
    val h = heightPx.coerceAtLeast(16)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(lineColor, 165)
        strokeWidth = (h * 0.025f).coerceAtLeast(3f)
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
      }

    val cx = w / 2f
    val cy = h / 2f
    val dx = w * 0.24f
    val startX = cx + dx
    val startY = h * 0.06f
    val endX = cx - dx
    val endY = h * 0.94f
    val totalDy = (endY - startY).coerceAtLeast(1f)
    val gapHalf = h * 0.23f
    val tTopEnd = ((cy - gapHalf - startY) / totalDy).coerceIn(0f, 0.45f)
    val tBottomStart = ((cy + gapHalf - startY) / totalDy).coerceIn(0.55f, 1f)

    canvas.drawLine(
      startX,
      startY,
      startX + (endX - startX) * tTopEnd,
      startY + totalDy * tTopEnd,
      paint,
    )
    canvas.drawLine(
      startX + (endX - startX) * tBottomStart,
      startY + totalDy * tBottomStart,
      endX,
      endY,
      paint,
    )
    return bitmap
  }

  fun renderWinProbabilityBitmap(
    widthPx: Int,
    heightPx: Int,
    awayProbability: Float,
    @ColorInt awayColor: Int,
    @ColorInt homeColor: Int,
    @ColorInt trackColor: Int,
  ): Bitmap {
    val w = widthPx.coerceAtLeast(24)
    val h = heightPx.coerceAtLeast(6)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val radius = h / 2f
    val clipPath =
      Path().apply {
        addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Path.Direction.CW)
      }
    canvas.clipPath(clipPath)
    canvas.drawColor(trackColor)

    val clamped =
      if (awayProbability.isFinite()) awayProbability.coerceIn(0.02f, 0.98f) else 0.5f
    val gap = (h * 0.4f).coerceAtLeast(2f)
    val splitX = (w - gap) * clamped

    val awayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = awayColor }
    val homePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = homeColor }

    canvas.drawRect(0f, 0f, splitX, h.toFloat(), awayPaint)
    canvas.drawRect(splitX + gap, 0f, w.toFloat(), h.toFloat(), homePaint)
    return bitmap
  }

  fun renderFallbackBadgeBitmap(
    sizePx: Int,
    @ColorInt teamColor: Int,
    abbreviation: String,
  ): Bitmap {
    val s = sizePx.coerceAtLeast(32)
    val bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = teamColor
        style = Paint.Style.FILL
      }
    val cx = s / 2f
    val cy = s / 2f
    val radius = s * 0.44f
    canvas.drawCircle(cx, cy, radius, bgPaint)

    val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(Color.WHITE, 140)
        style = Paint.Style.STROKE
        strokeWidth = (s * 0.04f).coerceAtLeast(2f)
      }
    canvas.drawCircle(cx, cy, radius - borderPaint.strokeWidth / 2f, borderPaint)

    val label = abbreviation.take(4).ifBlank { "?" }
    val textColor =
      if (ColorUtils.calculateLuminance(teamColor) > 0.52) Color.BLACK else Color.WHITE
    val textPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = s * 0.30f
      }
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, cx, textY, textPaint)
    return bitmap
  }
}
