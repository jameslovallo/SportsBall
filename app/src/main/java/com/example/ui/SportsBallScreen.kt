package com.example.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.BroadcastNetwork
import com.example.domain.model.DataSource
import com.example.domain.model.FollowedTeam
import com.example.domain.model.GameTeam
import com.example.domain.model.KeyPlay
import com.example.domain.model.LiveGame
import com.example.domain.model.TeamDashboardItem
import com.example.domain.model.TeamSearchResult
import com.example.notifications.LiveActivityStyle
import com.example.notifications.NotificationSettingsState
import com.example.notifications.ScoreSyncScheduler
import com.example.ui.components.IdleTeamCard
import com.example.ui.components.LiveGameCard
import com.example.ui.components.LiveGameDetailsPane
import com.example.ui.components.NotificationSettingsSheet
import com.example.ui.components.SportsBallHeader
import com.example.ui.components.TeamSearchContent
import com.example.ui.theme.SportsBallTheme

@Composable
fun SportsBallRoute(
  viewModel: SportsBallViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          viewModel.onAppForegrounded()
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  var hasNotificationPermission by remember {
    mutableStateOf(checkNotificationPermission(context))
  }
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotificationPermission = granted
      if (granted) {
        viewModel.onNotificationPermissionGranted()
      }
    }

  val requestPermissionIfNeeded: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
      permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  LaunchedEffect(
    uiState.followedTeams.size,
    uiState.notificationSettings.scoreAlertsEnabled,
    uiState.notificationSettings.liveActivityEnabled,
    uiState.notificationSettings.pinnedEventIds,
  ) {
    val shouldSchedule =
      uiState.followedTeams.isNotEmpty() &&
        (uiState.notificationSettings.scoreAlertsEnabled ||
          uiState.notificationSettings.liveActivityEnabled ||
          uiState.notificationSettings.pinnedEventIds.isNotEmpty())
    ScoreSyncScheduler.syncSchedule(context, shouldSchedule)
  }

  val showPromotedPrompt =
    if (Build.VERSION.SDK_INT >= 36) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      runCatching { !nm.canPostPromotedNotifications() }.getOrDefault(false)
    } else {
      false
    }

  SportsBallScreen(
    uiState = uiState,
    hasNotificationPermission = hasNotificationPermission,
    showPromotedSettingsPrompt = showPromotedPrompt,
    onOpenSearch = viewModel::openSearch,
    onCloseSearch = viewModel::closeSearch,
    onSearchQueryChange = viewModel::onSearchQueryChanged,
    onToggleTeamFollow = viewModel::onToggleTeamFollow,
    onRequestRemoveTeam = viewModel::requestRemoveTeam,
    onDismissRemoveTeam = viewModel::dismissRemoveTeamDialog,
    onConfirmRemoveTeam = viewModel::confirmRemoveTeam,
    onToggleLiveGameExpanded = viewModel::toggleLiveGameExpanded,
    onMoveSport = viewModel::moveSport,
    onOpenNotifications = viewModel::openNotificationSheet,
    onDismissNotifications = viewModel::dismissNotificationSheet,
    onRequestNotificationPermission = requestPermissionIfNeeded,
    onOpenLiveUpdateSettings = {
      val promotedIntent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS").apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          }
        } else {
          null
        }
      val fallbackIntent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          }
        } else {
          Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
          )
        }
      if (promotedIntent != null) {
        runCatching { context.startActivity(promotedIntent) }
          .onFailure { runCatching { context.startActivity(fallbackIntent) } }
      } else {
        runCatching { context.startActivity(fallbackIntent) }
      }
    },
    onToggleScoreAlerts = { enabled ->
      if (enabled) requestPermissionIfNeeded()
      viewModel.setScoreAlertsEnabled(enabled)
    },
    onToggleLiveActivity = { enabled ->
      if (enabled) requestPermissionIfNeeded()
      viewModel.setLiveActivityEnabled(enabled)
    },
    onSelectLiveStyle = viewModel::setLiveActivityStyle,
    onToggleLiveGamePinned = { eventId ->
      requestPermissionIfNeeded()
      viewModel.toggleLiveGamePinned(eventId)
    },
    modifier = modifier,
  )
}

