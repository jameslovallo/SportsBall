package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.SharedPreferencesDashboardCacheStore
import com.example.data.local.SportsBallDatabase
import com.example.data.remote.NetworkModule
import com.example.data.remote.PlayStoreLogoResolver
import com.example.data.repository.SportsRepositoryImpl
import com.example.notifications.NotificationBitmapLoader
import com.example.notifications.ScoreChangeDetector
import com.example.notifications.SharedPreferencesNotificationStore
import com.example.notifications.SharedPreferencesScoreSnapshotStore
import com.example.notifications.SportsNotificationManager
import com.example.ui.SharedPreferencesSportOrderStore
import com.example.ui.SportsBallRoute
import com.example.ui.SportsBallViewModel
import com.example.ui.theme.SportsBallTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val database = SportsBallDatabase.getInstance(applicationContext)
    val okHttpClient = NetworkModule.createOkHttpClient()
    // Keep team and network logos in memory and on disk so all cards reuse them.
    Coil.setImageLoader(
      ImageLoader.Builder(applicationContext)
        .respectCacheHeaders(false)
        .memoryCache {
          MemoryCache.Builder(applicationContext).maxSizePercent(0.25).build()
        }
        .diskCache {
          DiskCache.Builder()
            .directory(applicationContext.cacheDir.resolve("image_cache"))
            .maxSizePercent(0.05)
            .build()
        }
        .build()
    )
    val moshi = NetworkModule.createMoshi()
    val dashboardCacheStore = SharedPreferencesDashboardCacheStore(applicationContext, moshi)
    val sportOrderStore = SharedPreferencesSportOrderStore(applicationContext)
    val repository =
      SportsRepositoryImpl(
        followedTeamDao = database.followedTeamDao(),
        espnApi = NetworkModule.createEspnApiService(okHttpClient, moshi),
        theSportsDbApi = NetworkModule.createTheSportsDbApiService(okHttpClient, moshi),
        networkLogoResolver = PlayStoreLogoResolver(okHttpClient),
      )
    val notificationManager =
      SportsNotificationManager(
        context = applicationContext,
        preferencesStore = SharedPreferencesNotificationStore(applicationContext),
        scoreChangeDetector =
          ScoreChangeDetector(SharedPreferencesScoreSnapshotStore(applicationContext)),
        bitmapLoader = NotificationBitmapLoader(okHttpClient),
      )

    setContent {
      SportsBallTheme {
        val viewModel: SportsBallViewModel =
          viewModel(
            factory =
              SportsBallViewModel.Factory(
                repository = repository,
                notificationCoordinator = notificationManager,
                sportOrderStore = sportOrderStore,
                dashboardCacheStore = dashboardCacheStore,
              )
          )
        SportsBallRoute(viewModel = viewModel)
      }
    }
  }
}
