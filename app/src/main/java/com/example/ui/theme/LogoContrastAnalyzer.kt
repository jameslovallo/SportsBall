package com.example.ui.theme

import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

/**
 * Summarizes the luminance distribution of a logo's outer silhouette edges and body pixels.
 */
data class LogoVisualProfile(
  val edgeLuminances: List<Float>,
  val bodyLuminances: List<Float>,
  val hasTransparentBackground: Boolean,
)

data class CardContrastPalette(
  val backgroundColor: Color,
  val borderColor: Color,
)

object LogoContrastAnalyzer {

  private const val SAMPLE_MAX_DIM = 96
  private const val MIN_PASSING_CONTRAST = 4.5f
  private const val FALLBACK_PASSING_CONTRAST = 3.0f

  private val profileCache = LruCache<String, LogoVisualProfile>(128)

  fun getCachedProfile(cacheKey: String?): LogoVisualProfile? =
    cacheKey?.takeIf { it.isNotBlank() }?.let { profileCache.get(it) }

  fun cacheProfile(cacheKey: String?, profile: LogoVisualProfile) {
    if (!cacheKey.isNullOrBlank()) {
      profileCache.put(cacheKey, profile)
    }
  }

  fun analyzeBitmap(bitmap: Bitmap): LogoVisualProfile? {
    if (bitmap.width <= 0 || bitmap.height <= 0) return null

    var working: Bitmap? = null
    var shouldRecycleWorking = false
    return runCatching {
        val softwareBitmap =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)?.also {
              working = it
              shouldRecycleWorking = true
            } ?: return null
          } else {
            bitmap
          }

