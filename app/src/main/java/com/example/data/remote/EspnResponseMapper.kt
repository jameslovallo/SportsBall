package com.example.data.remote

import com.example.domain.model.BroadcastNetwork
import com.example.domain.model.DataSource
import com.example.domain.model.GameTeam
import com.example.domain.model.KeyPlay
import com.example.domain.model.LeagueDefinition
import com.example.domain.model.LiveGame
import com.example.domain.model.TeamSearchResult
import kotlin.math.abs

object EspnResponseMapper {

  fun mapTeamsResponse(
    response: EspnTeamsResponse,
    league: LeagueDefinition,
    followedTeamIds: Set<String>,
  ): List<TeamSearchResult> {
    val teams =
      response.sports
        ?.flatMap { it.leagues.orEmpty() }
        ?.flatMap { it.teams.orEmpty() }
        ?.mapNotNull { it.team }
        .orEmpty()

    return teams.mapNotNull { dto ->
      val externalId = dto.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
      val displayName = dto.displayName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
      val compositeId = buildCompositeId(DataSource.ESPN, league.sportSlug, league.leagueSlug, externalId)
      val logoUrl = dto.logos?.firstOrNull { !it.href.isNullOrBlank() }?.href ?: dto.logo
      TeamSearchResult(
        id = compositeId,
        source = DataSource.ESPN,
        externalTeamId = externalId,
        sportSlug = league.sportSlug,
        leagueSlug = league.leagueSlug,
        sportDisplayName = league.sportDisplayName,
        leagueDisplayName = league.leagueDisplayName,
        name = displayName,
        shortName = dto.shortDisplayName?.takeIf { it.isNotBlank() } ?: displayName,
        abbreviation = dto.abbreviation?.takeIf { it.isNotBlank() } ?: displayName.take(3).uppercase(),
        primaryColorHex = normalizeHex(dto.color),
        alternateColorHex = normalizeHex(dto.alternateColor),
        logoUrl = logoUrl,
        isFollowed = compositeId in followedTeamIds,
      )
    }
  }

  fun mapTheSportsDbTeams(
    response: TheSportsDbSearchTeamsResponse,
    followedTeamIds: Set<String>,
  ): List<TeamSearchResult> {
    return response.teams.orEmpty().mapNotNull { dto ->
      val externalId = dto.idTeam?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
      val name = dto.strTeam?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
      val sport = dto.strSport?.takeIf { it.isNotBlank() } ?: "Other"
      val league = dto.strLeague?.takeIf { it.isNotBlank() } ?: "International"
      val sportSlug = sport.lowercase().replace(" ", "-")
      val leagueSlug = (dto.idLeague?.takeIf { it.isNotBlank() } ?: league.lowercase().replace(" ", "-"))
      val compositeId = buildCompositeId(DataSource.THESPORTSDB, sportSlug, leagueSlug, externalId)
      TeamSearchResult(
        id = compositeId,
        source = DataSource.THESPORTSDB,
        externalTeamId = externalId,
        sportSlug = sportSlug,
        leagueSlug = leagueSlug,
        sportDisplayName = normalizeSportName(sport),
        leagueDisplayName = league,
        name = name,
        shortName = dto.strTeamShort?.takeIf { it.isNotBlank() } ?: name,
        abbreviation =
          dto.strTeamShort?.takeIf { it.isNotBlank() }?.take(4)?.uppercase()
            ?: name.take(3).uppercase(),
        primaryColorHex = normalizeHex(dto.strColour1),
        alternateColorHex = normalizeHex(dto.strColour2),
        logoUrl = dto.strBadge?.takeIf { it.isNotBlank() } ?: dto.strLogo,
        isFollowed = compositeId in followedTeamIds,
      )
    }
  }

  fun isLiveEvent(event: EspnEventDto): Boolean {
    val state = event.competitions?.firstOrNull()?.status?.type?.state
    return state.equals("in", ignoreCase = true)
  }

