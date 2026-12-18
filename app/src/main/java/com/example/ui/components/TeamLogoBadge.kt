package com.example.ui.components

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import com.example.R
import com.example.ui.theme.LogoContrastAnalyzer
import com.example.ui.theme.LogoVisualProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TeamLogoBadge(
  logoUrl: String?,
  teamName: String,
  accentColor: Color,
  size: Dp,
  modifier: Modifier = Modifier,
  primaryHex: String? = null,
  alternateHex: String? = null,
  parentSurfaceColor: Color = Color.Unspecified,
  onProfileResolved: ((LogoVisualProfile?) -> Unit)? = null,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val isDarkTheme = isSystemInDarkTheme()

  var profile by remember(logoUrl) { mutableStateOf(LogoContrastAnalyzer.getCachedProfile(logoUrl)) }

  LaunchedEffect(logoUrl, profile) {
    onProfileResolved?.invoke(profile)
  }

  val autoBackdropColor =
    remember(profile, parentSurfaceColor, primaryHex, alternateHex, isDarkTheme) {
      if (parentSurfaceColor == Color.Unspecified) {
        null
      } else {
        LogoContrastAnalyzer.resolveBackdropIfLowContrast(
          profile = profile,
          parentSurface = parentSurfaceColor,
          primaryHex = primaryHex,
          alternateHex = alternateHex,
          isDarkTheme = isDarkTheme,
        )
      }
    }

  val targetBackdrop = autoBackdropColor ?: Color.Transparent
  val animatedBackdrop by
    animateColorAsState(
      targetValue = targetBackdrop,
      animationSpec = tween(durationMillis = 200),
      label = "logo_contrast_backdrop",
    )

  val hasContrastBackdrop = autoBackdropColor != null
  val innerPadding = if (hasContrastBackdrop) size * 0.14f else 0.dp
  val backdropModifier =
    if (hasContrastBackdrop) {
      Modifier.clip(CircleShape)
        .background(animatedBackdrop)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f), CircleShape)
    } else {
      Modifier
    }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier.size(size).then(backdropModifier).padding(innerPadding),
  ) {
    val request =
      remember(logoUrl, context) {
        ImageRequest.Builder(context)
          .data(logoUrl)
          .allowHardware(false)
          .crossfade(true)
          .build()
      }

    SubcomposeAsyncImage(
      model = request,
      contentDescription = stringResource(R.string.cd_team_logo, teamName),
      contentScale = ContentScale.Fit,
      onState = { state ->
        if (state is AsyncImagePainter.State.Success) {
          val cached = LogoContrastAnalyzer.getCachedProfile(logoUrl)
          if (cached != null) {
            profile = cached
          } else {
            val drawable = state.result.drawable
            coroutineScope.launch {
              val analyzed =
                withContext(Dispatchers.Default) {
                  val bmp =
                    (drawable as? BitmapDrawable)?.bitmap
                      ?: runCatching { drawable.toBitmap() }.getOrNull()
                  bmp?.let { LogoContrastAnalyzer.analyzeBitmap(it) }
                }
              if (analyzed != null) {
                LogoContrastAnalyzer.cacheProfile(logoUrl, analyzed)
                profile = analyzed
              }
            }
          }
        }
      },
      modifier = Modifier.fillMaxSize(),
    ) {
      val state by painter.state.collectAsState()
      when (state) {
        is AsyncImagePainter.State.Success -> SubcomposeAsyncImageContent()
        is AsyncImagePainter.State.Loading ->
          FallbackShield(
            accentColor = accentColor.copy(alpha = 0.35f),
            teamName = teamName,
            size = size * 0.72f,
          )
        else ->
          FallbackShield(
            accentColor = accentColor,
            teamName = teamName,
            size = size * 0.72f,
          )
      }
    }
  }
}

@Composable
private fun FallbackShield(
  accentColor: Color,
  teamName: String,
  size: Dp,
) {
  Icon(
    imageVector = Icons.Rounded.Shield,
    contentDescription = stringResource(R.string.cd_team_logo, teamName),
    tint = accentColor.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(size),
  )
}
