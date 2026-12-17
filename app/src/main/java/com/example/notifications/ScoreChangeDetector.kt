package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.model.GameTeam
import com.example.domain.model.LiveGame

data class ScoreSnapshot(
  val eventId: String,
  val awayScore: Int,
  val homeScore: Int,
  val statusDetail: String,
)

data class ScoreChangeAlert(
  val game: LiveGame,
  val scoringTeam: GameTeam?,
  val previousAwayScore: Int,
  val previousHomeScore: Int,
  val scoringPlayText: String?,
)

interface ScoreSnapshotStore {
  fun getSnapshot(eventId: String): ScoreSnapshot?

  fun saveSnapshot(snapshot: ScoreSnapshot)

  fun pruneExcept(activeEventIds: Set<String>)
}

class SharedPreferencesScoreSnapshotStore(
  context: Context,
) : ScoreSnapshotStore {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun getSnapshot(eventId: String): ScoreSnapshot? {
    val raw = prefs.getString(KEY_PREFIX + eventId, null) ?: return null
    val parts = raw.split("|", limit = 3)
    if (parts.size < 2) return null
    val away = parts[0].toIntOrNull() ?: return null
    val home = parts[1].toIntOrNull() ?: return null
    val status = parts.getOrNull(2).orEmpty()
    return ScoreSnapshot(
      eventId = eventId,
      awayScore = away,
      homeScore = home,
      statusDetail = status,
    )
  }

  override fun saveSnapshot(snapshot: ScoreSnapshot) {
    val encoded = "${snapshot.awayScore}|${snapshot.homeScore}|${snapshot.statusDetail}"
    prefs.edit().putString(KEY_PREFIX + snapshot.eventId, encoded).apply()
  }

  override fun pruneExcept(activeEventIds: Set<String>) {
    val editor = prefs.edit()
    var modified = false
    prefs.all.keys.forEach { key ->
      if (key.startsWith(KEY_PREFIX)) {
        val eventId = key.removePrefix(KEY_PREFIX)
        if (eventId !in activeEventIds) {
          editor.remove(key)
          modified = true
        }
      }
    }
    if (modified) {
      editor.apply()
    }
  }

  private companion object {
    const val PREFS_NAME = "sportsball_score_snapshots"
    const val KEY_PREFIX = "score_"
  }
}

class ScoreChangeDetector(
  private val snapshotStore: ScoreSnapshotStore,
) {

  fun evaluate(liveGames: List<LiveGame>): List<ScoreChangeAlert> {
    val activeEventIds = liveGames.map { it.eventId }.toSet()
    snapshotStore.pruneExcept(activeEventIds)

    val alerts = mutableListOf<ScoreChangeAlert>()
    liveGames.distinctBy { it.eventId }.forEach { game ->
      val previous = snapshotStore.getSnapshot(game.eventId)
      val current =
        ScoreSnapshot(
          eventId = game.eventId,
          awayScore = game.awayTeam.score,
          homeScore = game.homeTeam.score,
          statusDetail = game.statusDetail,
        )

      if (previous == null) {
        snapshotStore.saveSnapshot(current)
        return@forEach
      }

      val awayChanged = game.awayTeam.score != previous.awayScore
      val homeChanged = game.homeTeam.score != previous.homeScore
      if (awayChanged || homeChanged) {
        val awayDelta = game.awayTeam.score - previous.awayScore
        val homeDelta = game.homeTeam.score - previous.homeScore
        val scoringTeam =
          when {
            awayDelta > 0 && homeDelta <= 0 -> game.awayTeam
            homeDelta > 0 && awayDelta <= 0 -> game.homeTeam
            awayDelta > homeDelta -> game.awayTeam
            homeDelta > awayDelta -> game.homeTeam
            else -> null
          }
        val playText = game.keyPlays.firstOrNull { it.isScoringPlay }?.text
        alerts +=
          ScoreChangeAlert(
            game = game,
            scoringTeam = scoringTeam,
            previousAwayScore = previous.awayScore,
            previousHomeScore = previous.homeScore,
            scoringPlayText = playText,
          )
        snapshotStore.saveSnapshot(current)
      } else if (game.statusDetail != previous.statusDetail) {
        snapshotStore.saveSnapshot(current)
      }
    }
    return alerts
  }
}
