package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.BroadcastNetwork
import com.example.domain.model.GameTeam
import com.example.domain.model.KeyPlay
import com.example.domain.model.LiveGame
import com.example.ui.theme.SportsBallTheme
import com.example.ui.theme.TeamColorUtils
import kotlin.math.roundToInt

@Composable
fun LiveGameCard(
  game: LiveGame,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val neutralSurface = MaterialTheme.colorScheme.surfaceContainerHighest
  val awayColor =
    TeamColorUtils.resolveTeamAccentColor(
      primaryHex = game.awayTeam.primaryColorHex,
      alternateHex = null,
      isDarkTheme = androidx.compose.foundation.isSystemInDarkTheme(),
      fallback = MaterialTheme.colorScheme.primary,
    )
  val homeColor =
    TeamColorUtils.resolveTeamAccentColor(
      primaryHex = game.homeTeam.primaryColorHex,
      alternateHex = null,
      isDarkTheme = androidx.compose.foundation.isSystemInDarkTheme(),
      fallback = MaterialTheme.colorScheme.tertiary,
    )
  val separatorColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)

  val targetAwayProbability =
    game.awayWinProbability.takeIf { it.isFinite() }?.coerceIn(0.02f, 0.98f) ?: 0.5f
  val animatedAwayProb by
    animateFloatAsState(
      targetValue = targetAwayProbability,
      animationSpec = tween(durationMillis = 450),
      label = "away_win_prob",
    )
  val awayGradientAlpha = 0.06f + 0.18f * animatedAwayProb
  val homeGradientAlpha = 0.06f + 0.18f * (1f - animatedAwayProb)
  val awayTint = awayColor.copy(alpha = awayGradientAlpha).compositeOver(neutralSurface)
  val homeTint = homeColor.copy(alpha = homeGradientAlpha).compositeOver(neutralSurface)
  val cardSurfaceBrush = Brush.horizontalGradient(0f to awayTint, 1f to homeTint)
  val awayGlowAlpha = 0.10f + 0.28f * animatedAwayProb
  val homeGlowAlpha = 0.10f + 0.28f * (1f - animatedAwayProb)

  ElevatedCard(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.elevatedCardColors(containerColor = neutralSurface),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 6.dp),
    modifier = modifier.fillMaxWidth().testTag("live_game_card_${game.eventId}"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .drawBehind {
            drawRect(brush = cardSurfaceBrush)
            val glowRadius = size.width * 0.9f
            drawRect(
              brush =
                Brush.radialGradient(
                  colors = listOf(awayColor.copy(alpha = awayGlowAlpha), Color.Transparent),
                  center = Offset(0f, size.height * 0.4f),
                  radius = glowRadius,
                )
            )
            drawRect(
              brush =
                Brush.radialGradient(
                  colors = listOf(homeColor.copy(alpha = homeGlowAlpha), Color.Transparent),
                  center = Offset(size.width, size.height * 0.4f),
                  radius = glowRadius,
                )
            )
          }
          .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
          .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
      // Split matchup area: Away (left) | Diagonal separator + VS + Clock (center) | Home (right)
      Box(modifier = Modifier.fillMaxWidth().height(172.dp)) {
        // Simple diagonal separator in secondary text color, broken by a gap for VS and clock
        Canvas(modifier = Modifier.fillMaxSize()) {
          val cx = size.width / 2f
          val cy = size.height / 2f
          val dx = 22.dp.toPx()
          val startX = cx + dx
          val startY = 8.dp.toPx()
          val endX = cx - dx
          val endY = size.height - 8.dp.toPx()
          val totalDy = (endY - startY).coerceAtLeast(1f)
          val gapHalf = 34.dp.toPx()
          val tTopEnd = ((cy - gapHalf - startY) / totalDy).coerceIn(0f, 0.45f)
          val tBottomStart = ((cy + gapHalf - startY) / totalDy).coerceIn(0.55f, 1f)
          val strokeWidth = 2.dp.toPx()

          drawLine(
            color = separatorColor,
            start = Offset(startX, startY),
            end = Offset(startX + (endX - startX) * tTopEnd, startY + totalDy * tTopEnd),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
          )
          drawLine(
            color = separatorColor,
            start = Offset(startX + (endX - startX) * tBottomStart, startY + totalDy * tBottomStart),
            end = Offset(endX, endY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
          )
        }

        Row(
          modifier = Modifier.fillMaxSize(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Left (Away) team logo & score
          TeamScoreColumn(
            team = game.awayTeam,
            accentColor = awayColor,
            parentSurfaceColor = neutralSurface,
            scoreTestTag = "away_score_${game.eventId}",
            modifier = Modifier.weight(1f),
          )

          // Center VS text + game clock right below it, without containers
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.width(88.dp).fillMaxHeight(),
          ) {
            Text(
              text = stringResource(R.string.label_vs),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag("vs_label"),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = game.clockDisplay,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              maxLines = 1,
              modifier = Modifier.testTag("game_clock_${game.eventId}"),
            )
          }

          // Right (Home) team logo & score
          TeamScoreColumn(
            team = game.homeTeam,
            accentColor = homeColor,
            parentSurfaceColor = neutralSurface,
            scoreTestTag = "home_score_${game.eventId}",
            modifier = Modifier.weight(1f),
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Live win probability bar at bottom of card
      WinProbabilityBar(
        awayAbbreviation = game.awayTeam.abbreviation,
        homeAbbreviation = game.homeTeam.abbreviation,
        awayProbability = animatedAwayProb,
        awayColor = awayColor,
        homeColor = homeColor,
        modifier = Modifier.fillMaxWidth().testTag("win_probability_bar_${game.eventId}"),
      )
    }
  }
}

@Composable
private fun TeamScoreColumn(
  team: GameTeam,
  accentColor: Color,
  parentSurfaceColor: Color,
  scoreTestTag: String,
  modifier: Modifier = Modifier,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier.fillMaxHeight().padding(horizontal = 4.dp),
  ) {
    TeamLogoBadge(
      logoUrl = team.logoUrl,
      teamName = team.name,
      accentColor = accentColor,
      size = 84.dp,
      primaryHex = team.primaryColorHex,
      parentSurfaceColor = parentSurfaceColor,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text = team.scoreDisplay,
      style = MaterialTheme.typography.displaySmall,
      fontWeight = if (team.isLeading) FontWeight.ExtraBold else FontWeight.Normal,
      color =
        if (team.isLeading) {
          MaterialTheme.colorScheme.onSurface
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      modifier = Modifier.testTag(scoreTestTag),
    )
  }
}

@Composable
private fun WinProbabilityBar(
  awayAbbreviation: String,
  homeAbbreviation: String,
  awayProbability: Float,
  awayColor: Color,
  homeColor: Color,
  modifier: Modifier = Modifier,
) {
  val safeAwayProbability =
    awayProbability.takeIf { it.isFinite() }?.coerceIn(0.02f, 0.98f) ?: 0.5f
  val awayPct = (safeAwayProbability * 100f).roundToInt().coerceIn(1, 99)
  val homePct = (100 - awayPct).coerceIn(1, 99)

  Column(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "$awayAbbreviation $awayPct%",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = stringResource(R.string.label_win_probability),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "$homePct% $homeAbbreviation",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth().height(10.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ProbabilityBar(
        color = awayColor,
        modifier = Modifier.weight(safeAwayProbability).fillMaxHeight(),
      )
      ProbabilityBar(
        color = homeColor,
        modifier = Modifier.weight(1f - safeAwayProbability).fillMaxHeight(),
      )
    }
  }
}

@Composable
private fun ProbabilityBar(color: Color, modifier: Modifier = Modifier) {
  Box(modifier = modifier.clip(RoundedCornerShape(50)).background(color))
}

@Preview(showBackground = true)
@Composable
private fun LiveGameCardPreview() {
  SportsBallTheme {
    LiveGameCard(
      game =
        LiveGame(
          eventId = "401671789",
          sportSlug = "football",
          leagueSlug = "nfl",
          awayTeam =
            GameTeam(
              id = "8",
              name = "Detroit Lions",
              shortName = "Lions",
              abbreviation = "DET",
              logoUrl = null,
              primaryColorHex = "#0076B6",
              score = 24,
              scoreDisplay = "24",
              isHome = false,
              isLeading = true,
            ),
          homeTeam =
            GameTeam(
              id = "3",
              name = "Chicago Bears",
              shortName = "Bears",
              abbreviation = "CHI",
              logoUrl = null,
              primaryColorHex = "#0B162A",
              score = 17,
              scoreDisplay = "17",
              isHome = true,
              isLeading = false,
            ),
          statusDetail = "8:42 - 3rd Quarter",
          clockDisplay = "8:42 - 3rd",
          periodDisplay = "Period 3",
          awayWinProbability = 0.72f,
          homeWinProbability = 0.28f,
          broadcasts = listOf(BroadcastNetwork("CBS"), BroadcastNetwork("Paramount+")),
          gameUrl = "https://www.espn.com/nfl/game/_/gameId/401671789",
          keyPlays =
            listOf(
              KeyPlay(
                id = "1",
                clockDisplay = "8:55",
                periodDisplay = "3rd",
                text = "J. Gibbs 28 yd rush TOUCHDOWN.",
                isScoringPlay = true,
              )
            ),
        ),
      modifier = Modifier.padding(16.dp),
    )
  }
}