  fun mapLiveGame(
    event: EspnEventDto,
    sportSlug: String,
    leagueSlug: String,
    summary: EspnGameSummaryResponse?,
  ): LiveGame? {
    val eventId = event.id?.takeIf { it.isNotBlank() } ?: return null
    val competition = event.competitions?.firstOrNull() ?: return null
    if (!isLiveEvent(event)) return null

    val competitors = competition.competitors.orEmpty()
    if (competitors.size < 2) return null

    val awayDto = competitors.firstOrNull { it.homeAway.equals("away", ignoreCase = true) } ?: competitors[0]
    val homeDto = competitors.firstOrNull { it.homeAway.equals("home", ignoreCase = true) } ?: competitors[1]

    val awayScore = awayDto.score?.trim()?.toIntOrNull() ?: 0
    val homeScore = homeDto.score?.trim()?.toIntOrNull() ?: 0

    val awayLeading = awayScore > homeScore
    val homeLeading = homeScore > awayScore

    val awayTeam = mapGameTeam(awayDto, isHome = false, score = awayScore, isLeading = awayLeading)
    val homeTeam = mapGameTeam(homeDto, isHome = true, score = homeScore, isLeading = homeLeading)

    val statusType = competition.status?.type
    val clockRaw = competition.status?.displayClock?.trim().orEmpty()
    val period = competition.status?.period ?: 0
    val shortDetail = statusType?.shortDetail?.trim().orEmpty()
    val clockDisplay =
      when {
        shortDetail.isNotBlank() -> shortDetail
        clockRaw.isNotBlank() && period > 0 -> "P$period • $clockRaw"
        clockRaw.isNotBlank() -> clockRaw
        else -> statusType?.description ?: "LIVE"
      }

    val (awayProb, homeProb) = computeWinProbabilities(summary, awayScore, homeScore)

    val summaryCompetition = summary?.header?.competitions?.firstOrNull()
    val broadcasts = extractBroadcasts(competition, summaryCompetition)

    val gameUrl =
      extractGameUrl(summary?.header?.links) ?: extractGameUrl(event.links)

    val teamColorLookup =
      buildMap {
        awayTeam.primaryColorHex?.let { put(awayTeam.id, it) }
        homeTeam.primaryColorHex?.let { put(homeTeam.id, it) }
      }

    val keyPlays = extractKeyPlays(summary, teamColorLookup)

    return LiveGame(
      eventId = eventId,
      sportSlug = sportSlug,
      leagueSlug = leagueSlug,
      awayTeam = awayTeam,
      homeTeam = homeTeam,
      statusDetail = statusType?.detail ?: clockDisplay,
      clockDisplay = clockDisplay,
      periodDisplay = if (period > 0) "Period $period" else "",
      awayWinProbability = awayProb,
      homeWinProbability = homeProb,
      broadcasts = broadcasts,
      gameUrl = gameUrl,
      keyPlays = keyPlays,
    )
  }

  private fun mapGameTeam(
    dto: EspnCompetitorDto,
    isHome: Boolean,
    score: Int,
    isLeading: Boolean,
  ): GameTeam {
    val teamDto = dto.team
    val id = dto.id ?: teamDto?.id ?: if (isHome) "home" else "away"
    val name = teamDto?.displayName ?: teamDto?.shortDisplayName ?: "Team"
    val shortName = teamDto?.shortDisplayName ?: name
    val abbr = teamDto?.abbreviation ?: shortName.take(3).uppercase()
    val logo = teamDto?.logos?.firstOrNull { !it.href.isNullOrBlank() }?.href ?: teamDto?.logo
    return GameTeam(
      id = id,
      name = name,
      shortName = shortName,
      abbreviation = abbr,
      logoUrl = logo,
      primaryColorHex = normalizeHex(teamDto?.color),
      score = score,
      scoreDisplay = dto.score?.takeIf { it.isNotBlank() } ?: score.toString(),
      isHome = isHome,
      isLeading = isLeading,
    )
  }

  fun computeWinProbabilities(
    summary: EspnGameSummaryResponse?,
    awayScore: Int,
    homeScore: Int,
  ): Pair<Float, Float> {
    val latestWp = summary?.winprobability?.lastOrNull { it.homeWinPercentage != null }
    if (latestWp != null) {
      val home = latestWp.homeWinPercentage!!.toFloat().coerceIn(0.01f, 0.99f)
      val tie = (latestWp.tiePercentage ?: 0.0).toFloat().coerceIn(0f, 0.5f)
      val adjustedHome = (home + tie * 0.5f).coerceIn(0.02f, 0.98f)
      return (1f - adjustedHome) to adjustedHome
    }

    val predictorHome = summary?.predictor?.homeTeam?.gameProjection?.toFloatOrNull()
    if (predictorHome != null) {
      val home = (predictorHome / 100f).coerceIn(0.02f, 0.98f)
      return (1f - home) to home
    }

    val diff = homeScore - awayScore
    if (diff == 0) return 0.5f to 0.5f
    val shift = (abs(diff).coerceAtMost(21) / 21f) * 0.35f
    val home = if (diff > 0) (0.5f + shift) else (0.5f - shift)
    return (1f - home) to home
  }