        val maxSide = max(softwareBitmap.width, softwareBitmap.height)
        val sampled =
          if (maxSide > SAMPLE_MAX_DIM) {
            val scale = SAMPLE_MAX_DIM.toFloat() / maxSide.toFloat()
            val targetW = (softwareBitmap.width * scale).toInt().coerceAtLeast(1)
            val targetH = (softwareBitmap.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(softwareBitmap, targetW, targetH, false).also {
              if (shouldRecycleWorking && working != null && working !== it) {
                working?.recycle()
              }
              working = it
              shouldRecycleWorking = it !== softwareBitmap
            }
          } else {
            softwareBitmap
          }

        val w = sampled.width
        val h = sampled.height
        val pixels = IntArray(w * h)
        sampled.getPixels(pixels, 0, w, 0, 0, w, h)

        var transparentCount = 0
        val bodyLums = ArrayList<Float>(w * h / 2)
        val edgeLums = ArrayList<Float>(w * 4)

        for (y in 0 until h) {
          for (x in 0 until w) {
            val argb = pixels[y * w + x]
            val alpha = (argb ushr 24) and 0xFF
            if (alpha < 64) {
              transparentCount++
              continue
            }
            if (alpha < 110) {
              // Skip faint anti-aliasing fringe when counting crisp edge/body colors
              continue
            }

            val lum = argbLuminance(argb)
            bodyLums.add(lum)

            val isBoundary =
              if (x == 0 || y == 0 || x == w - 1 || y == h - 1) {
                true
              } else {
                alphaAt(pixels, w, x - 1, y) < 64 ||
                  alphaAt(pixels, w, x + 1, y) < 64 ||
                  alphaAt(pixels, w, x, y - 1) < 64 ||
                  alphaAt(pixels, w, x, y + 1) < 64
              }
            if (isBoundary) {
              edgeLums.add(lum)
            }
          }
        }

        // Fall back to softer alpha threshold if the logo was very thin or faded
        if (bodyLums.isEmpty()) {
          for (y in 0 until h) {
            for (x in 0 until w) {
              val argb = pixels[y * w + x]
              val alpha = (argb ushr 24) and 0xFF
              if (alpha >= 64) {
                val lum = argbLuminance(argb)
                bodyLums.add(lum)
                edgeLums.add(lum)
              }
            }
          }
        }

        if (bodyLums.isEmpty()) return null

        val totalPixels = w * h
        val hasTransparency = transparentCount.toFloat() / totalPixels.toFloat() >= 0.04f
        val effectiveEdges = if (edgeLums.isNotEmpty()) edgeLums else bodyLums

        LogoVisualProfile(
          edgeLuminances = downsampleLuminances(effectiveEdges, maxSamples = 96),
          bodyLuminances = downsampleLuminances(bodyLums, maxSamples = 96),
          hasTransparentBackground = hasTransparency,
        )
      }
      .getOrNull()
      .also {
        if (shouldRecycleWorking) {
          working?.recycle()
        }
      }
  }

  /**
   * Resolves a clean solid card background and border color that guarantees visual separation
   * against the team's logo edges (or team colors when the bitmap is not yet analyzed).
   */
  fun resolveCardPalette(
    profile: LogoVisualProfile?,
    primaryHex: String?,
    alternateHex: String?,
    isDarkTheme: Boolean,
    neutralSurface: Color,
  ): CardContrastPalette {
    val primary = TeamColorUtils.parseTeamColor(primaryHex, Color.Unspecified)
    val alternate = TeamColorUtils.parseTeamColor(alternateHex, Color.Unspecified)

    if (profile == null) {
      val initialBg =
        if (primary != Color.Unspecified && primary.luminance() in 0.02f..0.45f) {
          if (isDarkTheme) lerp(primary, Color(0xFF101316), 0.22f) else primary
        } else {
          neutralSurface
        }
      return CardContrastPalette(
        backgroundColor = initialBg,
        borderColor = computeBorderColor(initialBg, primary, alternate),
      )
    }

    val candidates = buildCandidateColors(primary, alternate, isDarkTheme, neutralSurface)

    // 1. Prefer highest-priority candidate that satisfies full 4.5:1 separation on logo edges
    val strictMatch =
      candidates.firstOrNull { candidate ->
        passesEdgeSeparation(profile, candidate, minContrast = MIN_PASSING_CONTRAST, minRatio = 0.72f)
      }
    if (strictMatch != null) {
      return CardContrastPalette(
        backgroundColor = strictMatch,
        borderColor = computeBorderColor(strictMatch, primary, alternate),
      )
    }

    // 2. Relax to 3.0:1 graphical contrast (e.g. multi-toned unstroked emblems)
    val graphicalMatch =
      candidates.firstOrNull { candidate ->
        passesEdgeSeparation(profile, candidate, minContrast = FALLBACK_PASSING_CONTRAST, minRatio = 0.65f)
      }
    if (graphicalMatch != null) {
      return CardContrastPalette(
        backgroundColor = graphicalMatch,
        borderColor = computeBorderColor(graphicalMatch, primary, alternate),
      )
    }

    // 3. Fallback: pick whichever candidate maximizes minimum/lower-quartile edge separation
    val best =
      candidates.maxByOrNull { candidate -> scoreEdgeSeparation(profile, candidate) }
        ?: neutralSurface

    return CardContrastPalette(
      backgroundColor = best,
      borderColor = computeBorderColor(best, primary, alternate),
    )
  }

  /**
   * Returns a solid contrasting badge color if [profile] has low contrast on [parentSurface],
   * or null if the logo already separates cleanly on [parentSurface].
   */
  fun resolveBackdropIfLowContrast(
    profile: LogoVisualProfile?,
    parentSurface: Color,
    primaryHex: String?,
    alternateHex: String?,
    isDarkTheme: Boolean,
  ): Color? {
    if (profile == null) return null
    val alreadyClear =
      passesEdgeSeparation(profile, parentSurface, minContrast = 3.2f, minRatio = 0.70f)
    if (alreadyClear) return null

    return resolveCardPalette(
        profile = profile,
        primaryHex = primaryHex,
        alternateHex = alternateHex,
        isDarkTheme = isDarkTheme,
        neutralSurface = parentSurface,
      )
      .backgroundColor
  }

  fun passesEdgeSeparation(
    profile: LogoVisualProfile,
    background: Color,
    minContrast: Float,
    minRatio: Float,
  ): Boolean {
    val bgLum = background.luminance()
    val edges = profile.edgeLuminances
    if (edges.isEmpty()) return true
    var passing = 0
    for (edgeLum in edges) {
      if (wcagContrast(edgeLum, bgLum) >= minContrast) {
        passing++
      }
    }
    return passing.toFloat() / edges.size.toFloat() >= minRatio
  }

  fun scoreEdgeSeparation(profile: LogoVisualProfile, background: Color): Float {
    val bgLum = background.luminance()
    val edges = profile.edgeLuminances
    if (edges.isEmpty()) return 0f
    val contrasts = edges.map { wcagContrast(it, bgLum) }.sorted()
    val p25 = contrasts[(contrasts.size * 0.25f).toInt().coerceIn(0, contrasts.lastIndex)]
    val median = contrasts[contrasts.size / 2]
    return p25 * 0.65f + median * 0.35f
  }

  fun wcagContrast(lum1: Float, lum2: Float): Float {
    val lighter = max(lum1, lum2)
    val darker = min(lum1, lum2)
    return (lighter + 0.05f) / (darker + 0.05f)
  }

  private fun buildCandidateColors(
    primary: Color,
    alternate: Color,
    isDarkTheme: Boolean,
    neutralSurface: Color,
  ): List<Color> {
    val candidates = LinkedHashSet<Color>()
    val darkBase = Color(0xFF101316)
    val lightBase = Color(0xFFF3F5F4)

    if (primary != Color.Unspecified) {
      if (isDarkTheme) {
        // Slightly ground vibrant primaries in dark mode so white strokes pop cleanly
        candidates += lerp(primary, darkBase, 0.20f)
        candidates += primary
      } else {
        candidates += primary
        candidates += lerp(primary, lightBase, 0.12f)
      }
    }

    if (alternate != Color.Unspecified) {
      if (alternate.luminance() > 0.85f) {
        // Soften pure white with a subtle hint of the primary team color so it feels tailored
        val tintSource = primary.takeIf { it != Color.Unspecified } ?: Color(0xFF455A64)
        candidates += lerp(lightBase, tintSource, 0.08f)
      } else if (isDarkTheme) {
        candidates += lerp(alternate, darkBase, 0.16f)
        candidates += alternate
      } else {
        candidates += alternate
      }
    }

    // Team-tinted light and deep surfaces for unstroked dark or bright logos
    val hueSource = primary.takeIf { it != Color.Unspecified } ?: Color(0xFF455A64)
    candidates += lerp(lightBase, hueSource, 0.09f)
    candidates += lerp(hueSource, darkBase, 0.55f)

    // Guaranteed neutral fallbacks (light, dark, and mid-tone for dual-polarity unstroked logos)
    candidates += neutralSurface
    candidates += Color(0xFFECEFF1)
    candidates += Color(0xFF1B1F24)
    candidates += Color(0xFF6B7278)

    return candidates.toList()
  }

  private fun computeBorderColor(
    background: Color,
    primary: Color,
    alternate: Color,
  ): Color {
    return if (background.luminance() > 0.50f) {
      val accent = primary.takeIf { it != Color.Unspecified } ?: Color(0xFF263238)
      accent.copy(alpha = 0.24f)
    } else {
      val accent =
        alternate.takeIf { it != Color.Unspecified && it.luminance() > 0.25f } ?: Color.White
      accent.copy(alpha = 0.16f)
    }
  }

  private fun alphaAt(pixels: IntArray, width: Int, x: Int, y: Int): Int =
    (pixels[y * width + x] ushr 24) and 0xFF

  private fun argbLuminance(argb: Int): Float = Color(argb).luminance()

  private fun downsampleLuminances(values: List<Float>, maxSamples: Int): List<Float> {
    if (values.size <= maxSamples) return values
    val step = values.size.toFloat() / maxSamples.toFloat()
    return List(maxSamples) { i -> values[(i * step).toInt().coerceIn(0, values.lastIndex)] }
  }

  fun Color.luminanceCompat(): Float = Color(this.toArgb()).luminance()
}
