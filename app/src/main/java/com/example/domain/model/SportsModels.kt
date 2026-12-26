package com.example.domain.model

data class FollowedTeam(
  val id: String,
  val source: DataSource,
  val externalTeamId: String,
  val sportSlug: String,
  val leagueSlug: String,
  val sportDisplayName: String,
  val leagueDisplayName: String,
  val name: String,
  val shortName: String,
  val abbreviation: String,
  val primaryColorHex: String?,
  val alternateColorHex: String?,
  val logoUrl: String?,
  val addedAtMillis: Long = 0L,
)

data class TeamSearchResult(
  val id: String,
  val source: DataSource,
  val externalTeamId: String,
  val sportSlug: String,
  val leagueSlug: String,
  val sportDisplayName: String,
  val leagueDisplayName: String,
  val name: String,
  val shortName: String,
  val abbreviation: String,
  val primaryColorHex: String?,
  val alternateColorHex: String?,
  val logoUrl: String?,
  val isFollowed: Boolean = false,
)

data class SearchLeagueGroup(
  val leagueName: String,
  val leagueSlug: String,
  val teams: List<TeamSearchResult>,
)

data class SearchCategoryGroup(
  val sportName: String,
  val leagues: List<SearchLeagueGroup>,
)

data class GameTeam(
  val id: String,
  val name: String,
  val shortName: String,
  val abbreviation: String,
  val logoUrl: String?,
  val primaryColorHex: String?,
  val score: Int,
  val scoreDisplay: String,
  val isHome: Boolean,
  val isLeading: Boolean,
)

data class BroadcastNetwork(
  val name: String,
  val market: String? = null,
  val logoUrl: String? = null,
  val playStorePackageId: String? = null,
  val serviceUrl: String? = null,
)

data class KeyPlay(
  val id: String,
  val clockDisplay: String,
  val periodDisplay: String,
  val text: String,
  val isScoringPlay: Boolean,
  val teamId: String? = null,
  val teamColorHex: String? = null,
  val scoreSummary: String? = null,
)

data class LiveGame(
  val eventId: String,
  val sportSlug: String,
  val leagueSlug: String,
  val awayTeam: GameTeam,
  val homeTeam: GameTeam,
  val statusDetail: String,
  val clockDisplay: String,
  val periodDisplay: String,
  val awayWinProbability: Float,
  val homeWinProbability: Float,
  val broadcasts: List<BroadcastNetwork>,
  val gameUrl: String?,
  val keyPlays: List<KeyPlay>,
) {
  /** Puts the followed team on the left side of the game card and swaps win probabilities to match. */
  fun withFollowedTeamFirst(teamId: String): LiveGame = withTrackedTeamsFirst(setOf(teamId))

  /**
   * Puts the tracked team on the left side and swaps win probabilities to match. If both teams are
   * tracked, the team that comes first alphabetically goes on the left.
   */
  fun withTrackedTeamsFirst(trackedTeamIds: Set<String>): LiveGame {
    val awayTracked = awayTeam.id in trackedTeamIds
    val homeTracked = homeTeam.id in trackedTeamIds
    val putHomeFirst =
      when {
        homeTracked && !awayTracked -> true
        awayTracked && homeTracked -> homeTeam.name.lowercase() < awayTeam.name.lowercase()
        else -> false
      }
    if (!putHomeFirst) return this
    return copy(
      awayTeam = homeTeam,
      homeTeam = awayTeam,
      awayWinProbability = homeWinProbability,
      homeWinProbability = awayWinProbability,
    )
  }
}

data class NextGameInfo(
  val matchupDisplay: String,
  val dateTimeDisplay: String,
  val opponentLogoUrl: String? = null,
  val opponentName: String? = null,
  val watchDisplay: String? = null,
)

data class TeamDashboardItem(
  val team: FollowedTeam,
  val liveGame: LiveGame? = null,
  val standingDisplay: String? = null,
  val nextGame: NextGameInfo? = null,
  val seasonEnded: Boolean = false,
) {
  val isLive: Boolean
    get() = liveGame != null
}