  fun extractBroadcasts(
    competition: EspnCompetitionDto,
    summaryCompetition: EspnCompetitionDto?,
  ): List<BroadcastNetwork> {
    val result = linkedMapOf<String, BroadcastNetwork>()
    val allBroadcasts = competition.broadcasts.orEmpty() + summaryCompetition?.broadcasts.orEmpty()
    for (b in allBroadcasts) {
      for (name in b.names.orEmpty()) {
        val clean = name.trim()
        if (clean.isNotBlank() && !result.containsKey(clean.lowercase())) {
          result[clean.lowercase()] = BroadcastNetwork(name = clean, market = b.market)
        }
      }
    }
    val allGeo = competition.geoBroadcasts.orEmpty() + summaryCompetition?.geoBroadcasts.orEmpty()
    for (geo in allGeo) {
      val clean = geo.media?.shortName?.trim().orEmpty()
      if (clean.isNotBlank() && !result.containsKey(clean.lowercase())) {
        result[clean.lowercase()] = BroadcastNetwork(name = clean, market = geo.type?.shortName)
      }
    }
    return result.values.toList()
  }

  fun extractKeyPlays(
    summary: EspnGameSummaryResponse?,
    teamColorLookup: Map<String, String>,
  ): List<KeyPlay> {
    if (summary == null) return emptyList()

    val soccerEvents =
      summary.keyEvents.orEmpty().mapIndexedNotNull { idx, event ->
        val text = event.text?.trim().orEmpty()
        if (text.isBlank()) return@mapIndexedNotNull null
        val teamId = event.team?.id
        KeyPlay(
          id = event.id ?: "soccer-$idx",
          clockDisplay = event.clock?.displayValue ?: "",
          periodDisplay = event.period?.displayValue ?: "",
          text = text,
          isScoringPlay = event.scoringPlay == true,
          teamId = teamId,
          teamColorHex = teamId?.let { teamColorLookup[it] },
        )
      }
    if (soccerEvents.isNotEmpty()) {
      return soccerEvents.reversed().take(12)
    }

    val drivePlays =
      summary.drives?.let { drives ->
        val previous = drives.previous.orEmpty().flatMap { it.plays.orEmpty() }
        val current = drives.current?.plays.orEmpty()
        previous + current
      }.orEmpty()

    val rawPlays = if (drivePlays.isNotEmpty()) drivePlays else summary.plays.orEmpty()

    return rawPlays
      .mapIndexedNotNull { idx, play ->
        val text = play.text?.trim().orEmpty()
        if (text.isBlank()) return@mapIndexedNotNull null
        val teamId = play.team?.id
        val periodText =
          play.period?.displayValue?.takeIf { it.isNotBlank() }
            ?: play.period?.number?.let { "P$it" }
            ?: ""
        val scoreSummary =
          if (play.scoringPlay == true && play.awayScore != null && play.homeScore != null) {
            "${play.awayScore} - ${play.homeScore}"
          } else {
            null
          }
        KeyPlay(
          id = play.id ?: "play-$idx",
          clockDisplay = play.clock?.displayValue ?: "",
          periodDisplay = periodText,
          text = text,
          isScoringPlay = play.scoringPlay == true,
          teamId = teamId,
          teamColorHex = teamId?.let { teamColorLookup[it] },
          scoreSummary = scoreSummary,
        )
      }
      .reversed()
      .take(15)
  }

  private fun extractGameUrl(links: List<EspnLinkDto>?): String? {
    val valid = links.orEmpty().filter { !it.href.isNullOrBlank() }
    return valid.firstOrNull { link ->
      link.rel.orEmpty().any { it.equals("summary", ignoreCase = true) || it.equals("gamecast", ignoreCase = true) }
    }?.href ?: valid.firstOrNull()?.href
  }

  fun buildCompositeId(
    source: DataSource,
    sportSlug: String,
    leagueSlug: String,
    externalId: String,
  ): String = "${source.name.lowercase()}:${sportSlug}:${leagueSlug}:${externalId}"

  fun normalizeHex(raw: String?): String? {
    val cleaned = raw?.trim()?.removePrefix("#") ?: return null
    if (cleaned.length != 6 && cleaned.length != 8) return null
    if (!cleaned.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    return "#${cleaned.uppercase()}"
  }

  private fun normalizeSportName(raw: String): String =
    when (raw.trim().lowercase()) {
      "american football" -> "American Football"
      "soccer", "football" -> "Soccer"
      "ice hockey" -> "Ice Hockey"
      else -> raw.trim()
    }
}
