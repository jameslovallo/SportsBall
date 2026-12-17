package com.example.notifications

import com.example.domain.model.GameTeam
import com.example.domain.model.KeyPlay
import com.example.domain.model.LiveGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreChangeDetectorTest {

  private class InMemorySnapshotStore : ScoreSnapshotStore {
    val map = mutableMapOf<String, ScoreSnapshot>()

    override fun getSnapshot(eventId: String): ScoreSnapshot? = map[eventId]

    override fun saveSnapshot(snapshot: ScoreSnapshot) {
      map[snapshot.eventId] = snapshot
    }

    override fun pruneExcept(activeEventIds: Set<String>) {
      map.keys.retainAll(activeEventIds)
    }
  }

  private fun sampleGame(
    eventId: String = "401671789",
    awayScore: Int = 17,
    homeScore: Int = 17,
    status: String = "10:00 - 3rd",
    scoringPlay: String? = null,
  ): LiveGame =
    LiveGame(
      eventId = eventId,
      sportSlug = "football",
      leagueSlug = "nfl",
      awayTeam = GameTeam("8", "Detroit Lions", "Lions", "DET", null, "#0076B6", awayScore, awayScore.toString(), false, awayScore > homeScore),
      homeTeam = GameTeam("3", "Chicago Bears", "Bears", "CHI", null, "#0B162A", homeScore, homeScore.toString(), true, homeScore > awayScore),
      statusDetail = status,
      clockDisplay = status,
      periodDisplay = "3rd",
      awayWinProbability = 0.65f,
      homeWinProbability = 0.35f,
      broadcasts = emptyList(),
      gameUrl = null,
      keyPlays =
        if (scoringPlay != null) {
          listOf(KeyPlay("p1", "8:42", "3rd", scoringPlay, isScoringPlay = true))
        } else {
          emptyList()
        },
    )

  @Test
  fun `initial observation saves baseline without emitting alert`() {
    val store = InMemorySnapshotStore()
    val detector = ScoreChangeDetector(store)

    val alerts = detector.evaluate(listOf(sampleGame(awayScore = 17, homeScore = 17)))

    assertTrue(alerts.isEmpty())
    assertEquals(ScoreSnapshot("401671789", 17, 17, "10:00 - 3rd"), store.getSnapshot("401671789"))
  }

  @Test
  fun `away score increase emits alert with scoring team and scoring play text`() {
    val store = InMemorySnapshotStore()
    val detector = ScoreChangeDetector(store)

    detector.evaluate(listOf(sampleGame(awayScore = 17, homeScore = 17)))
    val alerts =
      detector.evaluate(
        listOf(
          sampleGame(
            awayScore = 24,
            homeScore = 17,
            status = "8:42 - 3rd",
            scoringPlay = "Gibbs 28 yd rush TOUCHDOWN",
          )
        )
      )

    assertEquals(1, alerts.size)
    val alert = alerts.single()
    assertEquals("DET", alert.scoringTeam?.abbreviation)
    assertEquals(17, alert.previousAwayScore)
    assertEquals(24, alert.game.awayTeam.score)
    assertEquals("Gibbs 28 yd rush TOUCHDOWN", alert.scoringPlayText)
  }

  @Test
  fun `unchanged score with clock change does not emit duplicate alert`() {
    val store = InMemorySnapshotStore()
    val detector = ScoreChangeDetector(store)

    detector.evaluate(listOf(sampleGame(awayScore = 17, homeScore = 17, status = "10:00 - 3rd")))
    val alerts =
      detector.evaluate(listOf(sampleGame(awayScore = 17, homeScore = 17, status = "8:15 - 3rd")))

    assertTrue(alerts.isEmpty())
    assertEquals("8:15 - 3rd", store.getSnapshot("401671789")?.statusDetail)
  }

  @Test
  fun `finished games are pruned from snapshot store`() {
    val store = InMemorySnapshotStore()
    val detector = ScoreChangeDetector(store)

    detector.evaluate(listOf(sampleGame(eventId = "g1"), sampleGame(eventId = "g2")))
    detector.evaluate(listOf(sampleGame(eventId = "g2")))

    assertNull(store.getSnapshot("g1"))
    assertEquals("g2", store.getSnapshot("g2")?.eventId)
  }
}
