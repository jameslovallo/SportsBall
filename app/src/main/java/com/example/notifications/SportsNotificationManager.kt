package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.widget.RemoteViews
import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.LiveGame
import com.example.ui.theme.TeamColorUtils
import kotlin.math.roundToInt

interface NotificationCoordinator {
  fun currentSettings(): NotificationSettingsState

  fun setScoreAlertsEnabled(enabled: Boolean)

  fun setLiveActivityEnabled(enabled: Boolean)

  fun setLiveActivityStyle(style: LiveActivityStyle)

  fun pinLiveGame(eventId: String, game: LiveGame?)

  fun unpinLiveGame(eventId: String)

  suspend fun onDashboardUpdated(
    liveGames: List<LiveGame>,
    trackedTeamIds: Set<String> = emptySet(),
  )
}

class NoOpNotificationCoordinator : NotificationCoordinator {
  private var settings = NotificationSettingsState()

  override fun currentSettings(): NotificationSettingsState = settings

  override fun setScoreAlertsEnabled(enabled: Boolean) {
    settings = settings.copy(scoreAlertsEnabled = enabled)
  }

  override fun setLiveActivityEnabled(enabled: Boolean) {
    settings = settings.copy(liveActivityEnabled = enabled)
  }

  override fun setLiveActivityStyle(style: LiveActivityStyle) {
    settings = settings.copy(liveActivityStyle = style)
  }

  override fun pinLiveGame(eventId: String, game: LiveGame?) {
    settings =
      settings.copy(
        pinnedEventIds = settings.pinnedEventIds + eventId,
        dismissedEventIds = settings.dismissedEventIds - eventId,
      )
  }

  override fun unpinLiveGame(eventId: String) {
    settings =
      settings.copy(
        pinnedEventIds = settings.pinnedEventIds - eventId,
        dismissedEventIds = settings.dismissedEventIds + eventId,
      )
  }

  override suspend fun onDashboardUpdated(
    liveGames: List<LiveGame>,
    trackedTeamIds: Set<String>,
  ) = Unit
}

