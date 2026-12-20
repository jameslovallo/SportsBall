package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object TeamColorUtils {
  fun parseTeamColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    val clean = hex.trim().removePrefix("#")
    return runCatching {
        when (clean.length) {
          6 -> Color(android.graphics.Color.parseColor("#$clean"))
          8 -> Color(android.graphics.Color.parseColor("#$clean"))
          else -> fallback
        }
      }
      .getOrDefault(fallback)
  }

  fun resolveTeamAccentColor(
    primaryHex: String?,
    alternateHex: String?,
    isDarkTheme: Boolean,
    fallback: Color,
  ): Color {
    val primary = parseTeamColor(primaryHex, Color.Unspecified)
    if (primary != Color.Unspecified && isUsableAccent(primary, isDarkTheme)) {
      return primary
    }
    val alternate = parseTeamColor(alternateHex, Color.Unspecified)
    if (alternate != Color.Unspecified && isUsableAccent(alternate, isDarkTheme)) {
      return alternate
    }
    return if (primary != Color.Unspecified) primary else fallback
  }

  /**
   * Keeps the team hue and saturation, and adjusts only lightness until the color reaches
   * [minContrast] against [background]. Use this for thin graphical elements such as win
   * probability bars.
   */
  fun resolveContrastingColor(
    color: Color,
    background: Color,
    minContrast: Float = 3f,
  ): Color {
    if (color == Color.Unspecified || background == Color.Unspecified) return color
    if (contrastRatio(color, background) >= minContrast) return color

    val (hue, saturation, lightness) = colorToHsl(color)
    val lightTarget =
      if (contrastRatio(Color.White, background) >= contrastRatio(Color.Black, background)) {
        1f
      } else {
        0f
      }

    var low = lightness
    var high = lightTarget
    repeat(20) {
      val mid = (low + high) / 2f
      val candidate = Color.hsl(hue, saturation, mid, alpha = color.alpha)
      if (contrastRatio(candidate, background) >= minContrast) {
        high = mid
      } else {
        low = mid
      }
    }
    return Color.hsl(hue, saturation, high, alpha = color.alpha)
  }

  private fun colorToHsl(color: Color): Triple<Float, Float, Float> {
    val red = color.red
    val green = color.green
    val blue = color.blue
    val maxChannel = max(red, max(green, blue))
    val minChannel = min(red, min(green, blue))
    val delta = maxChannel - minChannel
    val lightness = (maxChannel + minChannel) / 2f
    val saturation =
      if (delta == 0f) 0f else delta / (1f - abs(2f * lightness - 1f))
    val rawHue =
      when {
        delta == 0f -> 0f
        maxChannel == red -> 60f * (((green - blue) / delta) % 6f)
        maxChannel == green -> 60f * ((blue - red) / delta + 2f)
        else -> 60f * ((red - green) / delta + 4f)
      }
    val hue = if (rawHue < 0f) rawHue + 360f else rawHue
    return Triple(hue, saturation.coerceIn(0f, 1f), lightness.coerceIn(0f, 1f))
  }

  private fun contrastRatio(first: Color, second: Color): Float {
    val firstLum = first.luminance()
    val secondLum = second.luminance()
    val lighter = max(firstLum, secondLum)
    val darker = min(firstLum, secondLum)
    return (lighter + 0.05f) / (darker + 0.05f)
  }

  private fun isUsableAccent(color: Color, isDarkTheme: Boolean): Boolean {
    val lum = color.luminance()
    return if (isDarkTheme) lum > 0.04f else lum < 0.90f
  }
}
