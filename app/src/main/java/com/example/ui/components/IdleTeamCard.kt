package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DataSource
import com.example.domain.model.FollowedTeam
import com.example.domain.model.NextGameInfo
import com.example.ui.theme.LogoContrastAnalyzer
import com.example.ui.theme.SportsBallTheme
import com.example.ui.theme.TeamColorUtils

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IdleTeamCard(
  team: FollowedTeam,
  onLongPress: () -> Unit,
  modifier: Modifier = Modifier,
  standingDisplay: String? = null,
  nextGame: NextGameInfo? = null,
  seasonEnded: Boolean = false,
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
    remember(
      logoProfile,
      team.primaryColorHex,
      team.alternateColorHex,
      isDarkTheme,
      neutralSurface,
      team.logoUrl,
    ) {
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

  val isLightBackground = animatedBgColor.luminance() > 0.18f
  val primaryTextColor = if (isLightBackground) Color(0xFF0F1715) else Color(0xFFF8FAFC)
  val secondaryTextColor = if (isLightBackground) Color(0xFF2F3C39) else Color(0xFFE3EAF0)

  val haptics = LocalHapticFeedback.current
  val showNextGame = !seasonEnded && nextGame != null
  val showNoUpcomingGame = !seasonEnded && nextGame == null
  val showNextSection = showNextGame || showNoUpcomingGame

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
        .heightIn(min = 112.dp)
        .semantics { contentDescription = team.name }
        .testTag("idle_team_card_${team.id}"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 112.dp)
          .background(animatedBgColor)
          .combinedClickable(
            onClick = {},
            onLongClick = {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              onLongPress()
            },
          )
          .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        TeamLogoBadge(
          logoUrl = team.logoUrl,
          teamName = team.name,
          accentColor = accentColor,
          size = 64.dp,
          onProfileResolved = { resolved ->
            if (resolved != null && resolved != logoProfile) {
              logoProfile = resolved
            }
          },
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(
          verticalArrangement = Arrangement.Top,
          modifier = Modifier.weight(1f),
        ) {
        val standingParts =
          standingDisplay.orEmpty()
            .split("•")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val (standingOnly, recordText) =
          when {
            seasonEnded -> {
              val record = standingDisplay?.trim()?.takeIf { it.isNotBlank() }
              (if (record != null) stringResource(R.string.label_last_season) else null) to record
            }
            standingParts.size >= 2 -> standingParts.dropLast(1).joinToString(" • ") to standingParts.last()
            else -> {
              val single = standingParts.firstOrNull()
              if (single != null && Regex("""^\d+-\d+(?:-\d+)?$""").matches(single)) {
                null to single
              } else {
                single to null
              }
            }
          }
        val standingLine =
          standingOnly ?: if (recordText == null) stringResource(R.string.status_no_standing) else null
        val hasRecord = !recordText.isNullOrBlank()
        val hasStanding = !standingLine.isNullOrBlank()

        Text(
          text = team.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = primaryTextColor,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.fillMaxWidth().testTag("idle_team_name_${team.id}"),
        )

        val hasSecondaryLine = hasRecord || hasStanding

        Spacer(modifier = Modifier.height(if (hasSecondaryLine) 4.dp else 0.dp))

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .then(if (hasSecondaryLine) Modifier else Modifier.height(0.dp))
        ) {
          if (hasRecord) {
            Text(
              text = recordText.orEmpty(),
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Bold,
              color = primaryTextColor,
              maxLines = 1,
              modifier = Modifier.alignByBaseline().testTag("idle_team_record_${team.id}"),
            )
          }
          if (hasRecord && hasStanding) {
            Text(
              text = " • ",
              style = MaterialTheme.typography.bodyMedium,
              color = secondaryTextColor,
              maxLines = 1,
              modifier = Modifier.alignByBaseline(),
            )
          }
          if (hasStanding) {
            Text(
              text = standingLine.orEmpty(),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              color = secondaryTextColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier =
                Modifier.weight(1f)
                  .alignByBaseline()
                  .testTag("idle_team_standing_${team.id}"),
            )
          }
        }

        }
      }

      if (showNextSection) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.width(64.dp),
          ) {
            if (showNextGame) {
              TeamLogoBadge(
                logoUrl = nextGame?.opponentLogoUrl,
                teamName = nextGame?.opponentName ?: nextGame?.matchupDisplay ?: team.name,
                accentColor = accentColor,
                size = 28.dp,
              )
            }
          }

          Spacer(modifier = Modifier.width(16.dp))

          Box(
            modifier =
              Modifier.weight(1f)
                .testTag("idle_team_next_game_${team.id}")
          ) {
            Column(
              verticalArrangement = Arrangement.spacedBy(1.dp),
              modifier = Modifier.then(if (showNextGame) Modifier else Modifier.height(0.dp)),
            ) {
              Text(
                text = nextGame?.dateTimeDisplay.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val watchText =
                when {
                  !nextGame?.watchDisplay.isNullOrBlank() ->
                    stringResource(R.string.label_watch_on, nextGame?.watchDisplay.orEmpty())
                  showNextGame -> stringResource(R.string.status_no_networks)
                  else -> ""
                }
              Text(
                text = watchText,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("idle_team_watch_${team.id}"),
              )
            }
            Text(
              text = if (showNoUpcomingGame) stringResource(R.string.status_no_upcoming_game) else "",
              style = MaterialTheme.typography.bodySmall,
              color = secondaryTextColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.then(if (showNoUpcomingGame) Modifier else Modifier.height(0.dp)),
            )
          }
        }
      }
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
      standingDisplay = "1st in NFC North • 12-2",
      nextGame =
        NextGameInfo(
          matchupDisplay = "@ Bears",
          dateTimeDisplay = "Sun, Dec 20 • 1:00 PM",
          opponentLogoUrl = null,
          opponentName = "Chicago Bears",
          watchDisplay = "Fox Sports",
        ),
      onLongPress = {},
      modifier = Modifier.padding(16.dp),
    )
  }
}
