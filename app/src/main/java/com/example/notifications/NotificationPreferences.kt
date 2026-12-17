package com.example.notifications

import android.content.Context
import android.content.SharedPreferences

enum class LiveActivityStyle {
  FULL_GAME_CARD,
  PROMOTED_LIVE_UPDATE,
}

data class NotificationSettingsState(
  val scoreAlertsEnabled: Boolean = true,
  val liveActivityEnabled: Boolean = true,
  val liveActivityStyle: LiveActivityStyle = LiveActivityStyle.FULL_GAME_CARD,
  val pinnedEventIds: Set<String> = emptySet(),
  val dismissedEventIds: Set<String> = emptySet(),
)

interface NotificationPreferencesStore {
  fun getSettings(): NotificationSettingsState

  fun setScoreAlertsEnabled(enabled: Boolean)

  fun setLiveActivityEnabled(enabled: Boolean)

  fun setLiveActivityStyle(style: LiveActivityStyle)

  fun pinEvent(eventId: String)

  fun unpinOrDismissEvent(eventId: String)

  fun clearDismissedIfNotLive(activeLiveEventIds: Set<String>)
}

class SharedPreferencesNotificationStore(
  context: Context,
) : NotificationPreferencesStore {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun getSettings(): NotificationSettingsState {
    val styleName = prefs.getString(KEY_LIVE_STYLE, LiveActivityStyle.FULL_GAME_CARD.name)
    val style =
      LiveActivityStyle.entries.firstOrNull { it.name == styleName }
        ?: LiveActivityStyle.FULL_GAME_CARD
    return NotificationSettingsState(
      scoreAlertsEnabled = prefs.getBoolean(KEY_SCORE_ALERTS, true),
      liveActivityEnabled = prefs.getBoolean(KEY_LIVE_ACTIVITY, true),
      liveActivityStyle = style,
      pinnedEventIds = prefs.getStringSet(KEY_PINNED_IDS, emptySet())?.toSet().orEmpty(),
      dismissedEventIds = prefs.getStringSet(KEY_DISMISSED_IDS, emptySet())?.toSet().orEmpty(),
    )
  }

  override fun setScoreAlertsEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SCORE_ALERTS, enabled).apply()
  }

  override fun setLiveActivityEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_LIVE_ACTIVITY, enabled).apply()
  }

  override fun setLiveActivityStyle(style: LiveActivityStyle) {
    prefs.edit().putString(KEY_LIVE_STYLE, style.name).apply()
  }

  override fun pinEvent(eventId: String) {
    val pinned = (prefs.getStringSet(KEY_PINNED_IDS, emptySet()) ?: emptySet()).toMutableSet()
    val dismissed = (prefs.getStringSet(KEY_DISMISSED_IDS, emptySet()) ?: emptySet()).toMutableSet()
    pinned.add(eventId)
    dismissed.remove(eventId)
    prefs.edit()
      .putStringSet(KEY_PINNED_IDS, pinned)
      .putStringSet(KEY_DISMISSED_IDS, dismissed)
      .apply()
  }

  override fun unpinOrDismissEvent(eventId: String) {
    val pinned = (prefs.getStringSet(KEY_PINNED_IDS, emptySet()) ?: emptySet()).toMutableSet()
    val dismissed = (prefs.getStringSet(KEY_DISMISSED_IDS, emptySet()) ?: emptySet()).toMutableSet()
    pinned.remove(eventId)
    dismissed.add(eventId)
    prefs.edit()
      .putStringSet(KEY_PINNED_IDS, pinned)
      .putStringSet(KEY_DISMISSED_IDS, dismissed)
      .apply()
  }

  override fun clearDismissedIfNotLive(activeLiveEventIds: Set<String>) {
    val pinned = (prefs.getStringSet(KEY_PINNED_IDS, emptySet()) ?: emptySet())
      .filter { it in activeLiveEventIds }
      .toSet()
    val dismissed = (prefs.getStringSet(KEY_DISMISSED_IDS, emptySet()) ?: emptySet())
      .filter { it in activeLiveEventIds }
      .toSet()
    prefs.edit()
      .putStringSet(KEY_PINNED_IDS, pinned)
      .putStringSet(KEY_DISMISSED_IDS, dismissed)
      .apply()
  }

  private companion object {
    const val PREFS_NAME = "sportsball_notification_prefs"
    const val KEY_SCORE_ALERTS = "score_alerts_enabled"
    const val KEY_LIVE_ACTIVITY = "live_activity_enabled"
    const val KEY_LIVE_STYLE = "live_activity_style"
    const val KEY_PINNED_IDS = "pinned_live_event_ids"
    const val KEY_DISMISSED_IDS = "dismissed_live_event_ids"
  }
}
