package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.remote.BroadcastServiceCatalog
import com.example.domain.model.BroadcastNetwork
import com.example.domain.model.EventNoun
import com.example.domain.model.GameTeam
import com.example.domain.model.KeyPlay
import com.example.domain.model.LiveGame
import com.example.domain.model.SupportedLeagues
import com.example.ui.theme.SportsBallTheme
import com.example.ui.theme.TeamColorUtils

@Composable
fun LiveGameDetailsPane(
  game: LiveGame,
  isLiveActivityActive: Boolean = false,
  onToggleLiveActivity: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val watchServices =
    if (game.broadcasts.isNotEmpty()) {
      game.broadcasts
        .map { BroadcastServiceCatalog.translateToStreamingApp(it) }
        .distinctBy { it.name.trim().lowercase() }
    } else if (!game.gameUrl.isNullOrBlank()) {
      listOf(
        BroadcastNetwork(
          name = stringResource(R.string.action_open_game_link),
          serviceUrl = game.gameUrl,
        )
      )
    } else {
      emptyList()
    }

  val eventNoun =
    when (SupportedLeagues.watchEventNoun(game.sportSlug)) {
      EventNoun.GAME -> stringResource(R.string.event_noun_game)
      EventNoun.MATCH -> stringResource(R.string.event_noun_match)
      EventNoun.RACE -> stringResource(R.string.event_noun_race)
      EventNoun.FIGHT -> stringResource(R.string.event_noun_fight)
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 16.dp)
        .testTag("live_game_details_${game.eventId}"),
  ) {
    // Watch the game/match/race/fight section + Live Activity pin toggle
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = stringResource(R.string.heading_watch_the_event, eventNoun),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f).testTag("heading_watch_the_game_${game.eventId}"),
      )
      if (onToggleLiveActivity != null) {
        IconButton(
          onClick = onToggleLiveActivity,
          modifier = Modifier.testTag("pin_live_activity_${game.eventId}"),
        ) {
          Icon(
            imageVector =
              if (isLiveActivityActive) {
                Icons.Rounded.NotificationsActive
              } else {
                Icons.Rounded.NotificationsNone
              },
            contentDescription =
              if (isLiveActivityActive) {
                stringResource(R.string.action_live_activity_pinned)
              } else {
                stringResource(R.string.action_pin_live_activity)
              },
            tint =
              if (isLiveActivityActive) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.size(24.dp),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(10.dp))

    if (watchServices.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        watchServices.forEach { network ->
          WatchServiceRow(
            network = network,
            gameUrl = game.gameUrl,
            onWatch = { openWatchService(context, network, game.gameUrl) },
          )
        }
      }
    } else {
      Text(
        text = stringResource(R.string.status_no_networks),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(modifier = Modifier.height(32.dp))

    // Key plays section
    Text(
      text = stringResource(R.string.heading_key_plays),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.testTag("heading_key_plays_${game.eventId}"),
    )
    Spacer(modifier = Modifier.height(10.dp))

    if (game.keyPlays.isEmpty()) {
      Text(
        text = stringResource(R.string.status_no_key_plays),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        game.keyPlays.take(8).forEach { play ->
          KeyPlayRow(play = play)
        }
      }
    }
  }
}

@Composable
private fun WatchServiceRow(
  network: BroadcastNetwork,
  gameUrl: String?,
  onWatch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  // Prefer the broadcaster's own watch destination; use the game link only when the
  // broadcaster has no known service URL.
  val watchTargetUrl = network.serviceUrl ?: gameUrl

  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = modifier.fillMaxWidth().testTag("watch_service_row_${network.name}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      // Left: circular dynamically fetched logo + service name
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      ) {
        ServiceCircleLogo(
          logoUrl = network.logoUrl,
          serviceName = network.name,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
          Text(
            text = network.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!network.market.isNullOrBlank()) {
            Text(
              text = network.market.replaceFirstChar { it.uppercase() },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (!watchTargetUrl.isNullOrBlank() || !network.playStorePackageId.isNullOrBlank()) {
        FilledTonalButton(
          onClick = onWatch,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.testTag("watch_action_${network.name}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.action_watch),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

/**
 * Opens the streaming app directly when it is installed. If the app is missing, opens its Play
 * Store page. Falls back to the service web URL only when there is no app package.
 */
private fun openWatchService(context: Context, network: BroadcastNetwork, fallbackUrl: String?) {
  val packageId = network.playStorePackageId?.takeIf { it.isNotBlank() }
  if (packageId != null) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageId)
    if (launchIntent != null) {
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      if (runCatching { context.startActivity(launchIntent) }.isSuccess) return
    }
    val marketIntent =
      Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageId")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    if (runCatching { context.startActivity(marketIntent) }.isSuccess) return
    val storeWebIntent =
      Intent(
          Intent.ACTION_VIEW,
          Uri.parse("https://play.google.com/store/apps/details?id=$packageId"),
        )
        .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    if (runCatching { context.startActivity(storeWebIntent) }.isSuccess) return
  }
  val url = network.serviceUrl ?: fallbackUrl ?: return
  val webIntent =
    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  runCatching { context.startActivity(webIntent) }
}

@Composable
private fun ServiceCircleLogo(
  logoUrl: String?,
  serviceName: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainerHighest,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = modifier.size(40.dp).clip(CircleShape).testTag("service_logo_$serviceName"),
  ) {
    if (!logoUrl.isNullOrBlank()) {
      SubcomposeAsyncImage(
        model = logoUrl,
        contentDescription = stringResource(R.string.cd_service_logo, serviceName),
        contentScale = ContentScale.Crop,
        loading = { ServiceLogoFallback(serviceName) },
        error = { ServiceLogoFallback(serviceName) },
        modifier = Modifier.fillMaxSize().clip(CircleShape),
      )
    } else {
      ServiceLogoFallback(serviceName)
    }
  }
}

@Composable
private fun ServiceLogoFallback(serviceName: String) {
  Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
    Icon(
      imageVector = Icons.Rounded.LiveTv,
      contentDescription = stringResource(R.string.cd_service_logo, serviceName),
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun KeyPlayRow(
  play: KeyPlay,
  modifier: Modifier = Modifier,
) {
  val scoringAccent =
    TeamColorUtils.parseTeamColor(
      hex = play.teamColorHex,
      fallback = MaterialTheme.colorScheme.primary,
    )
  val containerColor =
    if (play.isScoringPlay) {
      scoringAccent.copy(alpha = 0.14f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerLow
    }
  val borderStroke =
    if (play.isScoringPlay) {
      BorderStroke(1.dp, scoringAccent.copy(alpha = 0.45f))
    } else {
      null
    }

  Surface(
    shape = MaterialTheme.shapes.small,
    color = containerColor,
    border = borderStroke,
    modifier =
      modifier
        .fillMaxWidth()
        .testTag(if (play.isScoringPlay) "scoring_play_${play.id}" else "key_play_${play.id}"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val timeLabel =
          listOf(play.periodDisplay, play.clockDisplay).filter { it.isNotBlank() }.joinToString(" • ")
        Text(
          text = timeLabel.ifBlank { "LIVE" },
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (play.isScoringPlay) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.SportsScore,
              contentDescription = null,
              tint = scoringAccent,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text =
                play.scoreSummary?.let { "${stringResource(R.string.label_scoring_play)} ($it)" }
                  ?: stringResource(R.string.label_scoring_play),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = play.text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (play.isScoringPlay) FontWeight.SemiBold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun LiveGameDetailsPanePreview() {
  SportsBallTheme {
    LiveGameDetailsPane(
      game =
        LiveGame(
          eventId = "1",
          sportSlug = "football",
          leagueSlug = "nfl",
          awayTeam = GameTeam("8", "Detroit Lions", "Lions", "DET", null, "#0076B6", 24, "24", false, true),
          homeTeam = GameTeam("3", "Chicago Bears", "Bears", "CHI", null, "#0B162A", 17, "17", true, false),
          statusDetail = "8:42 - 3rd",
          clockDisplay = "Q3 • 8:42",
          periodDisplay = "Q3",
          awayWinProbability = 0.72f,
          homeWinProbability = 0.28f,
          broadcasts =
            listOf(
              BroadcastNetwork("CBS", market = "national", playStorePackageId = "com.cbs.app"),
              BroadcastNetwork("Paramount+", market = "streaming", playStorePackageId = "com.cbs.app"),
            ),
          gameUrl = "https://www.espn.com",
          keyPlays =
            listOf(
              KeyPlay(
                id = "p1",
                clockDisplay = "8:55",
                periodDisplay = "Q3",
                text = "Jahmyr Gibbs 28 yd rush TOUCHDOWN.",
                isScoringPlay = true,
                teamColorHex = "#0076B6",
                scoreSummary = "24 - 17",
              ),
              KeyPlay(
                id = "p2",
                clockDisplay = "10:14",
                periodDisplay = "Q3",
                text = "Jared Goff pass complete to Amon-Ra St. Brown for 16 yds.",
                isScoringPlay = false,
              ),
            ),
        ),
      modifier = Modifier.padding(16.dp),
    )
  }
}
