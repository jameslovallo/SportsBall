package com.example.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LogoContrastAnalyzerTest {

  private fun createLogoBitmap(
    fillArgb: Int,
    strokeArgb: Int? = null,
    size: Int = 96,
  ): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(size * size)
    val cx = size / 2f
    val cy = size / 2f
    val outerR = size * 0.34f
    val innerR = if (strokeArgb != null) outerR - 6f else outerR

    for (y in 0 until size) {
      for (x in 0 until size) {
        val dx = x - cx
        val dy = y - cy
        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
        pixels[y * size + x] =
          when {
            dist <= innerR -> fillArgb
            strokeArgb != null && dist <= outerR -> strokeArgb
            else -> AndroidColor.TRANSPARENT
          }
      }
    }
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    return bmp
  }

  @Test
  fun `unstroked dark logo like Michigan State picks high-contrast light solid background`() {
    val msuGreen = AndroidColor.parseColor("#18453B")
    val msuBitmap = createLogoBitmap(fillArgb = msuGreen, strokeArgb = null)
    val profile = LogoContrastAnalyzer.analyzeBitmap(msuBitmap)
    assertNotNull(profile)

    val darkNeutral = Color(0xFF303633)
    val palette =
      LogoContrastAnalyzer.resolveCardPalette(
        profile = profile,
        primaryHex = "#18453B",
        alternateHex = "#FFFFFF",
        isDarkTheme = true,
        neutralSurface = darkNeutral,
      )

    assertTrue(
      "Expected light solid background for dark unstroked MSU logo, got luminance=${palette.backgroundColor.luminance()}",
      palette.backgroundColor.luminance() > 0.65f,
    )
    val edgeScore = LogoContrastAnalyzer.scoreEdgeSeparation(profile!!, palette.backgroundColor)
    assertTrue("Expected edge contrast >= 4.5:1, got $edgeScore", edgeScore >= 4.5f)
  }

  @Test
  fun `white-stroked navy logo like Tigers keeps rich dark navy solid card`() {
    val tigersNavy = AndroidColor.parseColor("#0C2340")
    val tigersBitmap = createLogoBitmap(fillArgb = tigersNavy, strokeArgb = AndroidColor.WHITE)
    val profile = LogoContrastAnalyzer.analyzeBitmap(tigersBitmap)
    assertNotNull(profile)

    val palette =
      LogoContrastAnalyzer.resolveCardPalette(
        profile = profile,
        primaryHex = "#0C2340",
        alternateHex = "#FA4616",
        isDarkTheme = true,
        neutralSurface = Color(0xFF303633),
      )

    assertTrue(
      "Expected rich dark solid background for white-stroked Tigers logo, got luminance=${palette.backgroundColor.luminance()}",
      palette.backgroundColor.luminance() < 0.15f,
    )
    val edgeScore = LogoContrastAnalyzer.scoreEdgeSeparation(profile!!, palette.backgroundColor)
    assertTrue("Expected edge contrast >= 4.5:1, got $edgeScore", edgeScore >= 4.5f)
  }

  @Test
  fun `white-stroked blue logo like Lions keeps rich blue solid card`() {
    val lionsBlue = AndroidColor.parseColor("#0076B6")
    val lionsBitmap = createLogoBitmap(fillArgb = lionsBlue, strokeArgb = AndroidColor.WHITE)
    val profile = LogoContrastAnalyzer.analyzeBitmap(lionsBitmap)
    assertNotNull(profile)

    val palette =
      LogoContrastAnalyzer.resolveCardPalette(
        profile = profile,
        primaryHex = "#0076B6",
        alternateHex = "#B0B7BC",
        isDarkTheme = true,
        neutralSurface = Color(0xFF303633),
      )

    assertTrue(
      "Expected rich blue card, got luminance=${palette.backgroundColor.luminance()}",
      palette.backgroundColor.luminance() < 0.25f,
    )
    val edgeScore = LogoContrastAnalyzer.scoreEdgeSeparation(profile!!, palette.backgroundColor)
    assertTrue("Expected edge contrast >= 4.5:1, got $edgeScore", edgeScore >= 4.5f)
  }

  @Test
  fun `unstroked white logo picks dark solid card even in light theme`() {
    val whiteBitmap = createLogoBitmap(fillArgb = AndroidColor.WHITE, strokeArgb = null)
    val profile = LogoContrastAnalyzer.analyzeBitmap(whiteBitmap)
    assertNotNull(profile)

    val palette =
      LogoContrastAnalyzer.resolveCardPalette(
        profile = profile,
        primaryHex = "#FFFFFF",
        alternateHex = "#1B1F24",
        isDarkTheme = false,
        neutralSurface = Color(0xFFDEE3DE),
      )

    assertTrue(
      "Expected dark solid card for unstroked white logo, got luminance=${palette.backgroundColor.luminance()}",
      palette.backgroundColor.luminance() < 0.15f,
    )
    val edgeScore = LogoContrastAnalyzer.scoreEdgeSeparation(profile!!, palette.backgroundColor)
    assertTrue("Expected edge contrast >= 4.5:1, got $edgeScore", edgeScore >= 4.5f)
  }

  @Test
  fun `resolveBackdropIfLowContrast returns backdrop only when logo lacks contrast on parent surface`() {
    val darkSurface = Color(0xFF303633)
    val msuProfile =
      LogoContrastAnalyzer.analyzeBitmap(
        createLogoBitmap(fillArgb = AndroidColor.parseColor("#18453B"), strokeArgb = null)
      )!!
    val lionsProfile =
      LogoContrastAnalyzer.analyzeBitmap(
        createLogoBitmap(fillArgb = AndroidColor.parseColor("#0076B6"), strokeArgb = AndroidColor.WHITE)
      )!!

    val msuBackdrop =
      LogoContrastAnalyzer.resolveBackdropIfLowContrast(
        profile = msuProfile,
        parentSurface = darkSurface,
        primaryHex = "#18453B",
        alternateHex = "#FFFFFF",
        isDarkTheme = true,
      )
    val lionsBackdrop =
      LogoContrastAnalyzer.resolveBackdropIfLowContrast(
        profile = lionsProfile,
        parentSurface = darkSurface,
        primaryHex = "#0076B6",
        alternateHex = "#B0B7BC",
        isDarkTheme = true,
      )

    assertNotNull("Unstroked MSU logo should receive a light solid backdrop on dark surface", msuBackdrop)
    assertTrue(msuBackdrop!!.luminance() > 0.65f)
    assertNull("White-stroked Lions logo already separates on dark surface", lionsBackdrop)
  }
}
