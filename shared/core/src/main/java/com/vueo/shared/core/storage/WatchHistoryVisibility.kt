package com.vueo.shared.core.storage

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

object WatchHistoryVisibility {
    private const val KEY = "hide_history"

    private fun preferences(context: Context) =
        context.getSharedPreferences("watch_history_visibility", Context.MODE_PRIVATE)

    fun isHidden(context: Context): Boolean = preferences(context).getBoolean(KEY, false)

    fun setHidden(context: Context, hidden: Boolean) {
        preferences(context).edit().putBoolean(KEY, hidden).apply()
    }

    fun observe(context: Context) = callbackFlow {
        val preferences = preferences(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY || key == null) trySend(preferences.getBoolean(KEY, false))
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(preferences.getBoolean(KEY, false))
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}
