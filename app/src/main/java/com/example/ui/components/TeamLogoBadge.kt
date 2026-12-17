package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import coil.compose.SubcomposeAsyncImage
import com.example.R

@Composable
fun TeamLogoBadge(
  logoUrl: String?,
  teamName: String,
  accentColor: Color,
  size: Dp,
  modifier: Modifier = Modifier,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier.size(size),
  ) {
    if (!logoUrl.isNullOrBlank()) {
      SubcomposeAsyncImage(
        model = logoUrl,
        contentDescription = stringResource(R.string.cd_team_logo, teamName),
        contentScale = ContentScale.Fit,
        error = { FallbackShield(accentColor = accentColor, teamName = teamName, size = size * 0.72f) },
        loading = { FallbackShield(accentColor = accentColor.copy(alpha = 0.35f), teamName = teamName, size = size * 0.72f) },
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      FallbackShield(accentColor = accentColor, teamName = teamName, size = size * 0.72f)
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
