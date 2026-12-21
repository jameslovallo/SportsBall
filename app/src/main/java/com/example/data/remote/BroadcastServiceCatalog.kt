package com.example.data.remote

import com.example.domain.model.BroadcastNetwork

data class BroadcastServiceInfo(
  val playStorePackageId: String?,
  val domain: String,
  val watchUrl: String,
)

object BroadcastServiceCatalog {
  private val exactMatches: Map<String, BroadcastServiceInfo> =
    mapOf(
      "espn" to BroadcastServiceInfo("com.espn.score_center", "espn.com", "https://www.espn.com/watch/"),
      "espn2" to BroadcastServiceInfo("com.espn.score_center", "espn.com", "https://www.espn.com/watch/"),
      "espnu" to BroadcastServiceInfo("com.espn.score_center", "espn.com", "https://www.espn.com/watch/"),
      "espn+" to BroadcastServiceInfo("com.espn.score_center", "plus.espn.com", "https://plus.espn.com/"),
      "espn news" to BroadcastServiceInfo("com.espn.score_center", "espn.com", "https://www.espn.com/watch/"),
      "espnews" to BroadcastServiceInfo("com.espn.score_center", "espn.com", "https://www.espn.com/watch/"),
      "espn deportes" to BroadcastServiceInfo("com.espn.score_center", "espndeportes.espn.com", "https://www.espn.com/watch/"),
      "sec network" to BroadcastServiceInfo("com.espn.score_center", "espn.com", "https://www.espn.com/watch/"),
      "acc network" to BroadcastServiceInfo("com.espn.score_center", "espn.com", "https://www.espn.com/watch/"),
      "paramount+" to BroadcastServiceInfo("com.cbs.app", "paramountplus.com", "https://www.paramountplus.com/"),
      "cbs" to BroadcastServiceInfo("com.cbs.app", "cbssports.com", "https://www.cbssports.com/live/"),
      "cbs sports network" to BroadcastServiceInfo("com.handmark.sportcaster", "cbssports.com", "https://www.cbssports.com/cbs-sports-network/"),
      "cbssn" to BroadcastServiceInfo("com.handmark.sportcaster", "cbssports.com", "https://www.cbssports.com/cbs-sports-network/"),
      "peacock" to BroadcastServiceInfo("com.peacocktv.peacockandroid", "peacocktv.com", "https://www.peacocktv.com/sports"),
      "nbc" to BroadcastServiceInfo("com.nbcuni.nbc.android", "nbcsports.com", "https://www.nbcsports.com/live"),
      "nbc sports" to BroadcastServiceInfo("com.nbcuni.nbc.android", "nbcsports.com", "https://www.nbcsports.com/live"),
      "usa network" to BroadcastServiceInfo("com.nbcuni.nbc.android", "usanetwork.com", "https://www.usanetwork.com/live"),
      "fox" to BroadcastServiceInfo("com.foxsports.android", "foxsports.com", "https://www.foxsports.com/live"),
      "fox sports" to BroadcastServiceInfo("com.foxsports.android", "foxsports.com", "https://www.foxsports.com/live"),
      "fs1" to BroadcastServiceInfo("com.foxsports.android", "foxsports.com", "https://www.foxsports.com/live"),
      "fs2" to BroadcastServiceInfo("com.foxsports.android", "foxsports.com", "https://www.foxsports.com/live"),
      "btn" to BroadcastServiceInfo("com.foxsports.android", "btn.com", "https://www.foxsports.com/live"),
      "big ten network" to BroadcastServiceInfo("com.foxsports.android", "btn.com", "https://www.foxsports.com/live"),
      "abc" to BroadcastServiceInfo("com.disney.datg.videoplatforms.android.abc", "abc.com", "https://abc.com/watch-live"),
      "prime video" to BroadcastServiceInfo("com.amazon.avod.thirdpartyclient", "amazon.com", "https://app.primevideo.com/"),
      "amazon prime video" to BroadcastServiceInfo("com.amazon.avod.thirdpartyclient", "amazon.com", "https://app.primevideo.com/"),
      "max" to BroadcastServiceInfo("com.wbd.stream", "max.com", "https://play.max.com/sports"),
      "tnt" to BroadcastServiceInfo("com.turner.tnt.android.networkapp", "tntdrama.com", "https://www.tntdrama.com/watchtnt"),
      "tbs" to BroadcastServiceInfo("com.turner.tbs.android.networkapp", "tbs.com", "https://www.tbs.com/watchtbs"),
      "trutv" to BroadcastServiceInfo("com.wbd.stream", "trutv.com", "https://www.trutv.com/watchtrutv"),
      "apple tv" to BroadcastServiceInfo("com.apple.atve.sony.appletv", "tv.apple.com", "https://tv.apple.com/sports"),
      "apple tv+" to BroadcastServiceInfo("com.apple.atve.sony.appletv", "tv.apple.com", "https://tv.apple.com/sports"),
      "mls season pass" to BroadcastServiceInfo("com.apple.atve.sony.appletv", "tv.apple.com", "https://tv.apple.com/sports"),
      "netflix" to BroadcastServiceInfo("com.netflix.mediaclient", "netflix.com", "https://www.netflix.com/"),
      "hulu" to BroadcastServiceInfo("com.hulu.plus", "hulu.com", "https://www.hulu.com/live-tv"),
      "youtube tv" to BroadcastServiceInfo("com.google.android.apps.youtube.unplugged", "tv.youtube.com", "https://tv.youtube.com/"),
      "fubo" to BroadcastServiceInfo("com.fubo.android", "fubo.tv", "https://www.fubo.tv/"),
      "fubotv" to BroadcastServiceInfo("com.fubo.android", "fubo.tv", "https://www.fubo.tv/"),
      "dazn" to BroadcastServiceInfo("com.dazn", "dazn.com", "https://www.dazn.com/"),
      "nfl network" to BroadcastServiceInfo("com.gotv.nflgamecenter.us.lite", "nfl.com", "https://www.nfl.com/network/watch/"),
      "nfl+" to BroadcastServiceInfo("com.gotv.nflgamecenter.us.lite", "nfl.com", "https://www.nfl.com/plus/"),
      "nba tv" to BroadcastServiceInfo("com.nbaimd.gametime.nba2011", "nba.com", "https://www.nba.com/watch/"),
      "nba league pass" to BroadcastServiceInfo("com.nbaimd.gametime.nba2011", "nba.com", "https://www.nba.com/leaguepass"),
      "mlb.tv" to BroadcastServiceInfo("com.mlb.android", "mlb.com", "https://www.mlb.com/tv"),
      "mlb network" to BroadcastServiceInfo("com.mlb.android", "mlb.com", "https://www.mlb.com/network"),
      "nhl network" to BroadcastServiceInfo("com.nhl.gc1112.free", "nhl.com", "https://www.nhl.com/info/nhl-network"),
      "tudn" to BroadcastServiceInfo("com.univision.tudn", "tudn.com", "https://www.tudn.com/"),
      "vix" to BroadcastServiceInfo("com.univision.prendetv", "vix.com", "https://www.vix.com/"),
      "telemundo" to BroadcastServiceInfo("com.telemundo.awe", "telemundo.com", "https://www.telemundo.com/"),
      "sky sports" to BroadcastServiceInfo("com.bskyb.skygo", "skysports.com", "https://www.skysports.com/watch"),
      "tnt sports" to BroadcastServiceInfo("com.bt.btsport", "tntsports.co.uk", "https://www.tntsports.co.uk/"),
      "tsn" to BroadcastServiceInfo("ca.tsn.mobile", "tsn.ca", "https://www.tsn.ca/live"),
      "sportsnet" to BroadcastServiceInfo("ca.sportsnet.app", "sportsnet.ca", "https://www.sportsnetplus.ca/"),
    )

