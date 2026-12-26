package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.SharedPreferencesDashboardCacheStore
import com.example.data.local.SportsBallDatabase
import com.example.data.remote.NetworkModule
import com.example.data.remote.PlayStoreLogoResolver
import com.example.data.repository.SportsRepositoryImpl
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class ScoreSyncWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val prefsStore = SharedPreferencesNotificationStore(applicationContext)
    val settings = prefsStore.getSettings()
    if (!settings.scoreAlertsEnabled && !settings.liveActivityEnabled && settings.pinnedEventIds.isEmpty()) {
      return Result.success()
    }

    val database = SportsBallDatabase.getInstance(applicationContext)
    val okHttpClient = NetworkModule.createOkHttpClient()
    val moshi = NetworkModule.createMoshi()
    val repository =
      SportsRepositoryImpl(
        followedTeamDao = database.followedTeamDao(),
        espnApi = NetworkModule.createEspnApiService(okHttpClient, moshi),
        theSportsDbApi = NetworkModule.createTheSportsDbApiService(okHttpClient, moshi),
        networkLogoResolver = PlayStoreLogoResolver(okHttpClient),
      )

    val followedTeams = repository.followedTeams.first()
    if (followedTeams.isEmpty()) {
      return Result.success()
    }

    val notificationManager =
      SportsNotificationManager(
        context = applicationContext,
        preferencesStore = prefsStore,
        scoreChangeDetector = ScoreChangeDetector(SharedPreferencesScoreSnapshotStore(applicationContext)),
        bitmapLoader = NotificationBitmapLoader(okHttpClient),
      )

    val dashboardCacheStore = SharedPreferencesDashboardCacheStore(applicationContext, moshi)

    return runCatching {
        val cachedItems = dashboardCacheStore.getDashboardItems()
        val dashboard = repository.fetchDashboard(followedTeams, cachedItems)
        val liveGames = dashboard.mapNotNull { it.liveGame }
        notificationManager.onDashboardUpdated(
          liveGames = liveGames,
          trackedTeamIds = followedTeams.map { it.externalTeamId }.toSet(),
        )
        Result.success()
      }
      .getOrElse { Result.retry() }
  }
}

object ScoreSyncScheduler {
  private const val UNIQUE_WORK_NAME = "sportsball_background_score_sync"

  fun syncSchedule(context: Context, shouldSync: Boolean) {
    val workManager = WorkManager.getInstance(context.applicationContext)
    if (!shouldSync) {
      workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
      return
    }

    val constraints =
      Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    val request =
      PeriodicWorkRequestBuilder<ScoreSyncWorker>(15, TimeUnit.MINUTES)
        .setConstraints(constraints)
        .build()

    workManager.enqueueUniquePeriodicWork(
      UNIQUE_WORK_NAME,
      ExistingPeriodicWorkPolicy.KEEP,
      request,
    )
  }
}