private fun checkNotificationPermission(context: Context): Boolean =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED
  } else {
    true
  }

@Composable
fun SportsBallScreen(
  uiState: SportsBallUiState,
  onOpenSearch: () -> Unit,
  onCloseSearch: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onToggleTeamFollow: (TeamSearchResult) -> Unit,
  onRequestRemoveTeam: (FollowedTeam) -> Unit,
  onDismissRemoveTeam: () -> Unit,
  onConfirmRemoveTeam: () -> Unit,
  onToggleLiveGameExpanded: (String) -> Unit = {},
  onMoveSport: (String, Int) -> Unit = { _, _ -> },
  hasNotificationPermission: Boolean = true,
  showPromotedSettingsPrompt: Boolean = false,
  onOpenNotifications: () -> Unit = {},
  onDismissNotifications: () -> Unit = {},
  onRequestNotificationPermission: () -> Unit = {},
  onOpenLiveUpdateSettings: () -> Unit = {},
  onToggleScoreAlerts: (Boolean) -> Unit = {},
  onToggleLiveActivity: (Boolean) -> Unit = {},
  onSelectLiveStyle: (LiveActivityStyle) -> Unit = {},
  onToggleLiveGamePinned: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  if (uiState.isSearchActive) {
    BackHandler(onBack = onCloseSearch)
  }

  val notificationsActive =
    uiState.notificationSettings.scoreAlertsEnabled || uiState.notificationSettings.liveActivityEnabled

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      SportsBallHeader(
        isSearchActive = uiState.isSearchActive,
        searchQuery = uiState.searchQuery,
        notificationsActive = notificationsActive,
        onOpenNotifications = onOpenNotifications,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onQueryChange = onSearchQueryChange,
      )
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding),
    ) {
      if (uiState.isSearchActive) {
        TeamSearchContent(
          searchQuery = uiState.searchQuery,
          isSearching = uiState.isSearching,
          results = uiState.searchResults,
          onToggleTeamFollow = onToggleTeamFollow,
        )
      } else {
        DashboardContent(
          items = uiState.dashboardItems,
          followedTeamIds = uiState.followedTeams.map { it.externalTeamId }.toSet(),
          sportOrder = uiState.sportOrder,
          expandedEventIds = uiState.expandedEventIds,
          notificationSettings = uiState.notificationSettings,
          isLoading = uiState.isLoadingDashboard,
          isHydrated = uiState.isDashboardHydrated,
          onFindTeam = onOpenSearch,
          onRequestRemoveTeam = onRequestRemoveTeam,
          onToggleLiveGameExpanded = onToggleLiveGameExpanded,
          onToggleLiveGamePinned = onToggleLiveGamePinned,
          onMoveSport = onMoveSport,
        )
      }
    }
  }

  if (uiState.showNotificationSheet) {
    NotificationSettingsSheet(
      settings = uiState.notificationSettings,
      hasNotificationPermission = hasNotificationPermission,
      showPromotedSettingsPrompt = showPromotedSettingsPrompt,
      onDismiss = onDismissNotifications,
      onRequestNotificationPermission = onRequestNotificationPermission,
      onOpenLiveUpdateSettings = onOpenLiveUpdateSettings,
      onToggleScoreAlerts = onToggleScoreAlerts,
      onToggleLiveActivity = onToggleLiveActivity,
      onSelectLiveStyle = onSelectLiveStyle,
    )
  }

  val pendingRemoval = uiState.teamPendingRemoval
  if (pendingRemoval != null) {
    AlertDialog(
      onDismissRequest = onDismissRemoveTeam,
      title = {
        Text(
          text = stringResource(R.string.dialog_remove_team_title, pendingRemoval.name),
          style = MaterialTheme.typography.titleLarge,
        )
      },
      text = {
        Text(
          text = stringResource(R.string.dialog_remove_team_body),
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        TextButton(
          onClick = onConfirmRemoveTeam,
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_remove_team_button"),
        ) {
          Text(stringResource(R.string.action_remove))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissRemoveTeam) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

@Composable
private fun DashboardContent(
  items: List<TeamDashboardItem>,
  followedTeamIds: Set<String>,
  sportOrder: List<String>,
  expandedEventIds: Set<String>,
  notificationSettings: NotificationSettingsState,
  isLoading: Boolean,
  isHydrated: Boolean,
  onFindTeam: () -> Unit,
  onRequestRemoveTeam: (FollowedTeam) -> Unit,
  onToggleLiveGameExpanded: (String) -> Unit,
  onToggleLiveGamePinned: (String) -> Unit,
  onMoveSport: (String, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val scrollState = rememberScrollState()
  val hasLiveGames = items.any { it.liveGame != null }
  // The grid anchors scroll by position, so a Live Now section inserted above the first
  // sport heading stays scrolled out of view. Scroll back to the top when it appears.
  LaunchedEffect(hasLiveGames) {
    if (hasLiveGames) {
      scrollState.scrollTo(0)
    }
  }
  Column(modifier = modifier.fillMaxSize()) {
    // Keep the progress slot in place so showing the loader does not shift the dashboard.
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(4.dp)
          .testTag("dashboard_loading_slot")
    ) {
      if (isLoading) {
        LinearProgressIndicator(
          modifier = Modifier.fillMaxSize().testTag("dashboard_loading_indicator"),
        )
      }
    }

    if (!isHydrated) {
      // Hold the background until local cache and followed teams are ready.
    } else if (items.isEmpty()) {
      EmptyTeamsState(
        onFindTeam = onFindTeam,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp
        val columns =
          when {
            maxWidth < 600.dp -> 1
            maxWidth < 900.dp -> 2
            else -> 3
          }

        val liveItems = items.filter { it.liveGame != null }.sortedBy { it.team.addedAtMillis }
        val idleBySport =
          items.filter { it.liveGame == null }.groupBy { it.team.sportDisplayName }
        val allSports = idleBySport.keys
        val orderedSports =
          sportOrder.filter { it in allSports } +
            allSports.filterNot { it in sportOrder }.sortedBy { it.lowercase() }
        val idleGroupsBySport =
          orderedSports.map { sport ->
            sport to
              idleBySport.getValue(sport).sortedWith(
                compareBy<TeamDashboardItem> { it.seasonEnded }
                  .thenBy { it.team.name.lowercase() }
              )
          }

        // Build every card up front instead of composing cards lazily while scrolling.
        Column(
          verticalArrangement = Arrangement.spacedBy(16.dp),
          modifier =
            Modifier.fillMaxSize()
              .testTag("dashboard_grid")
              .verticalScroll(scrollState)
              .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + bottomInset),
        ) {
          if (liveItems.isNotEmpty()) {
            DashboardSectionHeader(
              title = stringResource(R.string.heading_live_now),
              modifier = Modifier.testTag("dashboard_heading_live"),
            )
            buildDashboardGridRows(liveItems, columns, expandedEventIds).forEach { row ->
              DashboardGridRow(
                items = row,
                columns = columns,
                isWideScreen = isWideScreen,
                expandedEventIds = expandedEventIds,
                followedTeamIds = followedTeamIds,
                notificationSettings = notificationSettings,
                onRequestRemoveTeam = onRequestRemoveTeam,
                onToggleLiveGameExpanded = onToggleLiveGameExpanded,
                onToggleLiveGamePinned = onToggleLiveGamePinned,
              )
            }
          }

          idleGroupsBySport.forEach { (sport, sportItems) ->
            DashboardSportHeader(
              title = sport,
              onMoveSport = onMoveSport,
              modifier = Modifier.testTag("dashboard_heading_sport_$sport"),
            )
            sportItems.chunked(columns).forEach { row ->
              DashboardGridRow(
                items = row,
                columns = columns,
                isWideScreen = isWideScreen,
                expandedEventIds = expandedEventIds,
                followedTeamIds = followedTeamIds,
                notificationSettings = notificationSettings,
                onRequestRemoveTeam = onRequestRemoveTeam,
                onToggleLiveGameExpanded = onToggleLiveGameExpanded,
                onToggleLiveGamePinned = onToggleLiveGamePinned,
              )
            }
          }
        }
      }
    }
  }
}

private fun buildDashboardGridRows(
  items: List<TeamDashboardItem>,
  columns: Int,
  expandedEventIds: Set<String>,
): List<List<TeamDashboardItem>> {
  val rows = mutableListOf<List<TeamDashboardItem>>()
  val currentRow = mutableListOf<TeamDashboardItem>()
  fun flushRow() {
    if (currentRow.isNotEmpty()) {
      rows.add(currentRow.toList())
      currentRow.clear()
    }
  }
  items.forEach { item ->
    val eventId = item.liveGame?.eventId
    if (eventId != null && eventId in expandedEventIds) {
      flushRow()
      rows.add(listOf(item))
    } else {
      currentRow.add(item)
      if (currentRow.size == columns) flushRow()
    }
  }
  flushRow()
  return rows
}

@Composable
private fun DashboardGridRow(
  items: List<TeamDashboardItem>,
  columns: Int,
  isWideScreen: Boolean,
  expandedEventIds: Set<String>,
  followedTeamIds: Set<String>,
  notificationSettings: NotificationSettingsState,
  onRequestRemoveTeam: (FollowedTeam) -> Unit,
  onToggleLiveGameExpanded: (String) -> Unit,
  onToggleLiveGamePinned: (String) -> Unit,
) {
  val singleEventId = items.singleOrNull()?.liveGame?.eventId
  if (items.size == 1 && singleEventId != null && singleEventId in expandedEventIds) {
    DashboardGridItem(
      item = items[0],
      isWideScreen = isWideScreen,
      expandedEventIds = expandedEventIds,
      followedTeamIds = followedTeamIds,
      notificationSettings = notificationSettings,
      onRequestRemoveTeam = onRequestRemoveTeam,
      onToggleLiveGameExpanded = onToggleLiveGameExpanded,
      onToggleLiveGamePinned = onToggleLiveGamePinned,
      modifier = Modifier.fillMaxWidth(),
    )
  } else {
    Row(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      items.forEach { item ->
        DashboardGridItem(
          item = item,
          isWideScreen = isWideScreen,
          expandedEventIds = expandedEventIds,
          followedTeamIds = followedTeamIds,
          notificationSettings = notificationSettings,
          onRequestRemoveTeam = onRequestRemoveTeam,
          onToggleLiveGameExpanded = onToggleLiveGameExpanded,
          onToggleLiveGamePinned = onToggleLiveGamePinned,
          modifier = Modifier.weight(1f),
        )
      }
      repeat(columns - items.size) { Spacer(modifier = Modifier.weight(1f)) }
    }
  }
}

@Composable
private fun DashboardSectionHeader(title: String, modifier: Modifier = Modifier) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onBackground,
    modifier = modifier,
  )
}

@Composable
private fun DashboardSportHeader(
  title: String,
  onMoveSport: (String, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.fillMaxWidth(),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.weight(1f),
    )
    SportDragHandle(sport = title, onMoveSport = onMoveSport)
  }
}

