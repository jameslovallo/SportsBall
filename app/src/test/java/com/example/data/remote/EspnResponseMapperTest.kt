package com.example.data.remote

import com.example.domain.model.DataSource
import com.example.domain.model.LeagueDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EspnResponseMapperTest {

  private val moshi = NetworkModule.createMoshi()

  @Test
  fun `mapTeamsResponse parses NFL and NCAA D1 teams accurately`() {
    val json =
      """
      {
        "sports": [{
          "id": "20",
          "name": "Football",
          "leagues": [{
            "id": "28",
            "name": "National Football League",
            "abbreviation": "NFL",
            "teams": [{
              "team": {
                "id": "8",
                "displayName": "Detroit Lions",
                "shortDisplayName": "Lions",
                "abbreviation": "DET",
                "color": "0076b6",
                "alternateColor": "b0b7bc",
                "logos": [{ "href": "https://a.espncdn.com/i/teamlogos/nfl/500/det.png" }]
              }
            }]
          }]
        }]
      }
      """
        .trimIndent()

    val response = moshi.adapter(EspnTeamsResponse::class.java).fromJson(json)!!
    val league = LeagueDefinition("American Football", "NFL", "football", "nfl", 1)
    val teams =
      EspnResponseMapper.mapTeamsResponse(
        response = response,
        league = league,
        followedTeamIds = setOf("espn:football:nfl:8"),
      )

    assertEquals(1, teams.size)
    val lions = teams.first()
    assertEquals("espn:football:nfl:8", lions.id)
    assertEquals(DataSource.ESPN, lions.source)
    assertEquals("American Football", lions.sportDisplayName)
    assertEquals("NFL", lions.leagueDisplayName)
    assertEquals("Detroit Lions", lions.name)
    assertEquals("DET", lions.abbreviation)
    assertEquals("#0076B6", lions.primaryColorHex)
    assertEquals("#B0B7BC", lions.alternateColorHex)
    assertTrue(lions.isFollowed)
  }

  @Test
  fun `isLiveEvent identifies in-progress games only`() {
    val live =
      EspnEventDto(
        id = "1",
        competitions = listOf(EspnCompetitionDto(status = EspnStatusDto(type = EspnStatusTypeDto(state = "in")))),
      )
    val pre =
      EspnEventDto(
        id = "2",
        competitions = listOf(EspnCompetitionDto(status = EspnStatusDto(type = EspnStatusTypeDto(state = "pre")))),
      )
    val post =
      EspnEventDto(
        id = "3",
        competitions = listOf(EspnCompetitionDto(status = EspnStatusDto(type = EspnStatusTypeDto(state = "post")))),
      )

    assertTrue(EspnResponseMapper.isLiveEvent(live))
    assertFalse(EspnResponseMapper.isLiveEvent(pre))
    assertFalse(EspnResponseMapper.isLiveEvent(post))
  }

  @Test
  fun `mapLiveGame maps scores, leading team, broadcasts, win probability, and football drive plays`() {
    val scoreboardJson =
      """
      {
        "events": [{
          "id": "401671789",
          "name": "Detroit Lions at Chicago Bears",
          "links": [{ "rel": ["summary"], "href": "https://www.espn.com/nfl/game/_/gameId/401671789" }],
          "competitions": [{
            "id": "401671789",
            "competitors": [
              {
                "id": "8",
                "homeAway": "away",
                "score": "24",
                "team": { "id": "8", "displayName": "Detroit Lions", "shortDisplayName": "Lions", "abbreviation": "DET", "color": "0076b6" }
              },
              {
                "id": "3",
                "homeAway": "home",
                "score": "17",
                "team": { "id": "3", "displayName": "Chicago Bears", "shortDisplayName": "Bears", "abbreviation": "CHI", "color": "0b162a" }
              }
            ],
            "status": {
              "displayClock": "8:42",
              "period": 3,
              "type": { "state": "in", "shortDetail": "8:42 - 3rd" }
            },
            "broadcasts": [{ "market": "national", "names": ["CBS", "Paramount+"] }]
          }]
        }]
      }
      """
        .trimIndent()

    val summaryJson =
      """
      {
        "winprobability": [
          { "homeWinPercentage": 0.45, "tiePercentage": 0.0 },
          { "homeWinPercentage": 0.28, "tiePercentage": 0.0 }
        ],
        "drives": {
          "previous": [{
            "plays": [{
              "id": "p1",
              "text": "J. Goff pass complete for 16 yds.",
              "scoringPlay": false,
              "clock": { "displayValue": "10:14" },
              "period": { "number": 3, "displayValue": "3rd" },
              "team": { "id": "8" }
            }]
          }],
          "current": {
            "plays": [{
              "id": "p2",
              "text": "J. Gibbs 28 yd rush TOUCHDOWN.",
              "scoringPlay": true,
              "awayScore": 24,
              "homeScore": 17,
              "clock": { "displayValue": "8:55" },
              "period": { "number": 3, "displayValue": "3rd" },
              "team": { "id": "8" }
            }]
          }
        }
      }
      """
        .trimIndent()

    val scoreboard = moshi.adapter(EspnScoreboardResponse::class.java).fromJson(scoreboardJson)!!
    val summary = moshi.adapter(EspnGameSummaryResponse::class.java).fromJson(summaryJson)!!
    val liveGame = EspnResponseMapper.mapLiveGame(scoreboard.events!!.first(), "football", "nfl", summary)

    assertNotNull(liveGame)
    liveGame!!
    assertEquals("401671789", liveGame.eventId)
    assertTrue(liveGame.awayTeam.isLeading)
    assertFalse(liveGame.homeTeam.isLeading)
    assertEquals(24, liveGame.awayTeam.score)
    assertEquals(17, liveGame.homeTeam.score)
    assertEquals("Q3 • 8:42", liveGame.clockDisplay)
    assertEquals("Q3", liveGame.periodDisplay)
    assertEquals("Q3", liveGame.keyPlays.first().periodDisplay)
    assertEquals(0.72f, liveGame.awayWinProbability, 0.01f)
    assertEquals(0.28f, liveGame.homeWinProbability, 0.01f)
    // CBS translates to its streaming app (Paramount+), and the duplicate row is removed.
    assertEquals(listOf("Paramount+"), liveGame.broadcasts.map { it.name })
    assertEquals("https://www.espn.com/nfl/game/_/gameId/401671789", liveGame.gameUrl)
    // Reversed so latest scoring play is first
    assertEquals(2, liveGame.keyPlays.size)
    assertTrue(liveGame.keyPlays.first().isScoringPlay)
    assertEquals("24 - 17", liveGame.keyPlays.first().scoreSummary)
    assertEquals("#0076B6", liveGame.keyPlays.first().teamColorHex)
  }

  @Test
  fun `clock labels use sport-specific period units`() {
    assertEquals(
      "Q2 • 0:00",
      EspnResponseMapper.formatGameClock("football", "nfl", "0:00", 2, "Halftime", null),
    )
    assertEquals(
      "P2 • 12:34",
      EspnResponseMapper.formatGameClock("hockey", "nhl", "12:34", 2, "12:34 - 2nd", null),
    )
    assertEquals(
      "H1 • 67'",
      EspnResponseMapper.formatGameClock("soccer", "eng.1", "67'", 1, "67'", null),
    )
    assertEquals("Q2", EspnResponseMapper.formatPeriodLabel("basketball", "nba", 2))
    assertEquals(
      "H2",
      EspnResponseMapper.formatPeriodLabel("basketball", "mens-college-basketball", 2),
    )
    assertEquals("OT", EspnResponseMapper.formatPeriodLabel("football", "nfl", 5))
    assertEquals("ET1", EspnResponseMapper.formatPeriodLabel("soccer", "eng.1", 3))
    assertEquals(
      "Top 5th",
      EspnResponseMapper.formatGameClock("baseball", "mlb", "", 5, "Top 5th", null),
    )
    assertEquals("Inn 5", EspnResponseMapper.formatPeriodLabel("baseball", "mlb", 5, "5th"))
    assertEquals("Q3", EspnResponseMapper.formatPeriodLabel("football", "nfl", 3, "P3"))
  }

  @Test
  fun `mapLiveGame handles soccer keyEvents and score-based win probability fallback`() {
    val event =
      EspnEventDto(
        id = "999",
        competitions =
          listOf(
            EspnCompetitionDto(
              competitors =
                listOf(
                  EspnCompetitorDto(
                    id = "359",
                    homeAway = "away",
                    score = "2",
                    team = EspnTeamDto(id = "359", displayName = "Arsenal", abbreviation = "ARS", color = "EF0107"),
                  ),
                  EspnCompetitorDto(
                    id = "363",
                    homeAway = "home",
                    score = "1",
                    team = EspnTeamDto(id = "363", displayName = "Chelsea", abbreviation = "CHE", color = "034694"),
                  ),
                ),
              status = EspnStatusDto(displayClock = "67'", type = EspnStatusTypeDto(state = "in", shortDetail = "67'")),
              geoBroadcasts = listOf(EspnGeoBroadcastDto(media = EspnBroadcastMediaDto("Peacock"))),
            )
          ),
      )

    val summary =
      EspnGameSummaryResponse(
        keyEvents =
          listOf(
            EspnSoccerKeyEventDto(
              id = "s1",
              text = "Goal! Bukayo Saka scores!",
              scoringPlay = true,
              clock = EspnClockDto("64'"),
              team = EspnPlayTeamRefDto("359"),
            )
          )
      )

    val game = EspnResponseMapper.mapLiveGame(event, "soccer", "eng.1", summary)!!
    assertTrue(game.awayTeam.isLeading)
    assertTrue(game.awayWinProbability > game.homeWinProbability)
    assertEquals(listOf("Peacock"), game.broadcasts.map { it.name })
    assertEquals(1, game.keyPlays.size)
    assertTrue(game.keyPlays.first().isScoringPlay)
  }

  @Test
  fun `computeWinProbabilities falls back to score when predictor is non-finite`() {
    val summary =
      EspnGameSummaryResponse(
        predictor = EspnPredictorDto(homeTeam = EspnPredictorTeamDto(gameProjection = "NaN"))
      )

    val (away, home) =
      EspnResponseMapper.computeWinProbabilities(summary, awayScore = 7, homeScore = 0)

    assertTrue(away.isFinite())
    assertTrue(home.isFinite())
    assertTrue(away > home)
  }

  @Test
  fun `computeWinProbabilities skips non-finite win probability entries`() {
    val summary =
      EspnGameSummaryResponse(
        winprobability =
          listOf(
            EspnWinProbabilityDto(homeWinPercentage = 0.6),
            EspnWinProbabilityDto(homeWinPercentage = Double.NaN),
          )
      )

    val (away, home) =
      EspnResponseMapper.computeWinProbabilities(summary, awayScore = 0, homeScore = 0)

    assertEquals(0.4f, away, 0.001f)
    assertEquals(0.6f, home, 0.001f)
  }

  @Test
  fun `normalizeHex rejects invalid strings and formats valid hex`() {
    assertEquals("#18453B", EspnResponseMapper.normalizeHex("18453b"))
    assertEquals("#0076B6", EspnResponseMapper.normalizeHex("#0076b6"))
    assertNull(EspnResponseMapper.normalizeHex("not-hex"))
    assertNull(EspnResponseMapper.normalizeHex("123"))
  }

  @Test
  fun `mapTeamStanding combines standing summary and overall record`() {
    val detail =
      EspnTeamDetailDto(
        standingSummary = "1st in NFC North",
        record = EspnTeamRecordDto(items = listOf(EspnRecordItemDto(type = "total", summary = "12-2"))),
      )
    assertEquals("1st in NFC North • 12-2", EspnResponseMapper.mapTeamStanding(detail))
    assertEquals(
      "12-2",
      EspnResponseMapper.mapTeamStanding(detail = null, scoreboardRecord = "12-2"),
    )
    assertNull(EspnResponseMapper.mapTeamStanding(detail = null, scoreboardRecord = null))
  }

  @Test
  fun `mapNextGame extracts opponent matchup and formats UTC date in target timezone`() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val nowMillis = 1766000000000L // 2025-12-17T19:33:20Z
    val event =
      EspnEventDto(
        id = "500",
        date = "2025-12-18T18:00Z",
        competitions =
          listOf(
            EspnCompetitionDto(
              status = EspnStatusDto(type = EspnStatusTypeDto(state = "pre", shortDetail = "12/18 - 1:00 PM EST")),
              competitors =
                listOf(
                  EspnCompetitorDto(
                    id = "8",
                    homeAway = "away",
                    team = EspnTeamDto(id = "8", shortDisplayName = "Lions"),
                  ),
                  EspnCompetitorDto(
                    id = "3",
                    homeAway = "home",
                    team = EspnTeamDto(id = "3", shortDisplayName = "Bears"),
                  ),
                ),
            )
          ),
      )

    val next = EspnResponseMapper.mapNextGame("8", listOf(event), nowMillis = nowMillis, timeZone = utc)
    assertNotNull(next)
    assertEquals("@ Bears", next!!.matchupDisplay)
    assertTrue(next.dateTimeDisplay.startsWith("Tomorrow"))
  }

  @Test
  fun `mapScheduleStanding formats previous season standing and computes record from completed events`() {
    val prevSchedule =
      EspnTeamScheduleResponse(
        season = EspnScheduleSeasonDto(year = 2025, displayName = "2025"),
        team = EspnScheduleTeamDto(id = "6", standingSummary = "2nd in AL Central", recordSummary = null),
        events =
          listOf(
            EspnEventDto(
              id = "g1",
              competitions =
                listOf(
                  EspnCompetitionDto(
                    status = EspnStatusDto(type = EspnStatusTypeDto(state = "post", completed = true)),
                    competitors =
                      listOf(
                        EspnCompetitorDto(id = "6", winner = true),
                        EspnCompetitorDto(id = "5", winner = false),
                      ),
                  )
                ),
            ),
            EspnEventDto(
              id = "g2",
              competitions =
                listOf(
                  EspnCompetitionDto(
                    status = EspnStatusDto(type = EspnStatusTypeDto(state = "post", completed = true)),
                    competitors =
                      listOf(
                        EspnCompetitorDto(id = "6", winner = true),
                        EspnCompetitorDto(id = "5", winner = false),
                      ),
                  )
                ),
            ),
            EspnEventDto(
              id = "g3",
              competitions =
                listOf(
                  EspnCompetitionDto(
                    status = EspnStatusDto(type = EspnStatusTypeDto(state = "post", completed = true)),
                    competitors =
                      listOf(
                        EspnCompetitorDto(id = "6", winner = false),
                        EspnCompetitorDto(id = "4", winner = true),
                      ),
                  )
                ),
            ),
          ),
      )

    assertEquals(
      "2nd in AL Central • 2-1 (2025)",
      EspnResponseMapper.mapScheduleStanding(prevSchedule, teamExternalId = "6", includeSeasonSuffix = true),
    )

    val unstartedOffseason =
      EspnTeamScheduleResponse(
        season = EspnScheduleSeasonDto(year = 2026, displayName = "2026"),
        team = EspnScheduleTeamDto(id = "6", standingSummary = "1st in AL Central", recordSummary = "0-0"),
        events = emptyList(),
      )
    assertNull(EspnResponseMapper.mapScheduleStanding(unstartedOffseason, teamExternalId = "6"))
    assertTrue(EspnResponseMapper.isZeroPlaceholderStanding("1st in AL Central • 0-0"))
  }

  @Test
  fun `moshi deserializes ESPN schedule JSON with object score and broadcast market`() {
    val scheduleJson =
      """
      {
        "season": { "year": 2025, "type": 2, "displayName": "2025" },
        "team": {
          "id": "127",
          "displayName": "Michigan State Spartans",
          "recordSummary": "5-7",
          "standingSummary": "14th in Big Ten"
        },
        "events": [{
          "id": "401628561",
          "date": "2025-11-30T20:30Z",
          "name": "Rutgers Scarlet Knights at Michigan State Spartans",
          "shortName": "RUTG @ MSU",
          "competitions": [{
            "id": "401628561",
            "date": "2025-11-30T20:30Z",
            "competitors": [
              {
                "id": "127",
                "homeAway": "home",
                "winner": false,
                "score": { "value": 14.0, "displayValue": "14" },
                "team": { "id": "127", "displayName": "Michigan State Spartans", "abbreviation": "MSU" }
              },
              {
                "id": "164",
                "homeAway": "away",
                "winner": true,
                "score": { "value": 41.0, "displayValue": "41" },
                "team": { "id": "164", "displayName": "Rutgers Scarlet Knights", "abbreviation": "RUTG" }
              }
            ],
            "broadcasts": [
              { "market": { "id": "1", "type": "National" }, "names": ["FS1"] }
            ],
            "status": {
              "type": { "state": "post", "completed": true, "shortDetail": "Final" }
            }
          }]
        }]
      }
      """
        .trimIndent()

    val parsed = moshi.adapter(EspnTeamScheduleResponse::class.java).fromJson(scheduleJson)
    assertNotNull(parsed)
    val event = parsed!!.events!!.first()
    assertEquals(
      "14",
      event.competitions!!.first().competitors!!.first().score,
    )
    assertEquals(
      "National",
      event.competitions!!.first().broadcasts!!.first().market,
    )
    assertEquals(
      "14th in Big Ten • 5-7",
      EspnResponseMapper.mapScheduleStanding(parsed, teamExternalId = "127"),
    )
  }

  @Test
  fun `moshi deserializes ESPN team detail JSON with nextEvent object market and score`() {
    val detailJson =
      """
      {
        "team": {
          "id": "6",
          "displayName": "Detroit Tigers",
          "standingSummary": "2nd in AL Central",
          "record": {
            "items": [{ "type": "total", "summary": "86-76" }]
          },
          "nextEvent": [{
            "id": "401700001",
            "date": "2026-03-26T17:10Z",
            "competitions": [{
              "id": "401700001",
              "competitors": [
                {
                  "id": "6",
                  "homeAway": "home",
                  "score": { "value": 0.0, "displayValue": "0" },
                  "team": { "id": "6", "displayName": "Detroit Tigers", "shortDisplayName": "Tigers" }
                },
                {
                  "id": "5",
                  "homeAway": "away",
                  "score": { "value": 0.0, "displayValue": "0" },
                  "team": { "id": "5", "displayName": "Cleveland Guardians", "shortDisplayName": "Guardians", "logos": [{ "href": "https://a.espncdn.com/i/teamlogos/mlb/500/cle.png", "rel": ["full", "default"] }] }
                }
              ],
              "broadcasts": [
                { "market": { "id": "2", "type": "Home" }, "names": ["FanDuel SN DET"] }
              ],
              "status": {
                "type": { "state": "pre", "shortDetail": "3/26 - 1:10 PM EDT" }
              }
            }]
          }]
        }
      }
      """
        .trimIndent()

    val parsed = moshi.adapter(EspnTeamDetailResponse::class.java).fromJson(detailJson)
    assertNotNull(parsed?.team)
    assertEquals("2nd in AL Central • 86-76", EspnResponseMapper.mapTeamStanding(parsed!!.team))
    val next = EspnResponseMapper.mapNextGame("6", parsed.team!!.nextEvent.orEmpty())
    assertNotNull(next)
    assertEquals("vs Guardians", next!!.matchupDisplay)
    assertEquals("FanDuel SN DET", next.watchDisplay)
    assertEquals("https://a.espncdn.com/i/teamlogos/mlb/500/cle.png", next.opponentLogoUrl)
  }

  @Test
  fun `mapNextGame extracts opponent logo and watch networks from schedule event`() {
    val event =
      EspnEventDto(
        id = "900",
        date = "2026-09-12T19:30Z",
        competitions =
          listOf(
            EspnCompetitionDto(
              date = "2026-09-12T19:30Z",
              status = EspnStatusDto(type = EspnStatusTypeDto(state = "pre", shortDetail = "9/12 - 3:30 PM EDT")),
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
                    team =
                      EspnTeamDto(
                        id = "194",
                        displayName = "Ohio State Buckeyes",
                        shortDisplayName = "Ohio State",
                        logos =
                          listOf(
                            EspnLogoDto("https://a.espncdn.com/i/teamlogos/ncaa/500/194.png", listOf("full", "default")),
                            EspnLogoDto("https://a.espncdn.com/i/teamlogos/ncaa/500-dark/194.png", listOf("full", "dark")),
                          ),
                      ),
                  ),
                ),
              broadcasts =
                listOf(
                  EspnBroadcastDto(media = EspnBroadcastMediaDto("Fox"), type = EspnBroadcastTypeDto("TV")),
                  EspnBroadcastDto(media = EspnBroadcastMediaDto("ESPN"), type = EspnBroadcastTypeDto("TV")),
                  EspnBroadcastDto(media = EspnBroadcastMediaDto("ESPN Radio"), type = EspnBroadcastTypeDto("Radio")),
                ),
            )
          ),
      )

    val next = EspnResponseMapper.mapNextGame("127", listOf(event))
    assertNotNull(next)
    assertEquals("vs Ohio State", next!!.matchupDisplay)
    assertEquals("https://a.espncdn.com/i/teamlogos/ncaa/500/194.png", next.opponentLogoUrl)
    assertEquals("Ohio State Buckeyes", next.opponentName)
    assertEquals("FOX Sports, ESPN", next.watchDisplay)
  }

  @Test
  fun `mapScheduleStanding ignores stale current record when past season is requested`() {
    val pastSeasonSchedule =
      EspnTeamScheduleResponse(
        season = EspnScheduleSeasonDto(year = 2026, type = 4, name = "Off Season", displayName = "2026"),
        requestedSeason = EspnScheduleSeasonDto(year = 2025, type = 2, displayName = "2025"),
        team = EspnScheduleTeamDto(id = "6", standingSummary = "4th in AL Central", recordSummary = "76-86"),
        events =
          listOf(
            EspnEventDto(
              id = "g1",
              competitions =
                listOf(
                  EspnCompetitionDto(
                    status = EspnStatusDto(type = EspnStatusTypeDto(state = "post", completed = true)),
                    competitors = listOf(EspnCompetitorDto(id = "6", winner = true), EspnCompetitorDto(id = "5", winner = false)),
                  )
                ),
            ),
            EspnEventDto(
              id = "g2",
              competitions =
                listOf(
                  EspnCompetitionDto(
                    status = EspnStatusDto(type = EspnStatusTypeDto(state = "post", completed = true)),
                    competitors = listOf(EspnCompetitorDto(id = "6", winner = false), EspnCompetitorDto(id = "5", winner = true)),
                  )
                ),
            ),
          ),
      )

    assertEquals(
      "4th in AL Central • 1-1 (2025)",
      EspnResponseMapper.mapScheduleStanding(pastSeasonSchedule, teamExternalId = "6", includeSeasonSuffix = true),
    )
    assertEquals("1-1", EspnResponseMapper.extractScheduleRecord(pastSeasonSchedule, "6", expectedSeasonYear = 2025))
  }

  @Test
  fun `detail record falls back to wins and losses stats when summary is missing`() {
    val detail =
      EspnTeamDetailDto(
        standingSummary = "15th in Big Ten",
        record =
          EspnTeamRecordDto(
            items =
              listOf(
                EspnRecordItemDto(
                  type = "total",
                  description = "Overall Record",
                  stats =
                    listOf(
                      EspnRecordStatDto(name = "wins", value = "4"),
                      EspnRecordStatDto(name = "losses", value = "8"),
                      EspnRecordStatDto(name = "ties", value = "0"),
                    ),
                )
              )
          ),
      )
    assertEquals("15th in Big Ten • 4-8", EspnResponseMapper.mapTeamStanding(detail))
  }
}
