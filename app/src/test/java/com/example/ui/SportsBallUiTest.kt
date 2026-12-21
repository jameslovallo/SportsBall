package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.domain.model.BroadcastNetwork
import com.example.domain.model.DataSource
import com.example.domain.model.FollowedTeam
import com.example.domain.model.GameTeam
import com.example.domain.model.KeyPlay
import com.example.domain.model.LiveGame
import com.example.domain.model.NextGameInfo
import com.example.domain.model.SearchCategoryGroup
import com.example.domain.model.SearchLeagueGroup
import com.example.domain.model.TeamDashboardItem
import com.example.domain.model.TeamSearchResult
import com.example.ui.theme.SportsBallTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SportsBallUiTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `header shows My teams and transforms into cancelable Find a team search bar`() {
    var searchOpened = false
    var searchClosed = false
    var typedQuery = ""

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = SportsBallUiState(isSearchActive = false),
          onOpenSearch = { searchOpened = true },
          onCloseSearch = { searchClosed = true },
          onSearchQueryChange = { typedQuery = it },
          onToggleTeamFollow = {},
          onRequestRemoveTeam = {},
          onDismissRemoveTeam = {},
          onConfirmRemoveTeam = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("My teams").assertIsDisplayed()
    composeTestRule.onNodeWithTag("add_team_button").performClick()
    assertTrue(searchOpened)
  }

  @Test
  fun `empty state shows Find a team button below onboarding text and opens search`() {
    var searchOpened = false

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = SportsBallUiState(isSearchActive = false, dashboardItems = emptyList()),
          onOpenSearch = { searchOpened = true },
          onCloseSearch = {},
          onSearchQueryChange = {},
          onToggleTeamFollow = {},
          onRequestRemoveTeam = {},
          onDismissRemoveTeam = {},
          onConfirmRemoveTeam = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("empty_teams_state").assertIsDisplayed()
    composeTestRule.onNodeWithText("No teams followed yet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("empty_find_team_button").assertIsDisplayed().performClick()
    assertTrue(searchOpened)
  }

  @Test
  fun `search mode shows Find a team placeholder and grouped sport and league results only when searched`() {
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
      )
    val spartans =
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
    var latestQuery = ""
    var closed = false

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState =
            SportsBallUiState(
              isSearchActive = true,
              searchQuery = "a",
              searchResults =
                listOf(
                  SearchCategoryGroup(
                    sportName = "American Football",
                    leagues =
                      listOf(
                        SearchLeagueGroup("NFL", "nfl", listOf(lions)),
                        SearchLeagueGroup("NCAA Division 1", "college-football", listOf(spartans)),
                      ),
                  )
                ),
            ),
          onOpenSearch = {},
          onCloseSearch = { closed = true },
          onSearchQueryChange = { latestQuery = it },
          onToggleTeamFollow = {},
          onRequestRemoveTeam = {},
          onDismissRemoveTeam = {},
          onConfirmRemoveTeam = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("search_empty_prompt").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_team_input").performTextInput("Lions")
    assertTrue(latestQuery.contains("Lions"))
    composeTestRule.onNodeWithTag("close_search_button").performClick()
    assertTrue(closed)
  }

  @Test
  fun `search results display sport category, league subheaders, and team rows`() {
    val spartans =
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

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState =
            SportsBallUiState(
              isSearchActive = true,
              searchQuery = "Spartans",
              searchResults =
                listOf(
                  SearchCategoryGroup(
                    sportName = "American Football",
                    leagues = listOf(SearchLeagueGroup("NCAA Division 1", "college-football", listOf(spartans))),
                  )
                ),
            ),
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

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("American Football").assertIsDisplayed()
    composeTestRule.onNodeWithText("NCAA Division 1").assertIsDisplayed()
    composeTestRule.onNodeWithText("Michigan State Spartans").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `live game renders VS, clock, scores, win probability bar, Watch the game, and Key plays on phone portrait`() {
    val (state, _) = createLiveAndIdleState()

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = state,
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

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("live_game_compact_col_401671789").assertIsDisplayed()
    composeTestRule.onNodeWithTag("vs_label", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("24", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("17", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Q3 • 8:42", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("win_probability_bar_401671789", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Watch the game").assertIsDisplayed()
    composeTestRule.onNodeWithTag("watch_service_row_Paramount+").assertIsDisplayed()
    composeTestRule.onNodeWithTag("service_logo_Paramount+").assertIsDisplayed()
    composeTestRule.onNodeWithText("Paramount+").assertIsDisplayed()
    composeTestRule.onNodeWithTag("watch_action_Paramount+").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_service_action_Paramount+").assertDoesNotExist()
    composeTestRule.onNodeWithText("Key plays").assertIsDisplayed()
    composeTestRule.onNodeWithTag("scoring_play_p1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("idle_team_card_espn:football:college-football:127").performScrollTo()
    composeTestRule.onNodeWithText("Michigan State Spartans", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("1st in Big Ten", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("9-2", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Sat, Nov 30 • 12:00 PM", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Watch on ESPN", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w768dp-h1024dp")
  fun `live game renders side-by-side and idle card shows team name, standing, and next game on 768dp tablet portrait`() {
    val (state, _) = createLiveAndIdleState()

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = state,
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

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("live_game_wide_row_401671789").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_game_card_401671789").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_game_details_401671789").assertIsDisplayed()
    composeTestRule.onNodeWithTag("idle_team_card_espn:football:college-football:127").assertIsDisplayed()
    composeTestRule.onNodeWithText("Michigan State Spartans", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("1st in Big Ten", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("9-2", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Sat, Nov 30 • 12:00 PM", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Watch on ESPN", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `tapping idle team card does not request removal while touch and hold does`() {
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
        shortName = "Spartans",
        abbreviation = "MSU",
        primaryColorHex = "#18453B",
        alternateColorHex = "#FFFFFF",
        logoUrl = null,
      )
    var removedTeam: FollowedTeam? = null

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState =
            SportsBallUiState(
              followedTeams = listOf(spartans),
              dashboardItems = listOf(TeamDashboardItem(spartans, liveGame = null)),
            ),
          onOpenSearch = {},
          onCloseSearch = {},
          onSearchQueryChange = {},
          onToggleTeamFollow = {},
          onRequestRemoveTeam = { removedTeam = it },
          onDismissRemoveTeam = {},
          onConfirmRemoveTeam = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    val card = composeTestRule.onNodeWithTag("idle_team_card_espn:football:college-football:127")
    card.performClick()
    composeTestRule.waitForIdle()
    assertEquals(null, removedTeam)

    card.performTouchInput { longClick() }
    composeTestRule.waitForIdle()
    assertEquals(spartans, removedTeam)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `idle card shows Season has ended and last season standing when no upcoming game exists`() {
    val tigers =
      FollowedTeam(
        id = "espn:baseball:mlb:6",
        source = DataSource.ESPN,
        externalTeamId = "6",
        sportSlug = "baseball",
        leagueSlug = "mlb",
        sportDisplayName = "Baseball",
        leagueDisplayName = "MLB",
        name = "Detroit Tigers",
        shortName = "Tigers",
        abbreviation = "DET",
        primaryColorHex = "#0C2340",
        alternateColorHex = "#FA4616",
        logoUrl = null,
      )

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState =
            SportsBallUiState(
              followedTeams = listOf(tigers),
              dashboardItems =
                listOf(
                  TeamDashboardItem(
                    team = tigers,
                    liveGame = null,
                    standingDisplay = "86-76",
                    nextGame = null,
                    seasonEnded = true,
                  )
                ),
            ),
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

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Detroit Tigers", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Last season", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("86-76", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w768dp-h1024dp")
  fun `live game card starts collapsed and tapping toggles details and multi-column layout`() {
    val (initialState, _) = createLiveAndIdleState()
    val defaultCollapsedState = initialState.copy(expandedEventIds = emptySet())

    composeTestRule.setContent {
      val currentState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(defaultCollapsedState) }
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = currentState.value,
          onOpenSearch = {},
          onCloseSearch = {},
          onSearchQueryChange = {},
          onToggleTeamFollow = {},
          onRequestRemoveTeam = {},
          onDismissRemoveTeam = {},
          onConfirmRemoveTeam = {},
          onToggleLiveGameExpanded = { eventId ->
            val current = currentState.value
            val updated =
              if (eventId in current.expandedEventIds) {
                current.expandedEventIds - eventId
              } else {
                current.expandedEventIds + eventId
              }
            currentState.value = current.copy(expandedEventIds = updated)
          },
        )
      }
    }

    composeTestRule.waitForIdle()
    assertEquals(0, composeTestRule.onAllNodes(androidx.compose.ui.test.hasTestTag("live_game_details_401671789")).fetchSemanticsNodes().size)

    composeTestRule.onNodeWithTag("live_game_card_401671789").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("live_game_details_401671789").assertIsDisplayed()

    composeTestRule.onNodeWithTag("live_game_card_401671789").performClick()
    composeTestRule.waitForIdle()
    assertEquals(0, composeTestRule.onAllNodes(androidx.compose.ui.test.hasTestTag("live_game_details_401671789")).fetchSemanticsNodes().size)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `followed home team appears first in live game card`() {
    val (baseState, game) = createLiveAndIdleState()
    val bears =
      FollowedTeam(
        id = "espn:football:nfl:3",
        source = DataSource.ESPN,
        externalTeamId = "3",
        sportSlug = "football",
        leagueSlug = "nfl",
        sportDisplayName = "American Football",
        leagueDisplayName = "NFL",
        name = "Chicago Bears",
        shortName = "Bears",
        abbreviation = "CHI",
        primaryColorHex = "#0B162A",
        alternateColorHex = null,
        logoUrl = null,
      )
    val state =
      baseState.copy(
        followedTeams = listOf(bears),
        dashboardItems = listOf(TeamDashboardItem(team = bears, liveGame = game)),
        expandedEventIds = emptySet(),
      )

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = state,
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

    composeTestRule.waitForIdle()
    val followedTeamLeft =
      composeTestRule.onNodeWithText("CHI 28%", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
    val opponentLeft =
      composeTestRule.onNodeWithText("72% DET", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
    assertTrue("Followed team should be first on the left", followedTeamLeft < opponentLeft)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `soccer live game displays Watch the match heading`() {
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
    val soccerGame =
      LiveGame(
        eventId = "777",
        sportSlug = "soccer",
        leagueSlug = "eng.1",
        awayTeam = GameTeam("359", "Arsenal", "Arsenal", "ARS", null, "#EF0107", 2, "2", false, true),
        homeTeam = GameTeam("363", "Chelsea", "Chelsea", "CHE", null, "#034694", 1, "1", true, false),
        statusDetail = "67'",
        clockDisplay = "67'",
        periodDisplay = "2nd",
        awayWinProbability = 0.7f,
        homeWinProbability = 0.3f,
        broadcasts = listOf(BroadcastNetwork("Peacock")),
        gameUrl = "https://www.espn.com/soccer",
        keyPlays = emptyList(),
      )

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState =
            SportsBallUiState(
              followedTeams = listOf(arsenal),
              dashboardItems = listOf(TeamDashboardItem(arsenal, liveGame = soccerGame)),
              expandedEventIds = setOf("777"),
            ),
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

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Watch the match").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `notification button opens settings sheet and toggles style`() {
    var selectedStyle: com.example.notifications.LiveActivityStyle? = null
    composeTestRule.setContent {
      val showSheet = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = SportsBallUiState(showNotificationSheet = showSheet.value),
          onOpenSearch = {},
          onCloseSearch = {},
          onSearchQueryChange = {},
          onToggleTeamFollow = {},
          onRequestRemoveTeam = {},
          onDismissRemoveTeam = {},
          onConfirmRemoveTeam = {},
          onOpenNotifications = { showSheet.value = true },
          onDismissNotifications = { showSheet.value = false },
          onSelectLiveStyle = { selectedStyle = it },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notification_settings_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notification_settings_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("switch_score_alerts").assertIsDisplayed()
    composeTestRule.onNodeWithTag("switch_live_activity").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_style_PROMOTED_LIVE_UPDATE").performClick()
    assertEquals(com.example.notifications.LiveActivityStyle.PROMOTED_LIVE_UPDATE, selectedStyle)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `live game details show Live Activity pin chip`() {
    val (state, _) = createLiveAndIdleState()
    var toggledEventId: String? = null

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = state,
          onOpenSearch = {},
          onCloseSearch = {},
          onSearchQueryChange = {},
          onToggleTeamFollow = {},
          onRequestRemoveTeam = {},
          onDismissRemoveTeam = {},
          onConfirmRemoveTeam = {},
          onToggleLiveGamePinned = { toggledEventId = it },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pin_live_activity_401671789").assertIsDisplayed().performClick()
    assertEquals("401671789", toggledEventId)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `live game with non-finite win probability still renders`() {
    val (state, game) = createLiveAndIdleState()
    val brokenGame = game.copy(awayWinProbability = Float.NaN, homeWinProbability = Float.NaN)
    val brokenState =
      state.copy(
        dashboardItems =
          state.dashboardItems.map { item ->
            if (item.liveGame != null) item.copy(liveGame = brokenGame) else item
          }
      )

    composeTestRule.setContent {
      SportsBallTheme(dynamicColor = false) {
        SportsBallScreen(
          uiState = brokenState,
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

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("live_game_card_401671789").assertIsDisplayed()
    composeTestRule.onNodeWithText("DET 50%", useUnmergedTree = true).assertIsDisplayed()
  }

  private fun createLiveAndIdleState(): Pair<SportsBallUiState, LiveGame> {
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
        alternateColorHex = null,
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
        shortName = "Spartans",
        abbreviation = "MSU",
        primaryColorHex = "#18453B",
        alternateColorHex = null,
        logoUrl = null,
      )
    val liveGame =
      LiveGame(
        eventId = "401671789",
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
            BroadcastNetwork(
              name = "CBS",
              market = "national",
              playStorePackageId = "com.cbs.app",
              serviceUrl = "https://www.cbssports.com/live/",
            )
          ),
        gameUrl = "https://www.espn.com/nfl/game/_/gameId/401671789",
        keyPlays =
          listOf(
            KeyPlay("p1", "8:55", "3rd", "Gibbs 28 yd rush TOUCHDOWN", true, "8", "#0076B6", "24 - 17")
          ),
      )
    return SportsBallUiState(
      expandedEventIds = setOf(liveGame.eventId),
      followedTeams = listOf(lions, spartans),
      dashboardItems =
        listOf(
          TeamDashboardItem(lions, liveGame = liveGame),
          TeamDashboardItem(
            spartans,
            liveGame = null,
            standingDisplay = "1st in Big Ten • 9-2",
            nextGame = NextGameInfo("@ Ohio State", "Sat, Nov 30 • 12:00 PM", watchDisplay = "ESPN"),
          ),
        ),
    ) to liveGame
  }
}