@Composable
private fun SportDragHandle(
  sport: String,
  onMoveSport: (String, Int) -> Unit,
) {
  val haptics = LocalHapticFeedback.current
  val thresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
  val reorderDescription = stringResource(R.string.action_reorder_sport, sport)
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier.size(48.dp)
        .semantics { contentDescription = reorderDescription }
        .testTag("sport_drag_handle_$sport")
        .pointerInput(sport) {
          var accumulatedY = 0f
          detectDragGestures(
            onDragStart = { accumulatedY = 0f },
            onDrag = { change, dragAmount ->
              change.consume()
              accumulatedY += dragAmount.y
              while (accumulatedY >= thresholdPx) {
                accumulatedY -= thresholdPx
                onMoveSport(sport, 1)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              }
              while (accumulatedY <= -thresholdPx) {
                accumulatedY += thresholdPx
                onMoveSport(sport, -1)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              }
            },
            onDragEnd = { accumulatedY = 0f },
            onDragCancel = { accumulatedY = 0f },
          )
        }
  ) {
    Icon(
      imageVector = Icons.Rounded.DragHandle,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(24.dp),
    )
  }
}

@Composable
private fun DashboardGridItem(
  item: TeamDashboardItem,
  isWideScreen: Boolean,
  expandedEventIds: Set<String>,
  followedTeamIds: Set<String>,
  notificationSettings: NotificationSettingsState,
  onRequestRemoveTeam: (FollowedTeam) -> Unit,
  onToggleLiveGameExpanded: (String) -> Unit,
  onToggleLiveGamePinned: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val liveGame = item.liveGame
  if (liveGame != null) {
    val trackedIds =
      if (item.team.externalTeamId in followedTeamIds) followedTeamIds
      else followedTeamIds + item.team.externalTeamId
    val displayGame = liveGame.withTrackedTeamsFirst(trackedIds)
    val isLiveActivityActive =
      (liveGame.eventId in notificationSettings.pinnedEventIds) ||
        (notificationSettings.liveActivityEnabled &&
          liveGame.eventId !in notificationSettings.dismissedEventIds)
    LiveGameSection(
      game = displayGame,
      isWideScreen = isWideScreen,
      isExpanded = liveGame.eventId in expandedEventIds,
      isLiveActivityActive = isLiveActivityActive,
      onToggleExpanded = { onToggleLiveGameExpanded(liveGame.eventId) },
      onToggleLiveActivity = { onToggleLiveGamePinned(liveGame.eventId) },
      modifier = modifier,
    )
  } else {
    IdleTeamCard(
      team = item.team,
      standingDisplay = item.standingDisplay,
      nextGame = item.nextGame,
      seasonEnded = item.seasonEnded,
      onLongPress = { onRequestRemoveTeam(item.team) },
      modifier = modifier,
    )
  }
}

