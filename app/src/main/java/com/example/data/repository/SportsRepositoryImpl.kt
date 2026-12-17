package com.example.data.repository

import com.example.data.local.FollowedTeamDao
import com.example.data.local.FollowedTeamEntity
import com.example.data.remote.EspnApiService
import com.example.data.remote.EspnEventDto
import com.example.data.remote.EspnGameSummaryResponse
import com.example.data.remote.EspnResponseMapper
import com.example.data.remote.NetworkLogoResolver
import com.example.data.remote.TheSportsDbApiService
import com.example.domain.model.BroadcastNetwork
import com.example.domain.model.DataSource
import com.example.domain.model.FollowedTeam
import com.example.domain.model.LeagueDefinition
import com.example.domain.model.LiveGame
import com.example.domain.model.NextGameInfo
import com.example.domain.model.SearchCategoryGroup
import com.example.domain.model.SearchLeagueGroup
import com.example.domain.model.SupportedLeagues
import com.example.domain.model.TeamDashboardItem
import com.example.domain.model.TeamSearchResult
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class SportsRepositoryImpl(
  private val followedTeamDao: FollowedTeamDao,
  private val espnApi: EspnApiService,
  private val theSportsDbApi: TheSportsDbApiService,
  private val leagues: List<LeagueDefinition> = SupportedLeagues.all,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
  private val networkLogoResolver: NetworkLogoResolver =
    object : NetworkLogoResolver {
      override suspend fun resolve(network: BroadcastNetwork): BroadcastNetwork = network
    },
) : SportsRepository {

  private val leagueTeamsCache = ConcurrentHashMap<String, List<TeamSearchResult>>()

  override val followedTeams: Flow<List<FollowedTeam>> =
    followedTeamDao.observeAll().map { entities -> entities.map { it.toDomain() } }

  override suspend fun followTeam(team: TeamSearchResult) {
    val entity =
      FollowedTeamEntity.fromDomain(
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
          addedAtMillis = clockMillis(),
        )
      )
    followedTeamDao.insert(entity)
  }

  override suspend fun unfollowTeam(teamId: String) {
    followedTeamDao.deleteById(teamId)
  }

  override fun searchTeams(query: String, followedIds: Set<String>): Flow<List<SearchCategoryGroup>> =
    flow {
      val trimmed = query.trim()
      if (trimmed.length < 2) {
        emit(emptyList())
        return@flow
      }

      val semaphore = Semaphore(8)
      val collectedEspn = ConcurrentHashMap<String, List<TeamSearchResult>>()

      coroutineScope {
        val sportsDbDeferred = async {
          try {
            val response = theSportsDbApi.searchTeams(trimmed)
            EspnResponseMapper.mapTheSportsDbTeams(response, followedIds)
          } catch (ce: CancellationException) {
            throw ce
          } catch (_: Exception) {
            emptyList()
          }
        }

        val espnJobs =
          leagues.sortedBy { it.priority }.map { league ->
            async {
              val key = "${league.sportSlug}:${league.leagueSlug}"
              val cached = leagueTeamsCache[key]
              val teams =
                if (cached != null) {
                  cached
                } else {
                  semaphore.withPermit {
                    try {
                      val resp = espnApi.getTeams(league.sportSlug, league.leagueSlug)
                      EspnResponseMapper.mapTeamsResponse(resp, league, followedIds).also {
                        if (it.isNotEmpty()) {
                          leagueTeamsCache[key] = it
                        }
                      }
                    } catch (ce: CancellationException) {
                      throw ce
                    } catch (_: Exception) {
                      emptyList()
                    }
                  }
                }
              val filtered = filterMatchingTeams(teams, trimmed, followedIds)
              if (filtered.isNotEmpty()) {
                collectedEspn[key] = filtered
              }
            }
          }

        espnJobs.awaitAll()
        val sportsDbMatches = filterMatchingTeams(sportsDbDeferred.await(), trimmed, followedIds)
        val merged = mergeAndGroupResults(collectedEspn.values.flatten(), sportsDbMatches)
        emit(merged)
      }
    }.flowOn(ioDispatcher)

  override suspend fun fetchDashboard(teams: List<FollowedTeam>): List<TeamDashboardItem> {
    if (teams.isEmpty()) return emptyList()

    return coroutineScope {
      val espnLeagues =
        teams
          .filter { it.source == DataSource.ESPN }
          .map { it.sportSlug to it.leagueSlug }
          .distinct()

      val scoreboards =
        espnLeagues
          .map { (sport, league) ->
            async(ioDispatcher) {
              val events =
                try {
                  espnApi.getScoreboard(sport, league).events.orEmpty()
                } catch (ce: CancellationException) {
                  throw ce
                } catch (_: Exception) {
                  emptyList()
                }
              (sport to league) to events
            }
          }
          .awaitAll()
          .toMap()

      // Find matching live event per team
      val teamToLiveEvent = mutableMapOf<String, Pair<FollowedTeam, EspnEventDto>>()
      for (team in teams) {
        if (team.source != DataSource.ESPN) continue
        val events = scoreboards[team.sportSlug to team.leagueSlug].orEmpty()
        val liveEvent =
          events.firstOrNull { event ->
            EspnResponseMapper.isLiveEvent(event) &&
              event.competitions?.firstOrNull()?.competitors.orEmpty().any { comp ->
                comp.id == team.externalTeamId || comp.team?.id == team.externalTeamId
              }
          }
        if (liveEvent != null) {
          teamToLiveEvent[team.id] = team to liveEvent
        }
      }

      // Fetch summaries once per unique live event
      val uniqueLiveEvents =
        teamToLiveEvent.values
          .mapNotNull { (team, event) ->
            val eventId = event.id ?: return@mapNotNull null
            Triple(eventId, team.sportSlug to team.leagueSlug, event)
          }
          .distinctBy { it.first }

      val liveGamesByEventId: Map<String, LiveGame> =
        uniqueLiveEvents
          .map { (eventId, slugs, event) ->
            async(ioDispatcher) {
              val (sport, league) = slugs
              val summary: EspnGameSummaryResponse? =
                try {
                  espnApi.getGameSummary(sport, league, eventId)
                } catch (ce: CancellationException) {
                  throw ce
                } catch (_: Exception) {
                  null
                }
              val liveGame = EspnResponseMapper.mapLiveGame(event, sport, league, summary)
              if (liveGame != null) {
                val baseBroadcasts =
                  if (liveGame.broadcasts.isNotEmpty()) {
                    liveGame.broadcasts
                  } else if (!liveGame.gameUrl.isNullOrBlank()) {
                    listOf(BroadcastNetwork(name = "ESPN", serviceUrl = liveGame.gameUrl))
                  } else {
                    emptyList()
                  }
                val enrichedBroadcasts =
                  baseBroadcasts
                    .map { network -> async { networkLogoResolver.resolve(network) } }
                    .awaitAll()
                eventId to liveGame.copy(broadcasts = enrichedBroadcasts)
              } else {
                null
              }
            }
          }
          .awaitAll()
          .filterNotNull()
          .toMap()

      val idleTeams =
        teams.filter { team ->
          val eventId = teamToLiveEvent[team.id]?.second?.id
          eventId == null || liveGamesByEventId[eventId] == null
        }

      val idleSemaphore = Semaphore(6)
      val idleInfoByTeamId: Map<String, Pair<String?, NextGameInfo?>> =
        idleTeams
          .map { team ->
            async(ioDispatcher) {
              idleSemaphore.withPermit {
                when (team.source) {
                  DataSource.ESPN -> {
                    val scoreboardEvents = scoreboards[team.sportSlug to team.leagueSlug].orEmpty()
                    val teamScoreboardEvents =
                      scoreboardEvents.filter { event ->
                        event.competitions?.firstOrNull()?.competitors.orEmpty().any { comp ->
                          comp.id == team.externalTeamId || comp.team?.id == team.externalTeamId
                        }
                      }
                    val detail =
                      try {
                        espnApi.getTeamDetail(team.sportSlug, team.leagueSlug, team.externalTeamId).team
                      } catch (ce: CancellationException) {
                        throw ce
                      } catch (_: Exception) {
                        null
                      }
                    val scoreboardRecord =
                      EspnResponseMapper.extractScoreboardRecord(
                        teamExternalId = team.externalTeamId,
                        events = teamScoreboardEvents,
                      )
                    var standing =
                      EspnResponseMapper.mapTeamStanding(
                        detail = detail,
                        scoreboardRecord = scoreboardRecord,
                      )
                    val now = clockMillis()
                    var nextGame =
                      EspnResponseMapper.mapNextGame(
                        teamExternalId = team.externalTeamId,
                        events = detail?.nextEvent.orEmpty(),
                        nowMillis = now,
                      )
                        ?: EspnResponseMapper.mapNextGame(
                          teamExternalId = team.externalTeamId,
                          events = teamScoreboardEvents,
                          nowMillis = now,
                        )

                    val needsScheduleLookup =
                      nextGame == null ||
                        standing == null ||
                        EspnResponseMapper.isZeroPlaceholderStanding(standing)

                    if (needsScheduleLookup) {
                      val currentSchedule =
                        try {
                          espnApi.getTeamSchedule(
                            team.sportSlug,
                            team.leagueSlug,
                            team.externalTeamId,
                          )
                        } catch (ce: CancellationException) {
                          throw ce
                        } catch (_: Exception) {
                          null
                        }

                      if (nextGame == null && currentSchedule != null) {
                        nextGame =
                          EspnResponseMapper.mapNextGame(
                            teamExternalId = team.externalTeamId,
                            events = currentSchedule.events.orEmpty(),
                            nowMillis = now,
                          )
                      }

                      val isPlaceholderStanding = EspnResponseMapper.isZeroPlaceholderStanding(standing)
                      if (standing == null || isPlaceholderStanding) {
                        val currentScheduleStanding =
                          EspnResponseMapper.mapScheduleStanding(
                            schedule = currentSchedule,
                            teamExternalId = team.externalTeamId,
                            includeSeasonSuffix = false,
                          )
                        if (currentScheduleStanding != null) {
                          standing = currentScheduleStanding
                        } else {
                          val currentYear =
                            currentSchedule?.season?.year
                              ?: Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR)

                          val resolvedSeasonStanding =
                            resolveFallbackScheduleStanding(
                              sportSlug = team.sportSlug,
                              leagueSlug = team.leagueSlug,
                              teamExternalId = team.externalTeamId,
                              currentYear = currentYear,
                              currentSeasonType = currentSchedule?.season?.type,
                            )

                          if (resolvedSeasonStanding != null) {
                            standing = resolvedSeasonStanding
                          } else if (isPlaceholderStanding) {
                            standing = null
                          }
                        }
                      }
                    }

                    team.id to (standing to nextGame)
                  }
                  DataSource.THESPORTSDB -> {
                    val nextEvents =
                      try {
                        theSportsDbApi.getNextEvents(team.externalTeamId).events.orEmpty()
                      } catch (ce: CancellationException) {
                        throw ce
                      } catch (_: Exception) {
                        emptyList()
                      }
                    val nextGame =
                      EspnResponseMapper.mapTheSportsDbNextGame(
                        teamName = team.name,
                        events = nextEvents,
                        nowMillis = clockMillis(),
                      )
                    team.id to (null to nextGame)
                  }
                }
              }
            }
          }
          .awaitAll()
          .toMap()

      val liveItems = mutableListOf<TeamDashboardItem>()
      val idleItems = mutableListOf<TeamDashboardItem>()
      val seenEventIds = mutableSetOf<String>()

      for (team in teams) {
        val eventPair = teamToLiveEvent[team.id]
        val eventId = eventPair?.second?.id
        val liveGame = if (eventId != null) liveGamesByEventId[eventId] else null

        if (liveGame != null) {
          if (seenEventIds.add(liveGame.eventId)) {
            liveItems.add(TeamDashboardItem(team = team, liveGame = liveGame))
          }
        } else {
          val (standingDisplay, nextGame) = idleInfoByTeamId[team.id] ?: (null to null)
          idleItems.add(
            TeamDashboardItem(
              team = team,
              liveGame = null,
              standingDisplay = standingDisplay,
              nextGame = nextGame,
            )
          )
        }
      }

      liveItems + idleItems
    }
  }

  private fun filterMatchingTeams(
    teams: List<TeamSearchResult>,
    query: String,
    followedIds: Set<String>,
  ): List<TeamSearchResult> {
    val tokens = query.lowercase().split(" ").filter { it.isNotBlank() }
    if (tokens.isEmpty()) return emptyList()
    return teams
      .filter { team ->
        val haystack =
          "${team.name} ${team.shortName} ${team.abbreviation} ${team.leagueDisplayName} ${team.sportDisplayName}"
            .lowercase()
        tokens.all { token -> haystack.contains(token) }
      }
      .map { it.copy(isFollowed = it.id in followedIds) }
  }

  private fun mergeAndGroupResults(
    espnResults: List<TeamSearchResult>,
    sportsDbResults: List<TeamSearchResult>,
  ): List<SearchCategoryGroup> {
    val seenNameSport = mutableSetOf<String>()
    val combined = mutableListOf<TeamSearchResult>()

    for (team in espnResults) {
      val dedupeKey = "${team.sportDisplayName.lowercase()}|${team.name.lowercase()}"
      if (seenNameSport.add(dedupeKey)) {
        combined.add(team)
      }
    }
    for (team in sportsDbResults) {
      val dedupeKey = "${team.sportDisplayName.lowercase()}|${team.name.lowercase()}"
      if (seenNameSport.add(dedupeKey)) {
        combined.add(team)
      }
    }

    val leaguePriority =
      leagues.associate {
        "${it.sportDisplayName}|${it.leagueDisplayName}" to it.priority
      }

    return combined
      .groupBy { it.sportDisplayName }
      .entries
      .sortedBy { it.key }
      .map { (sportName, sportTeams) ->
        val leagueGroups =
          sportTeams
            .groupBy { it.leagueDisplayName }
            .entries
            .sortedWith(
              compareBy(
                { leaguePriority["$sportName|${it.key}"] ?: 99 },
                { it.key },
              )
            )
            .map { (leagueName, leagueTeams) ->
              SearchLeagueGroup(
                leagueName = leagueName,
                leagueSlug = leagueTeams.first().leagueSlug,
                teams = leagueTeams.sortedBy { it.name },
              )
            }
        SearchCategoryGroup(sportName = sportName, leagues = leagueGroups)
      }
  }

  private suspend fun resolveFallbackScheduleStanding(
    sportSlug: String,
    leagueSlug: String,
    teamExternalId: String,
    currentYear: Int,
    currentSeasonType: Int?,
  ): String? {
    // 1. If default schedule was Postseason (type == 3) or Preseason (type == 1), check current year Regular Season (type == 2)
    if (currentSeasonType != 2) {
      val currentReg =
        fetchScheduleSafely(sportSlug, leagueSlug, teamExternalId, season = currentYear, seasonType = 2)
      EspnResponseMapper.mapScheduleStanding(
          schedule = currentReg,
          teamExternalId = teamExternalId,
          includeSeasonSuffix = false,
        )
        ?.let { return it }
    }

    // 2. Check previous season Regular Season (type == 2), then default previous season
    val prevReg =
      fetchScheduleSafely(sportSlug, leagueSlug, teamExternalId, season = currentYear - 1, seasonType = 2)
    EspnResponseMapper.mapScheduleStanding(
        schedule = prevReg,
        teamExternalId = teamExternalId,
        includeSeasonSuffix = true,
      )
      ?.let { return it }

    val prevDefault =
      fetchScheduleSafely(sportSlug, leagueSlug, teamExternalId, season = currentYear - 1, seasonType = null)
    EspnResponseMapper.mapScheduleStanding(
        schedule = prevDefault,
        teamExternalId = teamExternalId,
        includeSeasonSuffix = true,
      )
      ?.let { return it }

    // 3. Final fallback (year - 2) in case local system clock is ahead of real-world active season
    val twoYearsBack =
      fetchScheduleSafely(sportSlug, leagueSlug, teamExternalId, season = currentYear - 2, seasonType = 2)
    return EspnResponseMapper.mapScheduleStanding(
      schedule = twoYearsBack,
      teamExternalId = teamExternalId,
      includeSeasonSuffix = true,
    )
  }

  private suspend fun fetchScheduleSafely(
    sportSlug: String,
    leagueSlug: String,
    teamExternalId: String,
    season: Int?,
    seasonType: Int?,
  ): com.example.data.remote.EspnTeamScheduleResponse? =
    try {
      espnApi.getTeamSchedule(
        sport = sportSlug,
        league = leagueSlug,
        teamId = teamExternalId,
        season = season,
        seasonType = seasonType,
      )
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Exception) {
      null
    }
}
