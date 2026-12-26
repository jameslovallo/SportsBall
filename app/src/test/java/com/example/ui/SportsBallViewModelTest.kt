package com.example.ui

import com.example.data.local.DashboardCacheStore
import com.example.data.repository.SportsRepository
import com.example.domain.model.DataSource
import com.example.domain.model.FollowedTeam
import com.example.domain.model.GameTeam
import com.example.domain.model.LiveGame
import com.example.domain.model.SearchCategoryGroup
import com.example.domain.model.SearchLeagueGroup
import com.example.domain.model.TeamDashboardItem
import com.example.domain.model.TeamSearchResult
import com.example.notifications.NoOpNotificationCoordinator
import com.example.notifications.NotificationCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SportsBallViewModelTest {

  private val testDispatcher = StandardTestDispatcher()

  private class FakeSportsRepository : SportsRepository {
    private val teamsFlow = MutableStateFlow<List<FollowedTeam>>(emptyList())
    var liveTeamIds: Set<String> = emptySet()
    var fetchGate: CompletableDeferred<Unit>? = null
    var fetchFailure: Exception? = null

    override val followedTeams: Flow<List<FollowedTeam>> = teamsFlow

    fun setFollowedTeams(teams: List<FollowedTeam>) {
      teamsFlow.value = teams
    }

    override suspend fun followTeam(team: TeamSearchResult) {
      val followed =
        FollowedTeam(
          id = team.id,
          source = team.source,
          externalTeamId = team.externalTeamId,
          sportSlug = team.sportSlug,
          leagueSlug = team.leagueSlug,
          sportDisplayName = team.sportDisplayName,
          leagueDisplayName = team.leagueDisplayName,
          name = team.name,
          shortName = team.shortName,
          abbreviation = team.abbreviation,
          primaryColorHex = team.primaryColorHex,
          alternateColorHex = team.alternateColorHex,
          logoUrl = team.logoUrl,
          addedAtMillis = (teamsFlow.value.size + 1).toLong(),
        )
      teamsFlow.value = teamsFlow.value + followed
    }

    override suspend fun unfollowTeam(teamId: String) {
      teamsFlow.value = teamsFlow.value.filterNot { it.id == teamId }
    }

    override fun searchTeams(query: String, followedIds: Set<String>): Flow<List<SearchCategoryGroup>> {
      val lions =
        TeamSearchResult(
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
          alternateColorHex = null,
          logoUrl = null,
          isFollowed = "espn:football:nfl:8" in followedIds,
        )
      return if (query.contains("Lions", ignoreCase = true)) {
        flowOf(
          listOf(
            SearchCategoryGroup(
              sportName = "American Football",
              leagues = listOf(SearchLeagueGroup("NFL", "nfl", listOf(lions))),
            )
          )
        )
      } else {
        flowOf(emptyList())
      }
    }

    override suspend fun fetchDashboard(
      teams: List<FollowedTeam>,
      cachedItems: List<TeamDashboardItem>,
    ): List<TeamDashboardItem> {
      fetchGate?.await()
      fetchFailure?.let { throw it }
      return teams.map { team ->
        val live =
          if (team.id in liveTeamIds) {
            LiveGame(
              eventId = "ev-${team.externalTeamId}",
              sportSlug = team.sportSlug,
              leagueSlug = team.leagueSlug,
              awayTeam = GameTeam(team.externalTeamId, team.name, team.shortName, team.abbreviation, null, team.primaryColorHex, 14, "14", false, true),
              homeTeam = GameTeam("99", "Opponent", "OPP", "OPP", null, "#333333", 7, "7", true, false),
              statusDetail = "2:00 - 2nd",
              clockDisplay = "Q2 • 2:00",
              periodDisplay = "Q2",
              awayWinProbability = 0.7f,
              homeWinProbability = 0.3f,
              broadcasts = emptyList(),
              gameUrl = null,
              keyPlays = emptyList(),
            )
          } else {
            null
          }
        TeamDashboardItem(team = team, liveGame = live)
      }
    }
  }

  private class FakeDashboardCacheStore(
    var items: List<TeamDashboardItem> = emptyList(),
  ) : DashboardCacheStore {
    var saveCount = 0

    override suspend fun getDashboardItems(): List<TeamDashboardItem> = items

    override suspend fun saveDashboardItems(items: List<TeamDashboardItem>) {
      this.items = items
      saveCount++
    }
  }

  @Before
  fun setup() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `search lifecycle opens, debounces query, follows team, and closes cleanly`() = runTest {
    val repo = FakeSportsRepository()
    val vm = SportsBallViewModel(repo, enableAutoRefresh = false)
    advanceUntilIdle()

    assertFalse(vm.uiState.value.isSearchActive)

    vm.openSearch()
    assertTrue(vm.uiState.value.isSearchActive)

    vm.onSearchQueryChanged("Lions")
    advanceTimeBy(300L)
    advanceUntilIdle()

    val results = vm.uiState.value.searchResults
    assertEquals(1, results.size)
    val lions = results.first().leagues.first().teams.first()
    assertEquals("Detroit Lions", lions.name)
    assertFalse(lions.isFollowed)

    vm.onToggleTeamFollow(lions)
    advanceUntilIdle()

    assertEquals(1, vm.uiState.value.followedTeams.size)
    assertEquals("Detroit Lions", vm.uiState.value.dashboardItems.single().team.name)

    vm.closeSearch()
    assertFalse(vm.uiState.value.isSearchActive)
    assertEquals("", vm.uiState.value.searchQuery)
    assertTrue(vm.uiState.value.searchResults.isEmpty())
  }

  @Test
  fun `cached dashboard shows immediately without loading while refresh is in flight`() = runTest {
    val team =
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
        alternateColorHex = null,
        logoUrl = null,
        addedAtMillis = 1L,
      )
    val cached = TeamDashboardItem(team = team, standingDisplay = "9-2")
    val repo =
      FakeSportsRepository().apply {
        setFollowedTeams(listOf(team))
        fetchGate = CompletableDeferred()
      }
    val cache = FakeDashboardCacheStore(listOf(cached))
    val vm = SportsBallViewModel(repo, dashboardCacheStore = cache, enableAutoRefresh = false)

    advanceUntilIdle()

    assertTrue(vm.uiState.value.isDashboardHydrated)
    assertEquals("9-2", vm.uiState.value.dashboardItems.single().standingDisplay)
    assertFalse(vm.uiState.value.isLoadingDashboard)
    assertEquals(0, cache.saveCount)

    repo.fetchGate?.complete(Unit)
    advanceUntilIdle()

    assertFalse(vm.uiState.value.isLoadingDashboard)
    assertEquals(1, cache.saveCount)
  }

  @Test
  fun `failed refresh keeps cached dashboard and does not overwrite cache`() = runTest {
    val team =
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
        alternateColorHex = null,
        logoUrl = null,
        addedAtMillis = 1L,
      )
    val cached = TeamDashboardItem(team = team, standingDisplay = "9-2")
    val repo =
      FakeSportsRepository().apply {
        setFollowedTeams(listOf(team))
        fetchFailure = IllegalStateException("offline")
      }
    val cache = FakeDashboardCacheStore(listOf(cached))
    val vm = SportsBallViewModel(repo, dashboardCacheStore = cache, enableAutoRefresh = false)

    advanceUntilIdle()

    assertEquals("9-2", vm.uiState.value.dashboardItems.single().standingDisplay)
    assertFalse(vm.uiState.value.isLoadingDashboard)
    assertEquals(0, cache.saveCount)
    assertEquals("9-2", cache.items.single().standingDisplay)
  }

  @Test
  fun `refresh still updates dashboard when notification sync fails`() = runTest {
    val repo = FakeSportsRepository().apply { liveTeamIds = setOf("espn:football:nfl:8") }
    val failingCoordinator =
      object : NotificationCoordinator by NoOpNotificationCoordinator() {
        override suspend fun onDashboardUpdated(liveGames: List<LiveGame>, trackedTeamIds: Set<String>) {
          throw IllegalStateException("Notification sync failed")
        }
      }
    val vm =
      SportsBallViewModel(
        repo,
        notificationCoordinator = failingCoordinator,
        enableAutoRefresh = false,
      )
    vm.onToggleTeamFollow(
      TeamSearchResult(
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
        alternateColorHex = null,
        logoUrl = null,
      )
    )
    advanceUntilIdle()

    val item = vm.uiState.value.dashboardItems.single()
    assertEquals("Detroit Lions", item.team.name)
    assertTrue(item.isLive)
    assertFalse(vm.uiState.value.isLoadingDashboard)
  }

  @Test
  fun `remove team dialog confirms unfollow and updates dashboard`() = runTest {
    val repo = FakeSportsRepository()
    val vm = SportsBallViewModel(repo, enableAutoRefresh = false)
    val teamResult =
      TeamSearchResult(
        id = "espn:football:college-football:127",
        source = DataSource.ESPN,
        externalTeamId = "127",
        sportSlug = "football",
        leagueSlug = "college-football",
        sportDisplayName = "American Football",
        leagueDisplayName = "NCAA Division 1",
        name = "Michigan State Spartans",
        shortName = "Spartans",
        abbreviation = "MSU",
        primaryColorHex = "#18453B",
        alternateColorHex = null,
        logoUrl = null,
      )
    vm.onToggleTeamFollow(teamResult)
    advanceUntilIdle()

    val followed = vm.uiState.value.followedTeams.single()
    vm.requestRemoveTeam(followed)
    assertEquals(followed, vm.uiState.value.teamPendingRemoval)

    vm.confirmRemoveTeam()
    advanceUntilIdle()

    assertNull(vm.uiState.value.teamPendingRemoval)
    assertTrue(vm.uiState.value.followedTeams.isEmpty())
    assertTrue(vm.uiState.value.dashboardItems.isEmpty())
  }

  @Test
  fun `toggleLiveGameExpanded expands and collapses live event ids`() = runTest {
    val repo = FakeSportsRepository()
    val vm = SportsBallViewModel(repo, enableAutoRefresh = false)
    advanceUntilIdle()

    assertTrue(vm.uiState.value.expandedEventIds.isEmpty())
    vm.toggleLiveGameExpanded("401671789")
    assertTrue("401671789" in vm.uiState.value.expandedEventIds)
    vm.toggleLiveGameExpanded("401671789")
    assertFalse("401671789" in vm.uiState.value.expandedEventIds)
  }

  @Test
  fun `notification settings updates and live game sync reach coordinator`() = runTest {
    val repo = FakeSportsRepository()
    repo.liveTeamIds = setOf("espn:football:nfl:8")
    val recordedUpdates = mutableListOf<List<LiveGame>>()
    val coordinator =
      object : com.example.notifications.NotificationCoordinator {
        private var state = com.example.notifications.NotificationSettingsState()

        override fun currentSettings() = state

        override fun setScoreAlertsEnabled(enabled: Boolean) {
          state = state.copy(scoreAlertsEnabled = enabled)
        }

        override fun setLiveActivityEnabled(enabled: Boolean) {
          state = state.copy(liveActivityEnabled = enabled)
        }

        override fun setLiveActivityStyle(style: com.example.notifications.LiveActivityStyle) {
          state = state.copy(liveActivityStyle = style)
        }

        override fun pinLiveGame(eventId: String, game: LiveGame?) {
          state = state.copy(pinnedEventIds = state.pinnedEventIds + eventId, dismissedEventIds = state.dismissedEventIds - eventId)
        }

        override fun unpinLiveGame(eventId: String) {
          state = state.copy(pinnedEventIds = state.pinnedEventIds - eventId, dismissedEventIds = state.dismissedEventIds + eventId)
        }

        override suspend fun onDashboardUpdated(liveGames: List<LiveGame>, trackedTeamIds: Set<String>) {
          recordedUpdates += liveGames
        }
      }

    val vm = SportsBallViewModel(repo, notificationCoordinator = coordinator, enableAutoRefresh = false)
    vm.onToggleTeamFollow(
      TeamSearchResult(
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
        alternateColorHex = null,
        logoUrl = null,
      )
    )
    advanceUntilIdle()

    assertTrue(recordedUpdates.any { list -> list.any { it.eventId == "ev-8" } })

    vm.openNotificationSheet()
    assertTrue(vm.uiState.value.showNotificationSheet)

    vm.setScoreAlertsEnabled(false)
    assertFalse(vm.uiState.value.notificationSettings.scoreAlertsEnabled)

    vm.setLiveActivityStyle(com.example.notifications.LiveActivityStyle.PROMOTED_LIVE_UPDATE)
    assertEquals(
      com.example.notifications.LiveActivityStyle.PROMOTED_LIVE_UPDATE,
      vm.uiState.value.notificationSettings.liveActivityStyle,
    )

    vm.toggleLiveGamePinned("ev-8")
    assertTrue("ev-8" in vm.uiState.value.notificationSettings.dismissedEventIds)

    vm.dismissNotificationSheet()
    assertFalse(vm.uiState.value.showNotificationSheet)
  }
}
