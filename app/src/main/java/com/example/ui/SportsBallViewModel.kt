package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DashboardCacheStore
import com.example.data.local.NoOpDashboardCacheStore
import com.example.data.repository.SportsRepository
import com.example.domain.model.FollowedTeam
import com.example.domain.model.LiveGame
import com.example.domain.model.SearchCategoryGroup
import com.example.domain.model.TeamDashboardItem
import com.example.domain.model.TeamSearchResult
import com.example.notifications.LiveActivityActionBus
import com.example.notifications.LiveActivityStyle
import com.example.notifications.NoOpNotificationCoordinator
import com.example.notifications.NotificationCoordinator
import com.example.notifications.NotificationSettingsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SportsBallUiState(
  val isSearchActive: Boolean = false,
  val searchQuery: String = "",
  val isSearching: Boolean = false,
  val searchResults: List<SearchCategoryGroup> = emptyList(),
  val followedTeams: List<FollowedTeam> = emptyList(),
  val dashboardItems: List<TeamDashboardItem> = emptyList(),
  val sportOrder: List<String> = emptyList(),
  val isLoadingDashboard: Boolean = false,
  val isDashboardHydrated: Boolean = true,
  val teamPendingRemoval: FollowedTeam? = null,
  val expandedEventIds: Set<String> = emptySet(),
  val notificationSettings: NotificationSettingsState = NotificationSettingsState(),
  val showNotificationSheet: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SportsBallViewModel(
  private val repository: SportsRepository,
  private val notificationCoordinator: NotificationCoordinator = NoOpNotificationCoordinator(),
  private val sportOrderStore: SportOrderStore = NoOpSportOrderStore,
  private val dashboardCacheStore: DashboardCacheStore = NoOpDashboardCacheStore,
  private val autoRefreshIntervalMs: Long = 30_000L,
  private val enableAutoRefresh: Boolean = true,
) : ViewModel() {

  private var isRefreshingDashboard = false
  private var lastRefreshStartedAtMillis = 0L
  private var cachedDashboardByTeamId: Map<String, TeamDashboardItem> = emptyMap()

  private val _uiState =
    MutableStateFlow(
      SportsBallUiState(
        notificationSettings = notificationCoordinator.currentSettings(),
        sportOrder = sportOrderStore.getSportOrder(),
        isDashboardHydrated = false,
      )
    )
  val uiState: StateFlow<SportsBallUiState> = _uiState.asStateFlow()

  private val searchQueryFlow = MutableStateFlow("")
  private val followedIdsFlow = MutableStateFlow<Set<String>>(emptySet())

  init {
    observeFollowedTeams()
    observeSearch()
    observeExternalLiveActivityUnpins()
    if (enableAutoRefresh) {
      startPeriodicRefresh()
    }
  }

  private fun observeExternalLiveActivityUnpins() {
    viewModelScope.launch {
      LiveActivityActionBus.unpinnedEvents.collect {
        _uiState.update { it.copy(notificationSettings = notificationCoordinator.currentSettings()) }
      }
    }
  }

  private fun observeFollowedTeams() {
    viewModelScope.launch {
      cachedDashboardByTeamId =
        try {
          dashboardCacheStore.getDashboardItems().associateBy { it.team.id }
        } catch (ce: CancellationException) {
          throw ce
        } catch (_: Exception) {
          emptyMap()
        }
      repository.followedTeams.collect { teams ->
        followedIdsFlow.value = teams.map { it.id }.toSet()
        _uiState.update { state ->
          val existingByTeamId = state.dashboardItems.associateBy { it.team.id }
          val immediateItems =
            teams.map { team ->
              existingByTeamId[team.id]?.copy(team = team)
                ?: cachedDashboardByTeamId[team.id]?.copy(team = team)
                ?: TeamDashboardItem(team = team)
            }
          state.copy(
            followedTeams = teams,
            dashboardItems = sortDashboardItems(immediateItems),
            isDashboardHydrated = true,
          )
        }
        refreshDashboard(teams)
      }
    }
  }

  private fun observeSearch() {
    viewModelScope.launch {
      combine(
          searchQueryFlow.debounce(250L).distinctUntilChanged(),
          followedIdsFlow,
        ) { query, followedIds ->
          query to followedIds
        }
        .flatMapLatest { (query, followedIds) ->
          val trimmed = query.trim()
          if (trimmed.length < 2) {
            _uiState.update { it.copy(isSearching = false, searchResults = emptyList()) }
            flowOf(emptyList())
          } else {
            _uiState.update { it.copy(isSearching = true) }
            repository.searchTeams(trimmed, followedIds)
          }
        }
        .collect { results ->
          _uiState.update { it.copy(isSearching = false, searchResults = results) }
        }
    }
  }

  private fun startPeriodicRefresh() {
    viewModelScope.launch {
      while (isActive) {
        delay(autoRefreshIntervalMs)
        val teams = _uiState.value.followedTeams
        if (teams.isNotEmpty() && !_uiState.value.isSearchActive) {
          refreshDashboard(teams)
        }
      }
    }
  }

  fun openSearch() {
    _uiState.update { it.copy(isSearchActive = true) }
  }

  fun closeSearch() {
    searchQueryFlow.value = ""
    _uiState.update {
      it.copy(
        isSearchActive = false,
        searchQuery = "",
        isSearching = false,
        searchResults = emptyList(),
      )
    }
  }

  fun onSearchQueryChanged(query: String) {
    searchQueryFlow.value = query
    _uiState.update {
      it.copy(
        searchQuery = query,
        isSearching = query.trim().length >= 2,
        searchResults = if (query.trim().length < 2) emptyList() else it.searchResults,
      )
    }
  }

  fun onToggleTeamFollow(team: TeamSearchResult) {
    viewModelScope.launch {
      if (team.isFollowed) {
        repository.unfollowTeam(team.id)
      } else {
        repository.followTeam(team)
      }
    }
  }

  fun requestRemoveTeam(team: FollowedTeam) {
    _uiState.update { it.copy(teamPendingRemoval = team) }
  }

  fun dismissRemoveTeamDialog() {
    _uiState.update { it.copy(teamPendingRemoval = null) }
  }

  fun confirmRemoveTeam() {
    val team = _uiState.value.teamPendingRemoval ?: return
    _uiState.update { it.copy(teamPendingRemoval = null) }
    viewModelScope.launch { repository.unfollowTeam(team.id) }
  }

  fun moveSport(sport: String, direction: Int) {
    if (direction == 0) return
    val availableSports =
      _uiState.value.dashboardItems
        .filter { it.liveGame == null }
        .map { it.team.sportDisplayName }
        .distinct()
    if (sport !in availableSports) return

    val storedOrder = _uiState.value.sportOrder
    val currentOrder =
      storedOrder.filter { it in availableSports } +
        availableSports.filterNot { it in storedOrder }.sortedBy { it.lowercase() }
    val fromIndex = currentOrder.indexOf(sport)
    if (fromIndex < 0) return
    val toIndex = (fromIndex + direction).coerceIn(0, currentOrder.lastIndex)
    if (toIndex == fromIndex) return

    val updated =
      currentOrder.toMutableList().apply {
        removeAt(fromIndex)
        add(toIndex, sport)
      }
    _uiState.update { it.copy(sportOrder = updated) }
    sportOrderStore.saveSportOrder(updated)
  }

  fun toggleLiveGameExpanded(eventId: String) {
    _uiState.update { state ->
      val updated =
        if (eventId in state.expandedEventIds) {
          state.expandedEventIds - eventId
        } else {
          state.expandedEventIds + eventId
        }
      state.copy(expandedEventIds = updated)
    }
  }

  fun openNotificationSheet() {
    _uiState.update {
      it.copy(
        showNotificationSheet = true,
        notificationSettings = notificationCoordinator.currentSettings(),
      )
    }
  }

  fun dismissNotificationSheet() {
    _uiState.update { it.copy(showNotificationSheet = false) }
  }

  fun setScoreAlertsEnabled(enabled: Boolean) {
    notificationCoordinator.setScoreAlertsEnabled(enabled)
    _uiState.update { it.copy(notificationSettings = notificationCoordinator.currentSettings()) }
  }

  fun setLiveActivityEnabled(enabled: Boolean) {
    notificationCoordinator.setLiveActivityEnabled(enabled)
    _uiState.update { it.copy(notificationSettings = notificationCoordinator.currentSettings()) }
    syncNotificationsNow()
  }

  fun setLiveActivityStyle(style: LiveActivityStyle) {
    notificationCoordinator.setLiveActivityStyle(style)
    _uiState.update { it.copy(notificationSettings = notificationCoordinator.currentSettings()) }
    syncNotificationsNow()
  }

  fun toggleLiveGamePinned(eventId: String) {
    val settings = notificationCoordinator.currentSettings()
    val liveGames = _uiState.value.dashboardItems.mapNotNull { it.liveGame }
    val targetGame = liveGames.firstOrNull { it.eventId == eventId }
    val isCurrentlyActive =
      (eventId in settings.pinnedEventIds) ||
        (settings.liveActivityEnabled && eventId !in settings.dismissedEventIds)

    if (isCurrentlyActive) {
      notificationCoordinator.unpinLiveGame(eventId)
    } else {
      notificationCoordinator.pinLiveGame(eventId, targetGame)
    }
    _uiState.update { it.copy(notificationSettings = notificationCoordinator.currentSettings()) }
    syncNotificationsNow()
  }

  fun onNotificationPermissionGranted() {
    syncNotificationsNow()
  }

  fun refreshDashboard() {
    viewModelScope.launch { refreshDashboard(_uiState.value.followedTeams) }
  }

  fun onAppForegrounded() {
    val state = _uiState.value
    if (state.followedTeams.isEmpty() || state.isSearchActive) return
    val now = System.currentTimeMillis()
    if (isRefreshingDashboard) return
    if (now - lastRefreshStartedAtMillis < FOREGROUND_REFRESH_THRESHOLD_MS) return
    viewModelScope.launch { refreshDashboard(state.followedTeams) }
  }

  private fun syncNotificationsNow() {
    viewModelScope.launch {
      val state = _uiState.value
      val liveGames = state.dashboardItems.mapNotNull { it.liveGame }
      notifyDashboardUpdated(liveGames, state.followedTeams.map { it.externalTeamId }.toSet())
      _uiState.update { it.copy(notificationSettings = notificationCoordinator.currentSettings()) }
    }
  }

  private suspend fun refreshDashboard(teams: List<FollowedTeam>) {
    if (teams.isEmpty()) {
      cachedDashboardByTeamId = emptyMap()
      dashboardCacheStore.saveDashboardItems(emptyList())
      _uiState.update { it.copy(isLoadingDashboard = false, dashboardItems = emptyList()) }
      notifyDashboardUpdated(emptyList())
      return
    }
    isRefreshingDashboard = true
    lastRefreshStartedAtMillis = System.currentTimeMillis()
    try {
      val hasCachedDetails = teams.any { team -> cachedDashboardByTeamId[team.id]?.hasDisplayData() == true }
      _uiState.update { it.copy(isLoadingDashboard = !hasCachedDetails) }
      var fetchedFromNetwork = false
      val cachedItems =
        teams.mapNotNull { team -> cachedDashboardByTeamId[team.id]?.copy(team = team) }
      val refreshed =
        try {
          repository.fetchDashboard(teams, cachedItems).also { fetchedFromNetwork = true }
        } catch (ce: CancellationException) {
          throw ce
        } catch (_: Exception) {
          val cachedByTeamId = cachedDashboardByTeamId
          teams.map { team ->
            cachedByTeamId[team.id]?.copy(team = team) ?: TeamDashboardItem(team = team, liveGame = null)
          }
        }
      val sorted = sortDashboardItems(refreshed)
      if (fetchedFromNetwork) {
        cachedDashboardByTeamId = sorted.associateBy { it.team.id }
        dashboardCacheStore.saveDashboardItems(sorted)
      }
      val liveGames = sorted.mapNotNull { it.liveGame }
      notifyDashboardUpdated(liveGames, teams.map { it.externalTeamId }.toSet())
      _uiState.update {
        it.copy(
          isLoadingDashboard = false,
          dashboardItems = sorted,
          notificationSettings = notificationCoordinator.currentSettings(),
        )
      }
    } finally {
      isRefreshingDashboard = false
    }
  }

  private suspend fun notifyDashboardUpdated(
    liveGames: List<LiveGame>,
    trackedTeamIds: Set<String> = emptySet(),
  ) {
    try {
      notificationCoordinator.onDashboardUpdated(liveGames, trackedTeamIds)
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Exception) {
      // Notification failures must not stop the dashboard from refreshing.
    }
  }

  private fun TeamDashboardItem.hasDisplayData(): Boolean =
    liveGame != null || standingDisplay != null || nextGame != null || seasonEnded

  private fun sortDashboardItems(items: List<TeamDashboardItem>): List<TeamDashboardItem> =
    items.sortedWith(compareByDescending<TeamDashboardItem> { it.isLive }.thenBy { it.team.addedAtMillis })

  class Factory(
    private val repository: SportsRepository,
    private val notificationCoordinator: NotificationCoordinator = NoOpNotificationCoordinator(),
    private val sportOrderStore: SportOrderStore = NoOpSportOrderStore,
    private val dashboardCacheStore: DashboardCacheStore = NoOpDashboardCacheStore,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return SportsBallViewModel(
        repository = repository,
        notificationCoordinator = notificationCoordinator,
        sportOrderStore = sportOrderStore,
        dashboardCacheStore = dashboardCacheStore,
      ) as T
    }
  }

  private companion object {
    const val FOREGROUND_REFRESH_THRESHOLD_MS = 10_000L
  }
}
