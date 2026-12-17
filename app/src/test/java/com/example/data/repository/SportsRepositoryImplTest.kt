package com.example.data.repository

import com.example.data.local.FollowedTeamDao
import com.example.data.local.FollowedTeamEntity
import com.example.data.remote.EspnApiService
import com.example.data.remote.EspnBroadcastDto
import com.example.data.remote.EspnCompetitionDto
import com.example.data.remote.EspnCompetitorDto
import com.example.data.remote.EspnEventDto
import com.example.data.remote.EspnGameSummaryResponse
import com.example.data.remote.EspnLeagueDto
import com.example.data.remote.EspnPlayDto
import com.example.data.remote.EspnScoreboardResponse
import com.example.data.remote.EspnSportDto
import com.example.data.remote.EspnStatusDto
import com.example.data.remote.EspnStatusTypeDto
import com.example.data.remote.EspnTeamDetailDto
import com.example.data.remote.EspnTeamDetailResponse
import com.example.data.remote.EspnTeamDto
import com.example.data.remote.EspnTeamRecordDto
import com.example.data.remote.EspnTeamWrapperDto
import com.example.data.remote.EspnTeamsResponse
import com.example.data.remote.EspnRecordItemDto
import com.example.data.remote.EspnScheduleSeasonDto
import com.example.data.remote.EspnScheduleTeamDto
import com.example.data.remote.EspnTeamScheduleResponse
import com.example.data.remote.EspnWinProbabilityDto
import com.example.data.remote.TheSportsDbApiService
import com.example.data.remote.TheSportsDbSearchTeamsResponse
import com.example.data.remote.TheSportsDbTeamDto
import com.example.domain.model.DataSource
import com.example.domain.model.FollowedTeam
import com.example.domain.model.LeagueDefinition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsRepositoryImplTest {

  private class FakeFollowedTeamDao : FollowedTeamDao {
    private val items = MutableStateFlow<List<FollowedTeamEntity>>(emptyList())

    override fun observeAll(): Flow<List<FollowedTeamEntity>> = items

    override suspend fun insert(team: FollowedTeamEntity) {
      items.value = items.value.filterNot { it.id == team.id } + team
    }

    override suspend fun deleteById(teamId: String) {
      items.value = items.value.filterNot { it.id == teamId }
    }
  }

  private val testLeagues =
    listOf(
      LeagueDefinition("American Football", "NFL", "football", "nfl", 1),
      LeagueDefinition("American Football", "NCAA Division 1", "football", "college-football", 2),
    )

  private val fakeEspnApi =
    object : EspnApiService {
      override suspend fun getTeams(sport: String, league: String, limit: Int): EspnTeamsResponse {
        val teamDto =
          when (league) {
            "nfl" -> EspnTeamDto(id = "8", displayName = "Detroit Lions", shortDisplayName = "Lions", abbreviation = "DET", color = "0076b6")
            "college-football" -> EspnTeamDto(id = "127", displayName = "Michigan State Spartans", shortDisplayName = "Spartans", abbreviation = "MSU", color = "18453b")
            else -> null
          }
        return EspnTeamsResponse(
          sports =
            listOf(
              EspnSportDto(
                leagues =
                  listOf(
                    EspnLeagueDto(
                      teams = listOfNotNull(teamDto?.let { EspnTeamWrapperDto(it) })
                    )
                  )
              )
            )
        )
      }

      override suspend fun getTeamDetail(sport: String, league: String, teamId: String): EspnTeamDetailResponse {
        return if (league == "college-football" && teamId == "127") {
          EspnTeamDetailResponse(
            team =
              EspnTeamDetailDto(
                id = "127",
                displayName = "Michigan State Spartans",
                standingSummary = "2nd in Big Ten",
                record = EspnTeamRecordDto(items = listOf(EspnRecordItemDto(type = "total", summary = "8-3"))),
                nextEvent =
                  listOf(
                    EspnEventDto(
                      id = "401679999",
                      competitions =
                        listOf(
                          EspnCompetitionDto(
                            status = EspnStatusDto(type = EspnStatusTypeDto(state = "pre", shortDetail = "11/30 - 12:00 PM EST")),
                            competitors =
                              listOf(
                                EspnCompetitorDto(
                                  id = "127",
                                  homeAway = "home",
                                  team = EspnTeamDto(id = "127", displayName = "Michigan State Spartans", shortDisplayName = "Spartans"),
                                ),
                                EspnCompetitorDto(
                                  id = "194",
                                  homeAway = "away",
                                  team = EspnTeamDto(id = "194", displayName = "Ohio State Buckeyes", shortDisplayName = "Ohio State"),
                                ),
                              ),
                          )
                        ),
                    )
                  ),
              )
          )
        } else {
          EspnTeamDetailResponse()
        }
      }

      override suspend fun getTeamSchedule(
        sport: String,
        league: String,
        teamId: String,
        season: Int?,
        seasonType: Int?,
      ): EspnTeamScheduleResponse {
        return when {
          league == "college-football" && teamId == "127" && season == null ->
            EspnTeamScheduleResponse(
              season = EspnScheduleSeasonDto(year = 2026, displayName = "2026"),
              team = EspnScheduleTeamDto(id = "127", recordSummary = "0-0"),
              events = emptyList(),
            )
          league == "college-football" && teamId == "127" && season == 2025 ->
            EspnTeamScheduleResponse(
              season = EspnScheduleSeasonDto(year = 2025, displayName = "2025"),
              team =
                EspnScheduleTeamDto(
                  id = "127",
                  standingSummary = "11th in Big Ten",
                  recordSummary = "5-7",
                ),
            )
          else -> EspnTeamScheduleResponse()
        }
      }

      override suspend fun getScoreboard(sport: String, league: String): EspnScoreboardResponse {
        return when (league) {
          "nfl" ->
            EspnScoreboardResponse(
              events =
                listOf(
                  EspnEventDto(
                    id = "401671789",
                    competitions =
                      listOf(
                        EspnCompetitionDto(
                          competitors =
                            listOf(
                              EspnCompetitorDto(
                                id = "8",
                                homeAway = "away",
                                score = "21",
                                team = EspnTeamDto(id = "8", displayName = "Detroit Lions", abbreviation = "DET", color = "0076b6"),
                              ),
                              EspnCompetitorDto(
                                id = "3",
                                homeAway = "home",
                                score = "14",
                                team = EspnTeamDto(id = "3", displayName = "Chicago Bears", abbreviation = "CHI", color = "0b162a"),
                              ),
                            ),
                          status = EspnStatusDto(displayClock = "5:10", period = 4, type = EspnStatusTypeDto(state = "in", shortDetail = "5:10 - 4th")),
                          broadcasts = listOf(EspnBroadcastDto(names = listOf("FOX"))),
                        )
                      ),
                  )
                )
            )
          else -> EspnScoreboardResponse(events = emptyList())
        }
      }

      override suspend fun getGameSummary(sport: String, league: String, eventId: String): EspnGameSummaryResponse =
        EspnGameSummaryResponse(
          winprobability = listOf(EspnWinProbabilityDto(homeWinPercentage = 0.25)),
          plays =
            listOf(
              EspnPlayDto(
                id = "play1",
                text = "Touchdown Lions!",
                scoringPlay = true,
                awayScore = 21,
                homeScore = 14,
              )
            ),
        )
    }

  private val fakeSportsDbApi =
    object : TheSportsDbApiService {
      override suspend fun searchTeams(query: String): TheSportsDbSearchTeamsResponse {
        return if (query.contains("Lions", ignoreCase = true)) {
          TheSportsDbSearchTeamsResponse(
            teams =
              listOf(
                // Duplicate of ESPN team (should be deduplicated)
                TheSportsDbTeamDto(
                  idTeam = "134922",
                  strTeam = "Detroit Lions",
                  strSport = "American Football",
                  strLeague = "NFL",
                ),
                // Extra worldwide rugby team
                TheSportsDbTeamDto(
                  idTeam = "999001",
                  strTeam = "British & Irish Lions",
                  strSport = "Rugby",
                  strLeague = "International Rugby",
                ),
              )
          )
        } else {
          TheSportsDbSearchTeamsResponse(teams = emptyList())
        }
      }
    }

  @Test
  fun `searchTeams emits empty list for blank or single-char queries`() = runTest {
    val repo = SportsRepositoryImpl(FakeFollowedTeamDao(), fakeEspnApi, fakeSportsDbApi, testLeagues, Dispatchers.Unconfined)
    assertEquals(emptyList<Any>(), repo.searchTeams("", emptySet()).first())
    assertEquals(emptyList<Any>(), repo.searchTeams(" ", emptySet()).first())
    assertEquals(emptyList<Any>(), repo.searchTeams("a", emptySet()).first())
  }

  @Test
  fun `searchTeams groups results by sport and league and deduplicates TheSportsDB overlap`() = runTest {
    val repo = SportsRepositoryImpl(FakeFollowedTeamDao(), fakeEspnApi, fakeSportsDbApi, testLeagues, Dispatchers.Unconfined)

    val lionsResults = repo.searchTeams("Lions", emptySet()).first()
    assertEquals(2, lionsResults.size)
    val footballGroup = lionsResults.first { it.sportName == "American Football" }
    assertEquals("NFL", footballGroup.leagues.single().leagueName)
    assertEquals(1, footballGroup.leagues.single().teams.size)
    assertEquals("Detroit Lions", footballGroup.leagues.single().teams.single().name)

    val rugbyGroup = lionsResults.first { it.sportName == "Rugby" }
    assertEquals("British & Irish Lions", rugbyGroup.leagues.single().teams.single().name)

    val spartansResults = repo.searchTeams("Spartans", emptySet()).first()
    assertEquals(1, spartansResults.size)
    assertEquals("American Football", spartansResults.first().sportName)
    assertEquals("NCAA Division 1", spartansResults.first().leagues.single().leagueName)
    assertEquals("Michigan State Spartans", spartansResults.first().leagues.single().teams.single().name)
  }

  @Test
  fun `fetchDashboard puts live games at the top ahead of idle teams`() = runTest {
    val repo = SportsRepositoryImpl(FakeFollowedTeamDao(), fakeEspnApi, fakeSportsDbApi, testLeagues, Dispatchers.Unconfined)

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
        addedAtMillis = 1L,
      )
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
        addedAtMillis = 2L,
      )

    // Spartans added first, Lions second, but Lions has a live game -> Lions MUST be first!
    val dashboard = repo.fetchDashboard(listOf(spartans, lions))
    assertEquals(2, dashboard.size)
    assertEquals("Detroit Lions", dashboard[0].team.name)
    assertNotNull(dashboard[0].liveGame)
    assertTrue(dashboard[0].isLive)
    assertEquals("Michigan State Spartans", dashboard[1].team.name)
    assertNull(dashboard[1].liveGame)
    assertFalse(dashboard[1].isLive)
    assertEquals("2nd in Big Ten • 8-3", dashboard[1].standingDisplay)
    assertEquals("vs Ohio State", dashboard[1].nextGame?.matchupDisplay)
    assertEquals("11/30 - 12:00 PM EST", dashboard[1].nextGame?.dateTimeDisplay)
  }

  @Test
  fun `fetchDashboard falls back to previous season standing when team season ended`() = runTest {
    val offseasonEspnApi =
      object : EspnApiService {
        override suspend fun getTeams(sport: String, league: String, limit: Int) = fakeEspnApi.getTeams(sport, league, limit)

        override suspend fun getScoreboard(sport: String, league: String) = EspnScoreboardResponse(events = emptyList())

        override suspend fun getGameSummary(sport: String, league: String, eventId: String) = EspnGameSummaryResponse()

        override suspend fun getTeamDetail(sport: String, league: String, teamId: String) =
          EspnTeamDetailResponse(
            team = EspnTeamDetailDto(id = "127", standingSummary = null, record = null, nextEvent = emptyList())
          )

        override suspend fun getTeamSchedule(sport: String, league: String, teamId: String, season: Int?, seasonType: Int?) =
          fakeEspnApi.getTeamSchedule(sport, league, teamId, season, seasonType)
      }

    val repo = SportsRepositoryImpl(FakeFollowedTeamDao(), offseasonEspnApi, fakeSportsDbApi, testLeagues, Dispatchers.Unconfined)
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

    val dashboard = repo.fetchDashboard(listOf(spartans))
    assertEquals(1, dashboard.size)
    assertNull(dashboard[0].nextGame)
    assertEquals("11th in Big Ten • 5-7 (2025)", dashboard[0].standingDisplay)
  }

  @Test
  fun `fetchDashboard falls back from empty postseason schedule to regular season standing`() = runTest {
    val bowlSeasonEspnApi =
      object : EspnApiService {
        override suspend fun getTeams(sport: String, league: String, limit: Int) = fakeEspnApi.getTeams(sport, league, limit)

        override suspend fun getScoreboard(sport: String, league: String) = EspnScoreboardResponse(events = emptyList())

        override suspend fun getGameSummary(sport: String, league: String, eventId: String) = EspnGameSummaryResponse()

        override suspend fun getTeamDetail(sport: String, league: String, teamId: String) =
          EspnTeamDetailResponse(
            team = EspnTeamDetailDto(id = "127", standingSummary = null, record = null, nextEvent = emptyList())
          )

        override suspend fun getTeamSchedule(sport: String, league: String, teamId: String, season: Int?, seasonType: Int?) =
          when {
            season == null && seasonType == null ->
              EspnTeamScheduleResponse(
                season = EspnScheduleSeasonDto(year = 2026, type = 3, displayName = "2026"),
                team = EspnScheduleTeamDto(id = "127", standingSummary = "14th in Big Ten", recordSummary = null),
                events = emptyList(),
              )
            season == 2026 && seasonType == 2 ->
              EspnTeamScheduleResponse(
                season = EspnScheduleSeasonDto(year = 2026, type = 2, displayName = "2026"),
                team = EspnScheduleTeamDto(id = "127", standingSummary = "14th in Big Ten", recordSummary = "5-7"),
              )
            else -> EspnTeamScheduleResponse()
          }
      }

    val repo = SportsRepositoryImpl(FakeFollowedTeamDao(), bowlSeasonEspnApi, fakeSportsDbApi, testLeagues, Dispatchers.Unconfined)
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

    val dashboard = repo.fetchDashboard(listOf(spartans))
    assertEquals(1, dashboard.size)
    assertNull(dashboard[0].nextGame)
    assertEquals("14th in Big Ten • 5-7", dashboard[0].standingDisplay)
  }
}
