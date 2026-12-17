package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object LiveActivityActionBus {
  private val _unpinnedEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val unpinnedEvents: SharedFlow<String> = _unpinnedEvents.asSharedFlow()

  fun notifyUnpinned(eventId: String) {
    _unpinnedEvents.tryEmit(eventId)
  }
}

class LiveActivityActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    if (action != ACTION_UNPIN_LIVE_ACTIVITY && action != ACTION_DISMISS_LIVE_ACTIVITY) {
      return
    }
    val eventId = intent.getStringExtra(EXTRA_EVENT_ID) ?: return
    val prefs = SharedPreferencesNotificationStore(context)
    prefs.unpinOrDismissEvent(eventId)

    val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, liveNotificationId(eventId))
    NotificationManagerCompat.from(context).cancel(notificationId)
    LiveActivityActionBus.notifyUnpinned(eventId)
  }

  companion object {
    const val ACTION_UNPIN_LIVE_ACTIVITY = "com.example.notifications.ACTION_UNPIN_LIVE_ACTIVITY"
    const val ACTION_DISMISS_LIVE_ACTIVITY = "com.example.notifications.ACTION_DISMISS_LIVE_ACTIVITY"
    const val EXTRA_EVENT_ID = "extra_event_id"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    fun liveNotificationId(eventId: String): Int =
      20_000 + (eventId.hashCode() and 0x0FFF_FFFF)
  }
}
