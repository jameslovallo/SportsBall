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
import java.util.concurrent.atomic.AtomicBoolean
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

private data class IdleTeamInfo(
  val standingDisplay: String?,
  val nextGame: NextGameInfo?,
  val seasonEnded: Boolean,
)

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

  override suspend fun fetchDashboard(
    teams: List<FollowedTeam>,
    cachedItems: List<TeamDashboardItem>,
  ): List<TeamDashboardItem> {
    if (teams.isEmpty()) return emptyList()

    return coroutineScope {
      val anyNetworkSuccess = AtomicBoolean(false)
      val scoreboardFailures = ConcurrentHashMap.newKeySet<Pair<String, String>>()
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
                  espnApi.getScoreboard(sport, league).events.orEmpty().also {
                    anyNetworkSuccess.set(true)
                  }
                } catch (ce: CancellationException) {
                  throw ce
                } catch (_: Exception) {
                  scoreboardFailures.add(sport to league)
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
                  espnApi.getGameSummary(sport, league, eventId).also {
                    anyNetworkSuccess.set(true)
                  }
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

      val cachedByTeamId = cachedItems.associateBy { it.team.id }
      val cachedLiveByTeamKey: Map<Triple<String, String, String>, LiveGame> =
        cachedItems
          .flatMap { item ->
            val game = item.liveGame ?: return@flatMap emptyList()
            val sport = item.team.sportSlug
            val league = item.team.leagueSlug
            listOf(
              Triple(sport, league, game.awayTeam.id) to game,
              Triple(sport, league, game.homeTeam.id) to game,
            )
          }
          .toMap()
      val unresolvedLiveEventTeamIds =
        teams.mapNotNull { team ->
          val eventId = teamToLiveEvent[team.id]?.second?.id
          if (eventId != null && liveGamesByEventId[eventId] == null) team.id else null
        }.toSet()
      val cachedFallbackByTeamId: Map<String, TeamDashboardItem> =
        teams.mapNotNull { team ->
          val scoreboardFailed =
            team.source == DataSource.ESPN &&
              (team.sportSlug to team.leagueSlug) in scoreboardFailures
          if (!scoreboardFailed && team.id !in unresolvedLiveEventTeamIds) {
            return@mapNotNull null
          }
          val cachedLiveGame =
            cachedLiveByTeamKey[Triple(team.sportSlug, team.leagueSlug, team.externalTeamId)]
          when {
            cachedLiveGame != null -> team.id to TeamDashboardItem(team = team, liveGame = cachedLiveGame)
            cachedByTeamId[team.id] != null ->
              team.id to cachedByTeamId.getValue(team.id).copy(team = team)
            else -> null
          }
        }.toMap()

      val idleTeams =
        teams.filter { team ->
          if (team.id in cachedFallbackByTeamId) return@filter false
          val eventId = teamToLiveEvent[team.id]?.second?.id
          eventId == null || liveGamesByEventId[eventId] == null
        }

      val idleSemaphore = Semaphore(6)
      val idleInfoByTeamId: Map<String, IdleTeamInfo> =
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
                        espnApi.getTeamDetail(team.sportSlug, team.leagueSlug, team.externalTeamId).team.also {
                          anyNetworkSuccess.set(true)
                        }
                      } catch (ce: CancellationException) {
                        throw ce
                      } catch (_: Exception) {
                        null
                      }
                    val currentSchedule =
                      try {
                        espnApi.getTeamSchedule(
                          team.sportSlug,
                          team.leagueSlug,
                          team.externalTeamId,
                        ).also {
                          anyNetworkSuccess.set(true)
                        }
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
                    val detailStanding =
                      EspnResponseMapper.mapTeamStanding(
                        detail = detail,
                        scoreboardRecord = scoreboardRecord,
                      )
                    val now = clockMillis()
                    val upcomingEvent =
                      EspnResponseMapper.findUpcomingCurrentSeasonEvent(
                        schedule = currentSchedule,
                        detailNextEvents = detail?.nextEvent.orEmpty(),
                        nowMillis = now,
                      )
                    val scheduleStanding =
                      EspnResponseMapper.mapScheduleStanding(
                        schedule = currentSchedule,
                        teamExternalId = team.externalTeamId,
                        includeSeasonSuffix = false,
                      )
                    val currentStanding =
                      scheduleStanding?.takeIf { !EspnResponseMapper.isZeroPlaceholderStanding(it) }
                        ?: detailStanding?.takeIf { !EspnResponseMapper.isZeroPlaceholderStanding(it) }
                    val seasonEnded =
                      EspnResponseMapper.isSeasonEnded(
                        schedule = currentSchedule,
                        upcomingEvent = upcomingEvent,
                      ) ||
                        (currentSchedule != null &&
                          upcomingEvent == null &&
                          currentSchedule.season?.type != 1 &&
                          currentStanding == null)

                    if (seasonEnded) {
                      val lastSeasonRecord =
                        resolveEndedSeasonRecord(
                          currentSchedule = currentSchedule,
                          team = team,
                          nowMillis = now,
                        )
                      team.id to
                        IdleTeamInfo(
                          standingDisplay = lastSeasonRecord ?: currentStanding,
                          nextGame = null,
                          seasonEnded = true,
                        )
                    } else {
                      val nextGame =
                        upcomingEvent?.let { event ->
                          EspnResponseMapper.mapNextGame(
                            teamExternalId = team.externalTeamId,
                            events = listOf(event),
                            nowMillis = now,
                          )
                        }
                      team.id to
                        IdleTeamInfo(
                          standingDisplay = currentStanding,
                          nextGame = nextGame,
                          seasonEnded = false,
                        )
                    }
                  }
                  DataSource.THESPORTSDB -> {
                    val nextEvents =
                      try {
                        theSportsDbApi.getNextEvents(team.externalTeamId).events.orEmpty().also {
                          anyNetworkSuccess.set(true)
                        }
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
                    team.id to IdleTeamInfo(standingDisplay = null, nextGame = nextGame, seasonEnded = false)
                  }
                }
              }
            }
          }
          .awaitAll()
          .toMap()

      if (!anyNetworkSuccess.get()) {
        throw IllegalStateException("Dashboard refresh failed for all requests")
      }

      val liveItems = mutableListOf<TeamDashboardItem>()
      val idleItems = mutableListOf<TeamDashboardItem>()
      val seenEventIds = mutableSetOf<String>()

      for (team in teams) {
        val cachedFallback = cachedFallbackByTeamId[team.id]
        if (cachedFallback != null) {
          val cachedLiveGame = cachedFallback.liveGame
          if (cachedLiveGame != null) {
            if (seenEventIds.add(cachedLiveGame.eventId)) {
              liveItems.add(cachedFallback)
            }
          } else {
            idleItems.add(cachedFallback)
          }
          continue
        }

        val eventPair = teamToLiveEvent[team.id]
        val eventId = eventPair?.second?.id
        val liveGame = if (eventId != null) liveGamesByEventId[eventId] else null

        if (liveGame != null) {
          if (seenEventIds.add(liveGame.eventId)) {
            liveItems.add(TeamDashboardItem(team = team, liveGame = liveGame))
          }
        } else {
          val idleInfo = idleInfoByTeamId[team.id] ?: IdleTeamInfo(null, null, false)
          idleItems.add(
            TeamDashboardItem(
              team = team,
              liveGame = null,
              standingDisplay = idleInfo.standingDisplay,
              nextGame = idleInfo.nextGame,
              seasonEnded = idleInfo.seasonEnded,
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

  private suspend fun resolveEndedSeasonRecord(
    currentSchedule: com.example.data.remote.EspnTeamScheduleResponse?,
    team: FollowedTeam,
    nowMillis: Long,
  ): String? {
    val baseYear =
      currentSchedule?.season?.year
        ?: Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.YEAR)

    // 1. Use the season the default schedule describes (recordSummary or completed events).
    EspnResponseMapper.extractScheduleRecord(
      schedule = currentSchedule,
      teamExternalId = team.externalTeamId,
      expectedSeasonYear = baseYear,
    )?.let { return it }

    // 2. If the default schedule is Postseason/empty, check the current Regular Season.
    val currentRegular =
      fetchScheduleSafely(
        sportSlug = team.sportSlug,
        leagueSlug = team.leagueSlug,
        teamExternalId = team.externalTeamId,
        season = baseYear,
        seasonType = 2,
      )
    EspnResponseMapper.extractScheduleRecord(
      schedule = currentRegular,
      teamExternalId = team.externalTeamId,
      expectedSeasonYear = baseYear,
    )?.let { return it }

    // 3. Previous season Regular Season, then previous season default.
    val prevRegular =
      fetchScheduleSafely(
        sportSlug = team.sportSlug,
        leagueSlug = team.leagueSlug,
        teamExternalId = team.externalTeamId,
        season = baseYear - 1,
        seasonType = 2,
      )
    EspnResponseMapper.extractScheduleRecord(
      schedule = prevRegular,
      teamExternalId = team.externalTeamId,
      expectedSeasonYear = baseYear - 1,
    )?.let { return it }

    val prevDefault =
      fetchScheduleSafely(
        sportSlug = team.sportSlug,
        leagueSlug = team.leagueSlug,
        teamExternalId = team.externalTeamId,
        season = baseYear - 1,
        seasonType = null,
      )
    EspnResponseMapper.extractScheduleRecord(
      schedule = prevDefault,
      teamExternalId = team.externalTeamId,
      expectedSeasonYear = baseYear - 1,
    )?.let { return it }

    // 4. Final fallback (year - 2) in case the local system clock is ahead of the active season.
    val twoYearsBack =
      fetchScheduleSafely(
        sportSlug = team.sportSlug,
        leagueSlug = team.leagueSlug,
        teamExternalId = team.externalTeamId,
        season = baseYear - 2,
        seasonType = 2,
      )
    return EspnResponseMapper.extractScheduleRecord(
      schedule = twoYearsBack,
      teamExternalId = team.externalTeamId,
      expectedSeasonYear = baseYear - 2,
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