class SportsNotificationManager(
  context: Context,
  private val preferencesStore: NotificationPreferencesStore,
  private val scoreChangeDetector: ScoreChangeDetector,
  private val bitmapLoader: NotificationBitmapLoader,
) : NotificationCoordinator {

  private val appContext = context.applicationContext
  private val notificationManager =
    appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  private val activeLiveNotificationIds = mutableSetOf<String>()

  init {
    ensureChannels()
  }

  fun ensureChannels() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

    val scoreChannel =
      NotificationChannel(
          CHANNEL_SCORE_CHANGES,
          appContext.getString(R.string.channel_score_changes_name),
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply {
          description = appContext.getString(R.string.channel_score_changes_desc)
          enableVibration(true)
        }

    val liveChannel =
      NotificationChannel(
          CHANNEL_LIVE_ACTIVITY,
          appContext.getString(R.string.channel_live_activity_name),
          NotificationManager.IMPORTANCE_LOW,
        )
        .apply {
          description = appContext.getString(R.string.channel_live_activity_desc)
          setShowBadge(false)
        }

    notificationManager.createNotificationChannel(scoreChannel)
    notificationManager.createNotificationChannel(liveChannel)
  }

  fun hasPostNotificationPermission(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }

  fun canPostPromotedNotifications(): Boolean =
    if (Build.VERSION.SDK_INT >= 36) {
      runCatching { notificationManager.canPostPromotedNotifications() }.getOrDefault(false)
    } else {
      false
    }

  override fun currentSettings(): NotificationSettingsState = preferencesStore.getSettings()

  override fun setScoreAlertsEnabled(enabled: Boolean) {
    preferencesStore.setScoreAlertsEnabled(enabled)
  }

  override fun setLiveActivityEnabled(enabled: Boolean) {
    preferencesStore.setLiveActivityEnabled(enabled)
    if (!enabled) {
      cancelAllLiveActivities()
    }
  }

  override fun setLiveActivityStyle(style: LiveActivityStyle) {
    preferencesStore.setLiveActivityStyle(style)
  }

  override fun pinLiveGame(eventId: String, game: LiveGame?) {
    preferencesStore.pinEvent(eventId)
  }

  override fun unpinLiveGame(eventId: String) {
    preferencesStore.unpinOrDismissEvent(eventId)
    cancelLiveNotification(eventId)
  }

  override suspend fun onDashboardUpdated(
    liveGames: List<LiveGame>,
    trackedTeamIds: Set<String>,
  ) {
    val distinctGames = liveGames.distinctBy { it.eventId }
    val activeEventIds = distinctGames.map { it.eventId }.toSet()
    preferencesStore.clearDismissedIfNotLive(activeEventIds)

    val settings = preferencesStore.getSettings()
    val alerts = scoreChangeDetector.evaluate(distinctGames)

    if (!hasPostNotificationPermission()) {
      return
    }

    if (settings.scoreAlertsEnabled) {
      alerts.forEach { alert -> postScoreChangeNotification(alert) }
    }

    val liveTargetGames =
      distinctGames.filter { game ->
        val isPinned = game.eventId in settings.pinnedEventIds
        val isDismissed = game.eventId in settings.dismissedEventIds
        (settings.liveActivityEnabled && !isDismissed) || isPinned
      }

    // Cancel any live activity notifications for games that finished or were unpinned
    val targetIds = liveTargetGames.map { it.eventId }.toSet()
    val toCancel = activeLiveNotificationIds.filter { it !in targetIds }
    toCancel.forEach { cancelLiveNotification(it) }
    distinctGames
      .filter { it.eventId !in targetIds }
      .forEach { cancelLiveNotification(it.eventId) }

    liveTargetGames.forEach { game ->
      postLiveActivityNotification(game.withTrackedTeamsFirst(trackedTeamIds), settings.liveActivityStyle)
    }
  }

  suspend fun postScoreChangeNotification(alert: ScoreChangeAlert) {
    if (!hasPostNotificationPermission()) return
    ensureChannels()

    val game = alert.game
    val title =
      if (alert.scoringTeam != null) {
        appContext.getString(
          R.string.notif_score_team_scored,
          alert.scoringTeam.shortName,
          game.awayTeam.abbreviation,
          game.awayTeam.score,
          game.homeTeam.score,
          game.homeTeam.abbreviation,
        )
      } else {
        appContext.getString(
          R.string.notif_score_title,
          game.awayTeam.abbreviation,
          game.awayTeam.score,
          game.homeTeam.score,
          game.homeTeam.abbreviation,
        )
      }

    val body =
      listOfNotNull(
          game.clockDisplay.takeIf { it.isNotBlank() },
          alert.scoringPlayText?.takeIf { it.isNotBlank() },
        )
        .joinToString(" • ")
        .ifBlank { game.statusDetail }

    val teamColor = resolveColorInt(alert.scoringTeam?.primaryColorHex ?: game.awayTeam.primaryColorHex)
    val largeIcon =
      alert.scoringTeam?.let { team ->
        bitmapLoader.loadTeamLogo(team.logoUrl, maxSizePx = 128)
          ?: LiveCardBitmapRenderer.renderFallbackBadgeBitmap(96, teamColor, team.abbreviation)
      }

    val builder =
      NotificationCompat.Builder(appContext, CHANNEL_SCORE_CHANGES)
        .setSmallIcon(R.drawable.ic_stat_sportsball)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setColor(teamColor)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_EVENT)
        .setAutoCancel(true)
        .setContentIntent(createOpenAppPendingIntent(game.eventId))

    if (largeIcon != null) {
      builder.setLargeIcon(largeIcon)
    }

    createWatchPendingIntent(game.eventId, game.gameUrl)?.let { watchIntent ->
      builder.addAction(
        0,
        appContext.getString(R.string.notif_action_watch),
        watchIntent,
      )
    }

    val notifId = scoreNotificationId(game.eventId)
    notifySafely(notifId, builder.build())
  }

  suspend fun postLiveActivityNotification(
    game: LiveGame,
    style: LiveActivityStyle,
  ) {
    if (!hasPostNotificationPermission()) return
    ensureChannels()

    val notifId = LiveActivityActionReceiver.liveNotificationId(game.eventId)
    val notification =
      if (style == LiveActivityStyle.PROMOTED_LIVE_UPDATE && Build.VERSION.SDK_INT >= 36) {
        buildPromotedLiveUpdateNotification(game, notifId)
      } else {
        buildFullGameCardNotification(game, notifId)
      }

    if (notifySafely(notifId, notification)) {
      activeLiveNotificationIds += game.eventId
    }
  }

  private suspend fun buildFullGameCardNotification(
    game: LiveGame,
    notifId: Int,
  ): Notification {
    val isNight =
      (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

    val awayColor = resolveColorInt(game.awayTeam.primaryColorHex, isDark = isNight)
    val homeColor = resolveColorInt(game.homeTeam.primaryColorHex, isDark = isNight)
    val baseSurface = ContextCompat.getColor(appContext, R.color.notification_card_surface)
    val surfaceColor = Color(baseSurface)
    val awayBarColor =
      TeamColorUtils.resolveContrastingColor(Color(awayColor), surfaceColor).toArgb()
    val homeBarColor =
      TeamColorUtils.resolveContrastingColor(Color(homeColor), surfaceColor).toArgb()
    val primaryText = ContextCompat.getColor(appContext, R.color.notification_text_primary)
    val secondaryText = ContextCompat.getColor(appContext, R.color.notification_text_secondary)

    val awayBitmap =
      bitmapLoader.loadTeamLogo(game.awayTeam.logoUrl, maxSizePx = 256)?.let {
        LiveCardBitmapRenderer.ensureLogoContrastBitmap(
          logoBitmap = it,
          parentSurfaceColor = baseSurface,
          primaryHex = game.awayTeam.primaryColorHex,
          isDarkTheme = isNight,
        )
      } ?: LiveCardBitmapRenderer.renderFallbackBadgeBitmap(112, awayColor, game.awayTeam.abbreviation)
    val homeBitmap =
      bitmapLoader.loadTeamLogo(game.homeTeam.logoUrl, maxSizePx = 256)?.let {
        LiveCardBitmapRenderer.ensureLogoContrastBitmap(
          logoBitmap = it,
          parentSurfaceColor = baseSurface,
          primaryHex = game.homeTeam.primaryColorHex,
          isDarkTheme = isNight,
        )
      } ?: LiveCardBitmapRenderer.renderFallbackBadgeBitmap(112, homeColor, game.homeTeam.abbreviation)

    // Match the in-app LiveGameCard divider geometry: 22dp sideways slope in a 172dp tall area,
    // with a 34dp half-gap around the centered VS label and a 2dp stroke.
    val dividerBitmap =
      LiveCardBitmapRenderer.renderDiagonalDividerBitmap(
        widthPx = 656,
        heightPx = 344,
        lineColor = secondaryText,
        dxFraction = 44f / 656f,
        gapHalfFraction = 68f / 344f,
        strokeWidthFraction = 4f / 344f,
      )
    val winProbBitmap =
      LiveCardBitmapRenderer.renderWinProbabilityBitmap(
        widthPx = 440,
        heightPx = 14,
        awayProbability = game.awayWinProbability,
        awayColor = awayBarColor,
        homeColor = homeBarColor,
        trackColor = android.graphics.Color.TRANSPARENT,
      )

    val awayPct = (normalizedAwayProbability(game.awayWinProbability) * 100f).roundToInt().coerceIn(1, 99)
    val homePct = (100 - awayPct).coerceIn(1, 99)

    val collapsedViews =
      RemoteViews(appContext.packageName, R.layout.notification_live_game_collapsed).apply {
        setImageViewBitmap(R.id.notif_collapsed_away_logo, awayBitmap)
        setImageViewBitmap(R.id.notif_collapsed_home_logo, homeBitmap)
        setTextViewText(
          R.id.notif_collapsed_away_text,
          boldIfLeading("${game.awayTeam.abbreviation} ${game.awayTeam.scoreDisplay}", game.awayTeam.isLeading),
        )
        setTextViewText(
          R.id.notif_collapsed_home_text,
          boldIfLeading("${game.homeTeam.scoreDisplay} ${game.homeTeam.abbreviation}", game.homeTeam.isLeading),
        )
        setTextViewText(R.id.notif_collapsed_clock, game.clockDisplay)
        setImageViewBitmap(R.id.notif_collapsed_win_prob, winProbBitmap)
      }

    val expandedViews =
      RemoteViews(appContext.packageName, R.layout.notification_live_game_expanded).apply {
        setImageViewBitmap(R.id.notif_expanded_divider, dividerBitmap)
        setImageViewBitmap(R.id.notif_expanded_away_logo, awayBitmap)
        setImageViewBitmap(R.id.notif_expanded_home_logo, homeBitmap)
        setTextViewText(
          R.id.notif_expanded_away_score,
          boldIfLeading(game.awayTeam.scoreDisplay, game.awayTeam.isLeading),
        )
        setTextColor(
          R.id.notif_expanded_away_score,
          if (game.awayTeam.isLeading) primaryText else secondaryText,
        )
        setTextViewText(
          R.id.notif_expanded_home_score,
          boldIfLeading(game.homeTeam.scoreDisplay, game.homeTeam.isLeading),
        )
        setTextColor(
          R.id.notif_expanded_home_score,
          if (game.homeTeam.isLeading) primaryText else secondaryText,
        )
        setTextViewText(R.id.notif_expanded_clock, game.clockDisplay)
        setTextViewText(R.id.notif_expanded_away_prob, "${game.awayTeam.abbreviation} $awayPct%")
        setTextViewText(R.id.notif_expanded_home_prob, "$homePct% ${game.homeTeam.abbreviation}")
        setImageViewBitmap(R.id.notif_expanded_win_prob, winProbBitmap)
      }

    val builder =
      NotificationCompat.Builder(appContext, CHANNEL_LIVE_ACTIVITY)
        .setSmallIcon(R.drawable.ic_stat_sportsball)
        .setContentTitle(
          appContext.getString(
            R.string.notif_live_activity_title,
            game.awayTeam.abbreviation,
            game.awayTeam.score,
            game.homeTeam.score,
            game.homeTeam.abbreviation,
          )
        )
        .setContentText(game.clockDisplay)
        .setSubText(game.clockDisplay)
        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        .setCustomContentView(collapsedViews)
        .setCustomBigContentView(expandedViews)
        .setColor(awayColor)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setCategory(NotificationCompat.CATEGORY_EVENT)
        .setContentIntent(createOpenAppPendingIntent(game.eventId))
        .setDeleteIntent(createDismissPendingIntent(game.eventId, notifId))
        .addAction(
          0,
          appContext.getString(R.string.notif_action_unpin),
          createUnpinPendingIntent(game.eventId, notifId),
        )

    createWatchPendingIntent(game.eventId, game.gameUrl)?.let { watchIntent ->
      builder.addAction(
        0,
        appContext.getString(R.string.notif_action_watch),
        watchIntent,
      )
    }

    return builder.build()
  }

  private suspend fun buildPromotedLiveUpdateNotification(
    game: LiveGame,
    notifId: Int,
  ): Notification {
    val isNight =
      (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val awayColor = resolveColorInt(game.awayTeam.primaryColorHex, isDark = isNight)
    val homeColor = resolveColorInt(game.homeTeam.primaryColorHex, isDark = isNight)
    val awayPct = (normalizedAwayProbability(game.awayWinProbability) * 100f).roundToInt().coerceIn(1, 99)
    val homePct = (100 - awayPct).coerceIn(1, 99)

    val title = "${game.awayTeam.abbreviation} ${game.awayTeam.score} - ${game.homeTeam.score} ${game.homeTeam.abbreviation}"
    val latestPlay = game.keyPlays.firstOrNull()?.text
    val contentText =
      listOfNotNull(
          "${game.awayTeam.abbreviation} $awayPct% • $homePct% ${game.homeTeam.abbreviation}",
          latestPlay,
        )
        .joinToString(" | ")

    if (Build.VERSION.SDK_INT >= 36) {
      val awayWeight = awayPct.coerceAtLeast(1)
      val homeWeight = homePct.coerceAtLeast(1)
      val progressStyle =
        Notification.ProgressStyle()
          .setStyledByProgress(false)
          .setProgress(awayWeight)
          .setProgressSegments(
            listOf(
              Notification.ProgressStyle.Segment(awayWeight).setColor(awayColor),
              Notification.ProgressStyle.Segment(homeWeight).setColor(homeColor),
            )
          )
          .setProgressPoints(
            listOf(
              Notification.ProgressStyle.Point(awayWeight).setColor(android.graphics.Color.WHITE)
            )
          )

      val leadingTeam = if (game.homeTeam.isLeading) game.homeTeam else game.awayTeam
      val leadingColor = if (game.homeTeam.isLeading) homeColor else awayColor
      val badgeBitmap =
        bitmapLoader.loadTeamLogo(leadingTeam.logoUrl, maxSizePx = 128)
          ?: LiveCardBitmapRenderer.renderFallbackBadgeBitmap(96, leadingColor, leadingTeam.abbreviation)

      val chipText = "${game.awayTeam.abbreviation} ${game.awayTeam.score}-${game.homeTeam.score}"
      val builder =
        Notification.Builder(appContext, CHANNEL_LIVE_ACTIVITY)
          .setSmallIcon(R.drawable.ic_stat_sportsball)
          .setLargeIcon(Icon.createWithBitmap(badgeBitmap))
          .setContentTitle(title)
          .setContentText(contentText)
          .setSubText(game.clockDisplay)
          .setShortCriticalText(chipText)
          .setStyle(progressStyle)
          .setColor(leadingColor)
          .setOngoing(true)
          .setOnlyAlertOnce(true)
          .setShowWhen(false)
          .setVisibility(Notification.VISIBILITY_PUBLIC)
          .addExtras(android.os.Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
          .setContentIntent(createOpenAppPendingIntent(game.eventId))
          .setDeleteIntent(createDismissPendingIntent(game.eventId, notifId))
          .addAction(
            Notification.Action.Builder(
                null,
                appContext.getString(R.string.notif_action_unpin),
                createUnpinPendingIntent(game.eventId, notifId),
              )
              .build()
          )
      runCatching {
        Notification.Builder::class.java
          .getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
          .invoke(builder, true)
      }

      createWatchPendingIntent(game.eventId, game.gameUrl)?.let { watchIntent ->
        builder.addAction(
          Notification.Action.Builder(
              null,
              appContext.getString(R.string.notif_action_watch),
              watchIntent,
            )
            .build()
        )
      }
      return builder.build()
    }

    // Fallback for API < 36
    return NotificationCompat.Builder(appContext, CHANNEL_LIVE_ACTIVITY)
      .setSmallIcon(R.drawable.ic_stat_sportsball)
      .setContentTitle(title)
      .setContentText(contentText)
      .setSubText(game.clockDisplay)
      .setProgress(100, awayPct, false)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setContentIntent(createOpenAppPendingIntent(game.eventId))
      .setDeleteIntent(createDismissPendingIntent(game.eventId, notifId))
      .addAction(
        0,
        appContext.getString(R.string.notif_action_unpin),
        createUnpinPendingIntent(game.eventId, notifId),
      )
      .build()
  }

  fun cancelLiveNotification(eventId: String) {
    val notifId = LiveActivityActionReceiver.liveNotificationId(eventId)
    NotificationManagerCompat.from(appContext).cancel(notifId)
    activeLiveNotificationIds.remove(eventId)
  }

  fun cancelAllLiveActivities() {
    activeLiveNotificationIds.toList().forEach { cancelLiveNotification(it) }
  }

  private fun notifySafely(notifId: Int, notification: Notification): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      return false
    }
    NotificationManagerCompat.from(appContext).notify(notifId, notification)
    return true
  }

  private fun normalizedAwayProbability(raw: Float): Float =
    if (raw.isFinite()) raw.coerceIn(0.02f, 0.98f) else 0.5f

  private fun boldIfLeading(text: String, isLeading: Boolean): CharSequence {
    val spannable = SpannableString(text)
    val style = if (isLeading) Typeface.BOLD else Typeface.NORMAL
    spannable.setSpan(StyleSpan(style), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return spannable
  }

  @ColorInt
  private fun resolveColorInt(hex: String?, isDark: Boolean = false): Int =
    TeamColorUtils.resolveTeamAccentColor(
        primaryHex = hex,
        alternateHex = null,
        isDarkTheme = isDark,
        fallback = Color(0xFF0076B6),
      )
      .toArgb()

  private fun scoreNotificationId(eventId: String): Int =
    10_000 + (eventId.hashCode() and 0x0FFF_FFFF)

  private fun createOpenAppPendingIntent(eventId: String): PendingIntent {
    val intent =
      Intent(appContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_EVENT_ID, eventId)
      }
    return PendingIntent.getActivity(
      appContext,
      ("open_$eventId").hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun createWatchPendingIntent(eventId: String, gameUrl: String?): PendingIntent? {
    if (gameUrl.isNullOrBlank()) return null
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(gameUrl))
    return PendingIntent.getActivity(
      appContext,
      ("watch_$eventId").hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun createUnpinPendingIntent(eventId: String, notifId: Int): PendingIntent {
    val intent =
      Intent(appContext, LiveActivityActionReceiver::class.java).apply {
        action = LiveActivityActionReceiver.ACTION_UNPIN_LIVE_ACTIVITY
        putExtra(LiveActivityActionReceiver.EXTRA_EVENT_ID, eventId)
        putExtra(LiveActivityActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
      }
    return PendingIntent.getBroadcast(
      appContext,
      ("unpin_$eventId").hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun createDismissPendingIntent(eventId: String, notifId: Int): PendingIntent {
    val intent =
      Intent(appContext, LiveActivityActionReceiver::class.java).apply {
        action = LiveActivityActionReceiver.ACTION_DISMISS_LIVE_ACTIVITY
        putExtra(LiveActivityActionReceiver.EXTRA_EVENT_ID, eventId)
        putExtra(LiveActivityActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
      }
    return PendingIntent.getBroadcast(
      appContext,
      ("dismiss_$eventId").hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    const val CHANNEL_SCORE_CHANGES = "score_changes"
    const val CHANNEL_LIVE_ACTIVITY = "live_game_activity"
    const val EXTRA_EVENT_ID = "extra_event_id"
  }
}
