package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.domain.model.DataSource
import com.example.domain.model.FollowedTeam
import com.example.ui.theme.LogoContrastAnalyzer
import com.example.ui.theme.SportsBallTheme
import com.example.ui.theme.TeamColorUtils

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IdleTeamCard(
  team: FollowedTeam,
  onLongPress: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val neutralSurface = MaterialTheme.colorScheme.surfaceContainerHighest
  val isDarkTheme = isSystemInDarkTheme()
  val accentColor =
    TeamColorUtils.resolveTeamAccentColor(
      primaryHex = team.primaryColorHex,
      alternateHex = team.alternateColorHex,
      isDarkTheme = isDarkTheme,
      fallback = MaterialTheme.colorScheme.primary,
    )

  var logoProfile by remember(team.logoUrl) {
    mutableStateOf(LogoContrastAnalyzer.getCachedProfile(team.logoUrl))
  }

  val targetPalette =
    remember(logoProfile, team.primaryColorHex, team.alternateColorHex, isDarkTheme, neutralSurface, team.logoUrl) {
      if (team.logoUrl.isNullOrBlank() || logoProfile == null) {
        LogoContrastAnalyzer.resolveCardPalette(
          profile = null,
          primaryHex = null,
          alternateHex = null,
          isDarkTheme = isDarkTheme,
          neutralSurface = neutralSurface,
        )
      } else {
        LogoContrastAnalyzer.resolveCardPalette(
          profile = logoProfile,
          primaryHex = team.primaryColorHex,
          alternateHex = team.alternateColorHex,
          isDarkTheme = isDarkTheme,
          neutralSurface = neutralSurface,
        )
      }
    }

  val animatedBgColor by
    animateColorAsState(
      targetValue = targetPalette.backgroundColor,
      animationSpec = tween(durationMillis = 240),
      label = "idle_card_bg",
    )
  val animatedBorderColor by
    animateColorAsState(
      targetValue = targetPalette.borderColor,
      animationSpec = tween(durationMillis = 240),
      label = "idle_card_border",
    )

  val haptics = LocalHapticFeedback.current

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = animatedBgColor),
    elevation =
      CardDefaults.cardElevation(
        defaultElevation = 6.dp,
        pressedElevation = 8.dp,
      ),
    border = BorderStroke(1.dp, animatedBorderColor),
    modifier =
      modifier
        .fillMaxWidth()
        .height(176.dp)
        .semantics { contentDescription = team.name }
        .testTag("idle_team_card_${team.id}"),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier.fillMaxSize()
          .background(animatedBgColor)
          .combinedClickable(
            onClick = {},
            onLongClick = {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              onLongPress()
            },
          )
          .padding(24.dp),
    ) {
      TeamLogoBadge(
        logoUrl = team.logoUrl,
        teamName = team.name,
        accentColor = accentColor,
        size = 104.dp,
        onProfileResolved = { resolved ->
          if (resolved != null && resolved != logoProfile) {
            logoProfile = resolved
          }
        },
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun IdleTeamCardPreview() {
  SportsBallTheme {
    IdleTeamCard(
      team =
        FollowedTeam(
          id = "espn:football:nfl:8",
          source = DataSource.ESPN,
          externalTeamId = "8",
          sportSlug = "football",
          leagueSlug = "nfl",
          sportDisplayName = "American Football",
          leagueDisplayName = "NFL",
          name = "Detroit Lions",
          shortName = "Lions",
          abbreviation = "DET",
          primaryColorHex = "#0076B6",
          alternateColorHex = "#B0B7BC",
          logoUrl = null,
        ),
      onLongPress = {},
      modifier = Modifier.padding(16.dp),
    )
  }
}