  // Broadcast networks map to the streaming app that carries their live content, so
  // where-to-watch shows streaming apps (NBC -> Peacock, CBS -> Paramount+).
  private val streamingTranslations: Map<String, String> =
    mapOf(
      "nbc" to "peacock",
      "nbc sports" to "peacock",
      "usa network" to "peacock",
      "cbs" to "paramount+",
      "cbs sports network" to "paramount+",
      "cbssn" to "paramount+",
      "fox" to "fox sports",
      "fs1" to "fox sports",
      "fs2" to "fox sports",
      "btn" to "fox sports",
      "big ten network" to "fox sports",
      "abc" to "hulu",
      "tnt" to "max",
      "tbs" to "max",
      "trutv" to "max",
    )

  private val streamingDisplayNames: Map<String, String> =
    mapOf(
      "peacock" to "Peacock",
      "paramount+" to "Paramount+",
      "fox sports" to "FOX Sports",
      "hulu" to "Hulu",
      "max" to "Max",
    )

  fun find(networkName: String): BroadcastServiceInfo? {
    val normalized = networkName.trim().lowercase()
    exactMatches[normalized]?.let { return it }
    return exactMatches.entries
      .firstOrNull { (key, _) -> normalized.contains(key) || key.contains(normalized) }
      ?.value
  }

  /**
   * Replaces a broadcast network with the streaming app that carries it. Names that are
   * already streaming apps, or have no known streaming home, are returned unchanged.
   */
  fun translateToStreamingApp(network: BroadcastNetwork): BroadcastNetwork {
    val normalized = network.name.trim().lowercase()
    val canonicalKey = streamingTranslations[normalized] ?: return network
    val info = exactMatches[canonicalKey] ?: return network
    val displayName = streamingDisplayNames[canonicalKey] ?: return network
    return network.copy(
      name = displayName,
      playStorePackageId = info.playStorePackageId,
      serviceUrl = info.watchUrl,
    )
  }

  fun fallbackDomain(networkName: String): String {
    val slug = networkName.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
    return if (slug.isNotBlank()) "$slug.com" else "espn.com"
  }
}
