package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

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

  private fun isUsableAccent(color: Color, isDarkTheme: Boolean): Boolean {
    val lum = color.luminance()
    return if (isDarkTheme) lum > 0.04f else lum < 0.90f
  }
}
