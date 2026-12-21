package com.example.data.remote

import com.example.domain.model.BroadcastNetwork
import com.example.domain.model.DataSource
import com.example.domain.model.GameTeam
import com.example.domain.model.KeyPlay
import com.example.domain.model.LeagueDefinition
import com.example.domain.model.LiveGame
import com.example.domain.model.NextGameInfo
import com.example.domain.model.TeamSearchResult
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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

    val awayScore = parseScoreInt(awayDto.score) ?: 0
    val homeScore = parseScoreInt(homeDto.score) ?: 0

    val awayLeading = awayScore > homeScore
    val homeLeading = homeScore > awayScore

    val awayTeam = mapGameTeam(awayDto, isHome = false, score = awayScore, isLeading = awayLeading)
    val homeTeam = mapGameTeam(homeDto, isHome = true, score = homeScore, isLeading = homeLeading)

    val statusType = competition.status?.type
    val clockRaw = competition.status?.displayClock?.trim().orEmpty()
    val period = competition.status?.period ?: 0
    val shortDetail = statusType?.shortDetail?.trim().orEmpty()
    val clockDisplay =
      formatGameClock(
        sportSlug = sportSlug,
        leagueSlug = leagueSlug,
        clockRaw = clockRaw,
        period = period,
        shortDetail = shortDetail,
        statusDescription = statusType?.description,
      )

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

    val keyPlays = extractKeyPlays(summary, teamColorLookup, sportSlug, leagueSlug)

    return LiveGame(
      eventId = eventId,
      sportSlug = sportSlug,
      leagueSlug = leagueSlug,
      awayTeam = awayTeam,
      homeTeam = homeTeam,
      statusDetail = statusType?.detail ?: clockDisplay,
      clockDisplay = clockDisplay,
      periodDisplay =
        if (period > 0) {
          formatPeriodLabel(sportSlug, leagueSlug, period, statusText = shortDetail)
        } else {
          ""
        },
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
    val logo = selectTeamLogo(teamDto)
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
    val latestWp = summary?.winprobability?.lastOrNull {
      it.homeWinPercentage?.isFinite() == true
    }
    if (latestWp != null) {
      val home = latestWp.homeWinPercentage!!.toFloat().coerceIn(0.01f, 0.99f)
      val tieRaw = latestWp.tiePercentage?.takeIf { it.isFinite() } ?: 0.0
      val tie = tieRaw.toFloat().coerceIn(0f, 0.5f)
      val adjustedHome = (home + tie * 0.5f).coerceIn(0.02f, 0.98f)
      return (1f - adjustedHome) to adjustedHome
    }

    val predictorHome =
      summary?.predictor?.homeTeam?.gameProjection?.toFloatOrNull()?.takeIf { it.isFinite() }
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
    fun add(rawName: String?, market: String?) {
      val clean = rawName?.trim().orEmpty()
      if (clean.isBlank()) return
      val translated =
        BroadcastServiceCatalog.translateToStreamingApp(
          BroadcastNetwork(name = clean, market = market)
        )
      val key = translated.name.trim().lowercase()
      if (!result.containsKey(key)) {
        result[key] = translated
      }
    }
    val allBroadcasts = competition.broadcasts.orEmpty() + summaryCompetition?.broadcasts.orEmpty()
    for (b in allBroadcasts) {
      if (b.type?.shortName.equals("Radio", ignoreCase = true)) continue
      b.names.orEmpty().forEach { name -> add(name, b.market) }
      add(b.media?.shortName, b.market)
    }
    val allGeo = competition.geoBroadcasts.orEmpty() + summaryCompetition?.geoBroadcasts.orEmpty()
    for (geo in allGeo) {
      add(geo.media?.shortName, geo.type?.shortName)
    }
    return result.values.toList()
  }

  fun extractKeyPlays(
    summary: EspnGameSummaryResponse?,
    teamColorLookup: Map<String, String>,
    sportSlug: String,
    leagueSlug: String,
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
          periodDisplay =
            formatPeriodLabel(
              sportSlug = sportSlug,
              leagueSlug = leagueSlug,
              period = event.period?.number,
              rawPeriodText = event.period?.displayValue,
            ),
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
          formatPeriodLabel(
            sportSlug = sportSlug,
            leagueSlug = leagueSlug,
            period = play.period?.number,
            rawPeriodText = play.period?.displayValue,
          )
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

  fun formatGameClock(
    sportSlug: String,
    leagueSlug: String,
    clockRaw: String,
    period: Int,
    shortDetail: String,
    statusDescription: String?,
  ): String {
    val status = shortDetail.trim().ifBlank { statusDescription?.trim().orEmpty() }
    if (isNonClockStatus(status)) return status

    val periodLabel =
      if (period > 0) {
        formatPeriodLabel(sportSlug, leagueSlug, period, statusText = status)
      } else {
        ""
      }
    return when {
      periodLabel.isNotBlank() && clockRaw.isNotBlank() -> "$periodLabel • $clockRaw"
      periodLabel.isNotBlank() -> periodLabel
      clockRaw.isNotBlank() -> clockRaw
      status.isNotBlank() -> status
      else -> "LIVE"
    }
  }

  fun formatPeriodLabel(
    sportSlug: String,
    leagueSlug: String,
    period: Int?,
    rawPeriodText: String? = null,
    statusText: String? = null,
  ): String {
    if (period == null || period <= 0) {
      return rawPeriodText?.trim().orEmpty()
    }

    val sport = sportSlug.trim().lowercase()
    val league = leagueSlug.trim().lowercase()
    return when (sport) {
      "baseball" -> formatInningLabel(period, statusText ?: rawPeriodText)
      "football", "australian-football", "lacrosse" ->
        formatOvertimePeriod(period, regulationPeriods = 4, prefix = "Q")
      "basketball" ->
        if (league.contains("college")) {
          formatOvertimePeriod(period, regulationPeriods = 2, prefix = "H")
        } else {
          formatOvertimePeriod(period, regulationPeriods = 4, prefix = "Q")
        }
      "hockey" -> formatOvertimePeriod(period, regulationPeriods = 3, prefix = "P")
      "soccer" ->
        when {
          period <= 2 -> "H$period"
          period == 3 -> "ET1"
          period == 4 -> "ET2"
          else -> "PEN"
        }
      "rugby" -> formatOvertimePeriod(period, regulationPeriods = 2, prefix = "H")
      else -> formatOvertimePeriod(period, regulationPeriods = 4, prefix = "P")
    }
  }

  private fun formatOvertimePeriod(
    period: Int,
    regulationPeriods: Int,
    prefix: String,
  ): String {
    if (period <= regulationPeriods) return "$prefix$period"
    val overtime = period - regulationPeriods
    return if (overtime == 1) "OT" else "${overtime}OT"
  }

  private fun formatInningLabel(inning: Int, statusText: String?): String {
    val status = statusText?.trim().orEmpty()
    val lower = status.lowercase()
    val hasHalfInning =
      lower.contains("top") ||
        lower.contains("bot") ||
        lower.contains("mid") ||
        lower.contains("end")
    return if (hasHalfInning) status else "Inn $inning"
  }

  private fun isNonClockStatus(status: String): Boolean {
    val lower = status.lowercase()
    return lower.contains("delay") ||
      lower.contains("postponed") ||
      lower.contains("suspended") ||
      lower.contains("canceled") ||
      lower.contains("cancelled")
  }

  private fun extractGameUrl(links: List<EspnLinkDto>?): String? {
    val valid = links.orEmpty().filter { !it.href.isNullOrBlank() }
    return valid.firstOrNull { link ->
      link.rel.orEmpty().any { it.equals("summary", ignoreCase = true) || it.equals("gamecast", ignoreCase = true) }
    }?.href ?: valid.firstOrNull()?.href
  }

  fun mapTeamStanding(
    detail: EspnTeamDetailDto?,
    scoreboardRecord: String? = null,
  ): String? {
    val standing = detail?.standingSummary?.trim()?.takeIf { it.isNotBlank() }
    val items = detail?.record?.items.orEmpty()
    val totalItem = items.firstOrNull { it.type.equals("total", ignoreCase = true) }
    val record =
      totalItem?.let { recordSummaryFromItem(it) }
        ?: items.firstNotNullOfOrNull { recordSummaryFromItem(it) }
        ?: scoreboardRecord?.trim()?.takeIf { it.isNotBlank() }

    return formatStandingAndRecord(standing, record)
  }

  private fun recordSummaryFromItem(item: EspnRecordItemDto): String? {
    item.summary?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
    val stats = item.stats.orEmpty()
    val wins = statInt(stats, "wins") ?: return null
    val losses = statInt(stats, "losses") ?: return null
    val ties = statInt(stats, "ties") ?: 0
    return if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
  }

  private fun statInt(stats: List<EspnRecordStatDto>, name: String): Int? {
    val raw = stats.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value?.trim() ?: return null
    if (raw.isBlank()) return null
    return raw.toIntOrNull() ?: raw.toDoubleOrNull()?.toInt()
  }

  fun mapScheduleStanding(
    schedule: EspnTeamScheduleResponse?,
    teamExternalId: String,
    includeSeasonSuffix: Boolean = false,
  ): String? {
    if (schedule == null) return null
    val standing = schedule.team?.standingSummary?.trim()?.takeIf { it.isNotBlank() }
    val events = schedule.events.orEmpty()
    val hasCompletedGames =
      events.any { event ->
        val statusType = event.competitions?.firstOrNull()?.status?.type
        statusType?.completed == true || statusType?.state.equals("post", ignoreCase = true)
      }
    val computedRecord = computeRecordFromEvents(teamExternalId, events)
    val teamRecord = schedule.team?.recordSummary?.trim()?.takeIf { it.isNotBlank() }
    val requestedDifferentSeason =
      schedule.requestedSeason?.year != null &&
        schedule.season?.year != null &&
        schedule.requestedSeason.year != schedule.season.year
    val rawRecord =
      if (requestedDifferentSeason) {
        computedRecord ?: teamRecord
      } else {
        teamRecord ?: computedRecord
      }

    val hasRealRecord = rawRecord != null && !isZeroRecord(rawRecord)
    val usableRecord = if (!hasCompletedGames && !hasRealRecord) null else rawRecord

    val usableStanding =
      if (!hasCompletedGames && !hasRealRecord) {
        null
      } else {
        standing
      }

    val formatted = formatStandingAndRecord(usableStanding, usableRecord) ?: return null
    if (!includeSeasonSuffix) return formatted

    val seasonLabel =
      schedule.requestedSeason?.displayName?.trim()?.takeIf { it.isNotBlank() }
        ?: schedule.requestedSeason?.year?.toString()
        ?: schedule.season?.displayName?.trim()?.takeIf { it.isNotBlank() }
        ?: schedule.season?.year?.toString()
    return if (seasonLabel != null && !formatted.contains(seasonLabel)) {
      "$formatted ($seasonLabel)"
    } else {
      formatted
    }
  }

  fun extractScheduleRecord(
    schedule: EspnTeamScheduleResponse?,
    teamExternalId: String,
    expectedSeasonYear: Int? = null,
  ): String? {
    if (schedule == null) return null
    val events = schedule.events.orEmpty()
    val computedRecord = computeRecordFromEvents(teamExternalId, events)
    val responseSeasonYear = schedule.season?.year
    val recordIsForExpectedSeason =
      expectedSeasonYear == null ||
        responseSeasonYear == null ||
        responseSeasonYear == expectedSeasonYear
    val teamRecord =
      schedule.team?.recordSummary?.trim()?.takeIf { it.isNotBlank() }?.takeIf {
        recordIsForExpectedSeason && !isZeroRecord(it)
      }
    return teamRecord ?: computedRecord
  }

  fun findUpcomingCurrentSeasonEvent(
    schedule: EspnTeamScheduleResponse?,
    detailNextEvents: List<EspnEventDto>,
    nowMillis: Long = System.currentTimeMillis(),
  ): EspnEventDto? {
    val season = schedule?.season
    if (season?.type == 4) return null
    val seasonYear = season?.year
    val candidates = schedule?.events.orEmpty() + detailNextEvents
    return candidates
      .filter { event ->
        val eventSeasonYear = event.season?.year
        (eventSeasonYear == null || seasonYear == null || eventSeasonYear == seasonYear) &&
          isUpcomingEvent(event, nowMillis)
      }
      .minByOrNull { event -> parseEventDateMillis(event) ?: Long.MAX_VALUE }
  }

  fun isSeasonEnded(
    schedule: EspnTeamScheduleResponse?,
    upcomingEvent: EspnEventDto?,
  ): Boolean {
    val seasonType = schedule?.season?.type
    if (seasonType == 4) return true
    if (upcomingEvent != null) return false
    if (seasonType == 3) return true
    val seasonYear = schedule?.season?.year
    return schedule?.events.orEmpty().any { event ->
      val eventSeasonYear = event.season?.year
      val matchesSeason = eventSeasonYear == null || seasonYear == null || eventSeasonYear == seasonYear
      if (!matchesSeason) return@any false
      val statusType = event.competitions?.firstOrNull()?.status?.type
      statusType?.completed == true || statusType?.state.equals("post", ignoreCase = true)
    }
  }

  private fun isUpcomingEvent(event: EspnEventDto, nowMillis: Long): Boolean {
    val statusType = event.competitions?.firstOrNull()?.status?.type
    val state = statusType?.state
    if (state != null && !state.equals("pre", ignoreCase = true)) return false
    val dateMillis = parseEventDateMillis(event) ?: return true
    return dateMillis >= nowMillis
  }

  private fun parseEventDateMillis(event: EspnEventDto): Long? {
    val raw =
      event.competitions?.firstOrNull()?.date?.trim()?.takeIf { it.isNotBlank() }
        ?: event.date?.trim()?.takeIf { it.isNotBlank() }
        ?: return null
    return parseIsoDate(raw)?.first?.time
  }

  private fun selectTeamLogo(teamDto: EspnTeamDto?): String? {
    val logos = teamDto?.logos.orEmpty()
    val defaultLogo =
      logos.firstOrNull { logo ->
        !logo.href.isNullOrBlank() && logo.rel?.any { it.equals("default", ignoreCase = true) } == true
      }
    return defaultLogo?.href
      ?: logos.firstOrNull { !it.href.isNullOrBlank() }?.href
      ?: teamDto?.logo
  }

  fun isZeroPlaceholderStanding(standingDisplay: String?): Boolean {
    if (standingDisplay.isNullOrBlank()) return false
    val tokens = standingDisplay.split("•").map { it.trim() }
    return tokens.any { isZeroRecord(it) }
  }

  private fun isZeroRecord(record: String?): Boolean {
    val clean = record?.trim()?.takeIf { it.isNotBlank() } ?: return false
    val match = Regex("""^(\d+)-(\d+)(?:-(\d+))?$""").find(clean) ?: return false
    return match.groupValues.drop(1).filter { it.isNotEmpty() }.all { it == "0" }
  }

  private fun formatStandingAndRecord(standing: String?, record: String?): String? =
    when {
      standing != null && record != null && !standing.contains(record) -> "$standing • $record"
      standing != null -> standing
      record != null -> record
      else -> null
    }

  fun computeRecordFromEvents(
    teamExternalId: String,
    events: List<EspnEventDto>,
  ): String? {
    var wins = 0
    var losses = 0
    var ties = 0

    for (event in events) {
      val competition = event.competitions?.firstOrNull() ?: continue
      val statusType = competition.status?.type
      val isCompleted =
        statusType?.completed == true || statusType?.state.equals("post", ignoreCase = true)
      if (!isCompleted) continue

      val competitors = competition.competitors.orEmpty()
      val mine =
        competitors.firstOrNull { it.id == teamExternalId || it.team?.id == teamExternalId }
          ?: continue
      val opponent =
        competitors.firstOrNull {
          it !== mine && it.id != teamExternalId && it.team?.id != teamExternalId
        }

      when {
        mine.winner == true -> wins++
        opponent?.winner == true -> losses++
        else -> {
          val myScore = parseScoreInt(mine.score)
          val oppScore = parseScoreInt(opponent?.score)
          if (myScore != null && oppScore != null) {
            when {
              myScore > oppScore -> wins++
              myScore < oppScore -> losses++
              else -> ties++
            }
          }
        }
      }
    }

    val total = wins + losses + ties
    if (total == 0) return null
    return if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
  }

  private fun parseScoreInt(raw: String?): Int? {
    val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return clean.toIntOrNull() ?: clean.toDoubleOrNull()?.toInt()
  }

  fun extractScoreboardRecord(
    teamExternalId: String,
    events: List<EspnEventDto>,
  ): String? {
    for (event in events) {
      val competitors = event.competitions?.firstOrNull()?.competitors.orEmpty()
      val matching =
        competitors.firstOrNull { it.id == teamExternalId || it.team?.id == teamExternalId }
      val summary =
        matching?.records.orEmpty()
          .firstOrNull { it.type.equals("total", ignoreCase = true) }
          ?.summary?.trim()?.takeIf { it.isNotBlank() }
          ?: matching?.records.orEmpty().firstOrNull()?.summary?.trim()?.takeIf { it.isNotBlank() }
      if (summary != null) return summary
    }
    return null
  }

  fun mapNextGame(
    teamExternalId: String,
    events: List<EspnEventDto>,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): NextGameInfo? {
    val upcoming =
      events.firstOrNull { event ->
        val state = event.competitions?.firstOrNull()?.status?.type?.state
        state == null || state.equals("pre", ignoreCase = true)
      } ?: return null

    val competition = upcoming.competitions?.firstOrNull()
    val competitors = competition?.competitors.orEmpty()
    val myCompetitor =
      competitors.firstOrNull { it.id == teamExternalId || it.team?.id == teamExternalId }
    val opponent =
      competitors.firstOrNull {
        it !== myCompetitor && it.id != teamExternalId && it.team?.id != teamExternalId
      }

    val isHome = myCompetitor?.homeAway.equals("home", ignoreCase = true)
    val oppName =
      opponent?.team?.shortDisplayName?.takeIf { it.isNotBlank() }
        ?: opponent?.team?.displayName?.takeIf { it.isNotBlank() }
        ?: opponent?.team?.abbreviation?.takeIf { it.isNotBlank() }

    val matchupDisplay =
      when {
        oppName != null && myCompetitor != null -> if (isHome) "vs $oppName" else "@ $oppName"
        oppName != null -> "vs $oppName"
        !upcoming.shortName.isNullOrBlank() -> upcoming.shortName.trim()
        !upcoming.name.isNullOrBlank() -> upcoming.name.trim()
        else -> return null
      }

    val dateTimeDisplay =
      formatGameDateTime(
        isoDate = competition?.date ?: upcoming.date,
        fallbackDetail =
          competition?.status?.type?.shortDetail ?: competition?.status?.type?.detail,
        nowMillis = nowMillis,
        timeZone = timeZone,
      )

    val broadcasts = competition?.let { extractBroadcasts(it, null) }.orEmpty()
    val watchDisplay =
      broadcasts
        .map { it.name.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(", ")
        .takeIf { it.isNotBlank() }

    return NextGameInfo(
      matchupDisplay = matchupDisplay,
      dateTimeDisplay = dateTimeDisplay,
      opponentLogoUrl = selectTeamLogo(opponent?.team),
      opponentName =
        opponent?.team?.displayName?.takeIf { it.isNotBlank() }
          ?: opponent?.team?.shortDisplayName?.takeIf { it.isNotBlank() },
      watchDisplay = watchDisplay,
    )
  }

  fun mapTheSportsDbNextGame(
    teamName: String,
    events: List<TheSportsDbEventDto>,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): NextGameInfo? {
    val next = events.firstOrNull() ?: return null
    val home = next.strHomeTeam?.trim().orEmpty()
    val away = next.strAwayTeam?.trim().orEmpty()
    val normalizedSelf = teamName.trim().lowercase()

    val matchup =
      when {
        home.isNotBlank() && away.isNotBlank() -> {
          if (home.lowercase().contains(normalizedSelf) || normalizedSelf.contains(home.lowercase())) {
            "vs $away"
          } else if (away.lowercase().contains(normalizedSelf) || normalizedSelf.contains(away.lowercase())) {
            "@ $home"
          } else {
            next.strEvent?.trim()?.takeIf { it.isNotBlank() } ?: "$away @ $home"
          }
        }
        !next.strEvent.isNullOrBlank() -> next.strEvent.trim()
        else -> return null
      }

    val rawTimestamp =
      next.strTimestamp?.trim()?.takeIf { it.isNotBlank() }
        ?: listOfNotNull(
            next.dateEvent?.trim()?.takeIf { it.isNotBlank() },
            next.strTime?.trim()?.takeIf { it.isNotBlank() },
          )
          .joinToString(" ")
          .takeIf { it.isNotBlank() }

    val dateTimeDisplay =
      formatGameDateTime(
        isoDate = rawTimestamp,
        fallbackDetail = next.dateEvent,
        nowMillis = nowMillis,
        timeZone = timeZone,
      )

    return NextGameInfo(
      matchupDisplay = matchup,
      dateTimeDisplay = dateTimeDisplay,
    )
  }

  fun formatGameDateTime(
    isoDate: String?,
    fallbackDetail: String?,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.getDefault(),
  ): String {
    val raw = isoDate?.trim()
    if (!raw.isNullOrBlank()) {
      val parsed = parseIsoDate(raw)
      if (parsed != null) {
        val (date, hasTime) = parsed
        val nowCal = Calendar.getInstance(timeZone, locale).apply { timeInMillis = nowMillis }
        val gameCal = Calendar.getInstance(timeZone, locale).apply { time = date }
        val tomorrowCal =
          (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

        val dayLabel =
          when {
            isSameDay(gameCal, nowCal) -> "Today"
            isSameDay(gameCal, tomorrowCal) -> "Tomorrow"
            else ->
              SimpleDateFormat("EEE, MMM d", locale)
                .apply { this.timeZone = timeZone }
                .format(date)
          }
        if (!hasTime) return dayLabel

        val timeLabel =
          SimpleDateFormat("h:mm a", locale)
            .apply { this.timeZone = timeZone }
            .format(date)
        return "$dayLabel • $timeLabel"
      }
    }
    return fallbackDetail?.trim()?.takeIf { it.isNotBlank() } ?: "TBD"
  }

  private fun parseIsoDate(raw: String): Pair<Date, Boolean>? {
    val utc = TimeZone.getTimeZone("UTC")
    val patterns =
      listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" to true,
        "yyyy-MM-dd'T'HH:mm:ss'Z'" to true,
        "yyyy-MM-dd'T'HH:mm'Z'" to true,
        "yyyy-MM-dd'T'HH:mm:ssZ" to true,
        "yyyy-MM-dd'T'HH:mm:ssXXX" to true,
        "yyyy-MM-dd'T'HH:mm:ss" to true,
        "yyyy-MM-dd HH:mm:ss" to true,
        "yyyy-MM-dd" to false,
      )
    val normalized =
      if (raw.endsWith("+00:00")) raw.removeSuffix("+00:00") + "Z" else raw
    for ((pattern, hasTime) in patterns) {
      val parsed =
        runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
              isLenient = false
              if (pattern.endsWith("'Z'") || pattern.endsWith("ss") || !hasTime) {
                timeZone = utc
              }
            }.parse(normalized)
          }
          .getOrNull()
      if (parsed != null) return parsed to hasTime
    }
    return null
  }

  private fun isSameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
      a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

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