@Composable
private fun LiveGameSection(
  game: LiveGame,
  isWideScreen: Boolean,
  isExpanded: Boolean,
  isLiveActivityActive: Boolean,
  onToggleExpanded: () -> Unit,
  onToggleLiveActivity: () -> Unit,
  modifier: Modifier = Modifier,
) {
  // Inner LiveGameCard uses 28.dp corners; outer tonal container uses slightly smaller 20.dp
  // on the bottom (portrait) or right (wide/landscape) when expanded.
  val outerShape =
    when {
      !isExpanded -> RoundedCornerShape(28.dp)
      isWideScreen ->
        RoundedCornerShape(
          topStart = 28.dp,
          bottomStart = 28.dp,
          topEnd = 20.dp,
          bottomEnd = 20.dp,
        )
      else ->
        RoundedCornerShape(
          topStart = 28.dp,
          topEnd = 28.dp,
          bottomStart = 20.dp,
          bottomEnd = 20.dp,
        )
    }

  Surface(
    shape = outerShape,
    color = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 2.dp,
    shadowElevation = 2.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .animateContentSize(
          animationSpec =
            spring(
              dampingRatio = Spring.DampingRatioNoBouncy,
              stiffness = Spring.StiffnessMediumLow,
            )
        )
        .testTag("live_game_container_${game.eventId}"),
  ) {
    if (isWideScreen) {
      Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth().testTag("live_game_wide_row_${game.eventId}"),
      ) {
        LiveGameCard(
          game = game,
          onClick = onToggleExpanded,
          modifier = Modifier.weight(1f),
        )
        AnimatedVisibility(
          visible = isExpanded,
          enter =
            expandHorizontally(
              expandFrom = Alignment.Start,
              animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(),
          exit =
            shrinkHorizontally(
              shrinkTowards = Alignment.Start,
              animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + fadeOut(),
          modifier = if (isExpanded) Modifier.weight(1f) else Modifier,
        ) {
          LiveGameDetailsPane(
            game = game,
            isLiveActivityActive = isLiveActivityActive,
            onToggleLiveActivity = onToggleLiveActivity,
          )
        }
      }
    } else {
      Column(
        modifier = Modifier.fillMaxWidth().testTag("live_game_compact_col_${game.eventId}"),
      ) {
        LiveGameCard(
          game = game,
          onClick = onToggleExpanded,
        )
        AnimatedVisibility(
          visible = isExpanded,
          enter =
            expandVertically(
              animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(),
          exit =
            shrinkVertically(
              animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + fadeOut(),
        ) {
          LiveGameDetailsPane(
            game = game,
            isLiveActivityActive = isLiveActivityActive,
            onToggleLiveActivity = onToggleLiveActivity,
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyTeamsState(
  onFindTeam: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier.padding(32.dp).testTag("empty_teams_state"),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.widthIn(max = 420.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.SportsFootball,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(56.dp),
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.empty_teams_title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = stringResource(R.string.empty_teams_subtitle),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(24.dp))
      Button(
        onClick = onFindTeam,
        modifier = Modifier.heightIn(min = 48.dp).testTag("empty_find_team_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = stringResource(R.string.action_find_a_team))
      }
    }
  }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SportsBallPhonePreview() {
  SportsBallTheme {
    SportsBallScreen(
      uiState = previewSampleState(),
      onOpenSearch = {},
      onCloseSearch = {},
      onSearchQueryChange = {},
      onToggleTeamFollow = {},
      onRequestRemoveTeam = {},
      onDismissRemoveTeam = {},
      onConfirmRemoveTeam = {},
    )
  }
}

@Preview(showBackground = true, widthDp = 768, heightDp = 1024)
@Composable
private fun SportsBallTabletPortraitPreview() {
  SportsBallTheme {
    SportsBallScreen(
      uiState = previewSampleState(),
      onOpenSearch = {},
      onCloseSearch = {},
      onSearchQueryChange = {},
      onToggleTeamFollow = {},
      onRequestRemoveTeam = {},
      onDismissRemoveTeam = {},
      onConfirmRemoveTeam = {},
    )
  }
}

private fun previewSampleState(): SportsBallUiState {
  val lions =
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
    )
  val spartans =
    FollowedTeam(
      id = "espn:football:college-football:127",
      source = DataSource.ESPN,
      externalTeamId = "127",
      sportSlug = "football",
      leagueSlug = "college-football",
      sportDisplayName = "American Football",
      leagueDisplayName = "NCAA Division 1",
      name = "Michigan State Spartans",
      shortName = "Michigan St",
      abbreviation = "MSU",
      primaryColorHex = "#18453B",
      alternateColorHex = "#FFFFFF",
      logoUrl = null,
    )
  val arsenal =
    FollowedTeam(
      id = "espn:soccer:eng.1:359",
      source = DataSource.ESPN,
      externalTeamId = "359",
      sportSlug = "soccer",
      leagueSlug = "eng.1",
      sportDisplayName = "Soccer",
      leagueDisplayName = "Premier League",
      name = "Arsenal",
      shortName = "Arsenal",
      abbreviation = "ARS",
      primaryColorHex = "#EF0107",
      alternateColorHex = "#FFFFFF",
      logoUrl = null,
    )
  val liveGame =
    LiveGame(
      eventId = "401671789",
      sportSlug = "football",
      leagueSlug = "nfl",
      awayTeam = GameTeam("8", "Detroit Lions", "Lions", "DET", null, "#0076B6", 24, "24", false, true),
      homeTeam = GameTeam("3", "Chicago Bears", "Bears", "CHI", null, "#0B162A", 17, "17", true, false),
      statusDetail = "8:42 - 3rd Quarter",
      clockDisplay = "Q3 • 8:42",
      periodDisplay = "Q3",
      awayWinProbability = 0.72f,
      homeWinProbability = 0.28f,
      broadcasts = listOf(BroadcastNetwork("CBS"), BroadcastNetwork("Paramount+")),
      gameUrl = "https://www.espn.com",
      keyPlays =
        listOf(
          KeyPlay("1", "8:55", "Q3", "J. Gibbs 28 yd rush TOUCHDOWN.", true, "8", "#0076B6", "24 - 17"),
          KeyPlay("2", "10:12", "Q3", "J. Goff pass complete to A. St. Brown for 16 yds.", false),
        ),
    )
  return SportsBallUiState(
    followedTeams = listOf(lions, spartans, arsenal),
    dashboardItems =
      listOf(
        TeamDashboardItem(lions, liveGame = liveGame),
        TeamDashboardItem(spartans, liveGame = null),
        TeamDashboardItem(arsenal, liveGame = null),
      ),
  )
}
