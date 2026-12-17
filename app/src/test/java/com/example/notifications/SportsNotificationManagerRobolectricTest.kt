package com.example.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.BroadcastNetwork
import com.example.domain.model.GameTeam
import com.example.domain.model.KeyPlay
import com.example.domain.model.LiveGame
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SportsNotificationManagerRobolectricTest {

  private lateinit var context: Application
  private lateinit var prefsStore: SharedPreferencesNotificationStore
  private lateinit var snapshotStore: SharedPreferencesScoreSnapshotStore
  private lateinit var manager: SportsNotificationManager

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    prefsStore = SharedPreferencesNotificationStore(context)
    snapshotStore = SharedPreferencesScoreSnapshotStore(context)
    manager =
      SportsNotificationManager(
        context = context,
        preferencesStore = prefsStore,
        scoreChangeDetector = ScoreChangeDetector(snapshotStore),
        bitmapLoader = NotificationBitmapLoader(OkHttpClient()),
      )
  }

  private fun sampleLiveGame(awayScore: Int = 24, homeScore: Int = 17): LiveGame =
    LiveGame(
      eventId = "401671789",
      sportSlug = "football",
      leagueSlug = "nfl",
      awayTeam = GameTeam("8", "Detroit Lions", "Lions", "DET", null, "#0076B6", awayScore, awayScore.toString(), false, awayScore >= homeScore),
      homeTeam = GameTeam("3", "Chicago Bears", "Bears", "CHI", null, "#0B162A", homeScore, homeScore.toString(), true, homeScore > awayScore),
      statusDetail = "8:42 - 3rd",
      clockDisplay = "8:42 - 3rd",
      periodDisplay = "3rd",
      awayWinProbability = 0.74f,
      homeWinProbability = 0.26f,
      broadcasts = listOf(BroadcastNetwork("CBS")),
      gameUrl = "https://www.espn.com/nfl/game/_/gameId/401671789",
      keyPlays = listOf(KeyPlay("p1", "8:55", "3rd", "Gibbs 28 yd rush TOUCHDOWN", true)),
    )

  @Test
  fun `LiveCardBitmapRenderer draws expected non-empty bitmaps`() {
    val bg = LiveCardBitmapRenderer.renderCardBackgroundBitmap(320, 160, 0xFF303633.toInt(), 0xFF0076B6.toInt(), 0xFF0B162A.toInt())
    val div = LiveCardBitmapRenderer.renderDiagonalDividerBitmap(80, 120, 0xFFB9C1BC.toInt())
    val prob = LiveCardBitmapRenderer.renderWinProbabilityBitmap(300, 12, 0.72f, 0xFF0076B6.toInt(), 0xFF0B162A.toInt(), 0xFF303633.toInt())
    val badge = LiveCardBitmapRenderer.renderFallbackBadgeBitmap(96, 0xFF0076B6.toInt(), "DET")
    val nanProb = LiveCardBitmapRenderer.renderWinProbabilityBitmap(300, 12, Float.NaN, 0xFF0076B6.toInt(), 0xFF0B162A.toInt(), 0xFF303633.toInt())

    assertEquals(320, bg.width)
    assertEquals(160, bg.height)
    assertEquals(80, div.width)
    assertEquals(300, prob.width)
    assertEquals(300, nanProb.width)
    assertEquals(96, badge.width)
  }

  @Test
  fun `onDashboardUpdated posts full game card Live Activity and score change alert on score increase`() =
    kotlinx.coroutines.test.runTest {
      val sysNm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val shadowNm = shadowOf(sysNm)

      // First update establishes score baseline & posts full game card Live Activity
      manager.onDashboardUpdated(listOf(sampleLiveGame(awayScore = 17, homeScore = 17)))

      val liveNotifId = LiveActivityActionReceiver.liveNotificationId("401671789")
      val liveNotif = shadowNm.getNotification(liveNotifId)
      assertNotNull(liveNotif)
      assertTrue((liveNotif.flags and Notification.FLAG_ONGOING_EVENT) != 0)
      assertNotNull(liveNotif.contentView)
      assertNotNull(liveNotif.bigContentView)

      // Second update changes score -> posts Score Change Alert too
      manager.onDashboardUpdated(listOf(sampleLiveGame(awayScore = 24, homeScore = 17)))

      val allNotifs = shadowNm.allNotifications
      assertTrue(allNotifs.size >= 2)
      val scoreAlertNotif = allNotifs.first { (it.flags and Notification.FLAG_ONGOING_EVENT) == 0 }
      assertTrue(scoreAlertNotif.extras.getString(Notification.EXTRA_TITLE)?.contains("Lions scores!") == true)
    }

  @Test
  fun `non-finite win probability still posts full card and promoted notifications`() =
    kotlinx.coroutines.test.runTest {
      val sysNm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val shadowNm = shadowOf(sysNm)
      val brokenGame =
        sampleLiveGame().copy(
          awayWinProbability = Float.NaN,
          homeWinProbability = Float.NaN,
        )

      manager.onDashboardUpdated(listOf(brokenGame))
      val liveNotifId = LiveActivityActionReceiver.liveNotificationId("401671789")
      assertNotNull(shadowNm.getNotification(liveNotifId))

      prefsStore.setLiveActivityStyle(LiveActivityStyle.PROMOTED_LIVE_UPDATE)
      manager.onDashboardUpdated(listOf(brokenGame))
      val promoted = shadowNm.getNotification(liveNotifId)
      assertNotNull(promoted)
      assertEquals("DET 24-17", promoted.shortCriticalText)
    }

  @Test
  fun `promoted Live Update style posts ProgressStyle notification on Android 16`() =
    kotlinx.coroutines.test.runTest {
      prefsStore.setLiveActivityStyle(LiveActivityStyle.PROMOTED_LIVE_UPDATE)
      val sysNm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val shadowNm = shadowOf(sysNm)

      manager.onDashboardUpdated(listOf(sampleLiveGame(awayScore = 24, homeScore = 17)))

      val liveNotifId = LiveActivityActionReceiver.liveNotificationId("401671789")
      val liveNotif = shadowNm.getNotification(liveNotifId)
      assertNotNull(liveNotif)
      assertTrue((liveNotif.flags and Notification.FLAG_ONGOING_EVENT) != 0)
      assertNull(liveNotif.bigContentView)
      assertEquals("DET 24-17", liveNotif.shortCriticalText)
    }

  @Test
  fun `LiveActivityActionReceiver unpins event and cancels live notification`() =
    kotlinx.coroutines.test.runTest {
      val sysNm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val shadowNm = shadowOf(sysNm)

      manager.onDashboardUpdated(listOf(sampleLiveGame()))
      val liveNotifId = LiveActivityActionReceiver.liveNotificationId("401671789")
      assertNotNull(shadowNm.getNotification(liveNotifId))

      val receiver = LiveActivityActionReceiver()
      receiver.onReceive(
        context,
        Intent(LiveActivityActionReceiver.ACTION_UNPIN_LIVE_ACTIVITY).apply {
          putExtra(LiveActivityActionReceiver.EXTRA_EVENT_ID, "401671789")
          putExtra(LiveActivityActionReceiver.EXTRA_NOTIFICATION_ID, liveNotifId)
        },
      )

      assertNull(shadowNm.getNotification(liveNotifId))
      assertTrue("401671789" in prefsStore.getSettings().dismissedEventIds)
    }
}
