package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.model.TeamDashboardItem
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

interface DashboardCacheStore {
  fun getDashboardItems(): List<TeamDashboardItem>

  fun saveDashboardItems(items: List<TeamDashboardItem>)
}

object NoOpDashboardCacheStore : DashboardCacheStore {
  override fun getDashboardItems(): List<TeamDashboardItem> = emptyList()

  override fun saveDashboardItems(items: List<TeamDashboardItem>) {}
}

class SharedPreferencesDashboardCacheStore(
  context: Context,
  moshi: Moshi,
) : DashboardCacheStore {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val adapter: JsonAdapter<List<TeamDashboardItem>> =
    moshi.adapter(
      Types.newParameterizedType(List::class.java, TeamDashboardItem::class.java)
    )

  override fun getDashboardItems(): List<TeamDashboardItem> {
    val json = prefs.getString(KEY_DASHBOARD_ITEMS, null) ?: return emptyList()
    return runCatching { adapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
  }

  override fun saveDashboardItems(items: List<TeamDashboardItem>) {
    val sanitized = items.map(::sanitize)
    val json = runCatching { adapter.toJson(sanitized) }.getOrNull() ?: return
    prefs.edit().putString(KEY_DASHBOARD_ITEMS, json).apply()
  }

  // Moshi refuses to encode non-finite floats, so store a safe default for them.
  private fun sanitize(item: TeamDashboardItem): TeamDashboardItem {
    val game = item.liveGame ?: return item
    val awayProbability =
      if (game.awayWinProbability.isFinite()) game.awayWinProbability else 0.5f
    val homeProbability =
      if (game.homeWinProbability.isFinite()) game.homeWinProbability else 0.5f
    return item.copy(
      liveGame =
        game.copy(
          awayWinProbability = awayProbability,
          homeWinProbability = homeProbability,
        )
    )
  }

  private companion object {
    const val PREFS_NAME = "sportsball_dashboard_cache"
    const val KEY_DASHBOARD_ITEMS = "dashboard_items_json"
  }
}
