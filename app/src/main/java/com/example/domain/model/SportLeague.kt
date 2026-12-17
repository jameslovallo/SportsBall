package com.example.domain.model

enum class DataSource {
  ESPN,
  THESPORTSDB,
}

data class LeagueDefinition(
  val sportDisplayName: String,
  val leagueDisplayName: String,
  val sportSlug: String,
  val leagueSlug: String,
  val priority: Int = 10,
)

object SupportedLeagues {
  val all: List<LeagueDefinition> =
    listOf(
      // American Football
      LeagueDefinition("American Football", "NFL", "football", "nfl", priority = 1),
      LeagueDefinition("American Football", "NCAA Division 1", "football", "college-football", priority = 2),
      LeagueDefinition("American Football", "CFL", "football", "cfl", priority = 5),
      LeagueDefinition("American Football", "UFL", "football", "ufl", priority = 6),

      // Basketball
      LeagueDefinition("Basketball", "NBA", "basketball", "nba", priority = 1),
      LeagueDefinition("Basketball", "WNBA", "basketball", "wnba", priority = 3),
      LeagueDefinition("Basketball", "NCAA Division 1 (Men)", "basketball", "mens-college-basketball", priority = 4),
      LeagueDefinition("Basketball", "NCAA Division 1 (Women)", "basketball", "womens-college-basketball", priority = 5),

      // Baseball
      LeagueDefinition("Baseball", "MLB", "baseball", "mlb", priority = 1),
      LeagueDefinition("Baseball", "NCAA Division 1", "baseball", "college-baseball", priority = 5),

      // Ice Hockey
      LeagueDefinition("Ice Hockey", "NHL", "hockey", "nhl", priority = 1),
      LeagueDefinition("Ice Hockey", "NCAA Division 1", "hockey", "mens-college-hockey", priority = 6),

      // Soccer (Association Football - Worldwide)
      LeagueDefinition("Soccer", "Premier League", "soccer", "eng.1", priority = 1),
      LeagueDefinition("Soccer", "UEFA Champions League", "soccer", "uefa.champions", priority = 2),
      LeagueDefinition("Soccer", "La Liga", "soccer", "esp.1", priority = 2),
      LeagueDefinition("Soccer", "Bundesliga", "soccer", "ger.1", priority = 2),
      LeagueDefinition("Soccer", "Serie A", "soccer", "ita.1", priority = 2),
      LeagueDefinition("Soccer", "Ligue 1", "soccer", "fra.1", priority = 3),
      LeagueDefinition("Soccer", "MLS", "soccer", "usa.1", priority = 3),
      LeagueDefinition("Soccer", "NWSL", "soccer", "usa.nwsl", priority = 4),
      LeagueDefinition("Soccer", "Liga MX", "soccer", "mex.1", priority = 4),
      LeagueDefinition("Soccer", "Brasileirão Série A", "soccer", "bra.1", priority = 5),
      LeagueDefinition("Soccer", "Eredivisie", "soccer", "ned.1", priority = 5),
      LeagueDefinition("Soccer", "Primeira Liga", "soccer", "por.1", priority = 5),
      LeagueDefinition("Soccer", "Scottish Premiership", "soccer", "sco.1", priority = 6),
      LeagueDefinition("Soccer", "Saudi Pro League", "soccer", "ksa.1", priority = 6),
      LeagueDefinition("Soccer", "J1 League", "soccer", "jpn.1", priority = 6),
      LeagueDefinition("Soccer", "A-League Men", "soccer", "aus.1", priority = 7),

      // Australian Rules Football
      LeagueDefinition("Australian Football", "AFL", "australian-football", "afl", priority = 4),

      // Rugby
      LeagueDefinition("Rugby", "Premiership Rugby", "rugby", "267979", priority = 6),
      LeagueDefinition("Rugby", "Super Rugby", "rugby", "242041", priority = 6),

      // Lacrosse
      LeagueDefinition("Lacrosse", "PLL", "lacrosse", "pll", priority = 7),
    )

  fun findBySlugs(sportSlug: String, leagueSlug: String): LeagueDefinition? =
    all.firstOrNull { it.sportSlug == sportSlug && it.leagueSlug == leagueSlug }

  fun watchEventNoun(sportSlug: String): EventNoun =
    when (sportSlug.trim().lowercase()) {
      "soccer",
      "rugby",
      "tennis",
      "cricket",
      "australian-football",
      "badminton",
      "volleyball",
      "table-tennis",
      "golf" -> EventNoun.MATCH
      "racing", "motorsport", "f1", "nascar", "indycar" -> EventNoun.RACE
      "mma", "ufc", "boxing" -> EventNoun.FIGHT
      else -> EventNoun.GAME
    }
}

enum class EventNoun {
  GAME,
  MATCH,
  RACE,
  FIGHT,
}
