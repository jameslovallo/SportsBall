package com.example.ui

import android.content.Context
import android.content.SharedPreferences

interface SportOrderStore {
  fun getSportOrder(): List<String>

  fun saveSportOrder(order: List<String>)
}

object NoOpSportOrderStore : SportOrderStore {
  override fun getSportOrder(): List<String> = emptyList()

  override fun saveSportOrder(order: List<String>) {}
}

class SharedPreferencesSportOrderStore(
  context: Context,
) : SportOrderStore {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun getSportOrder(): List<String> =
    prefs
      .getString(KEY_SPORT_ORDER, null)
      ?.split(SEPARATOR)
      ?.filter { it.isNotBlank() }
      .orEmpty()

  override fun saveSportOrder(order: List<String>) {
    prefs.edit().putString(KEY_SPORT_ORDER, order.joinToString(SEPARATOR)).apply()
  }

  private companion object {
    const val PREFS_NAME = "sportsball_dashboard_prefs"
    const val KEY_SPORT_ORDER = "sport_order"
    const val SEPARATOR = "\u001F"
  }
}
