package com.vueo.tv.source

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private const val PrivateSourcesKey = "private_sources"

private fun privateSourcePreferences(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences("vueo_tv_browse", Context.MODE_PRIVATE)

internal fun setTvPrivateSources(context: Context, enabled: Boolean) {
    privateSourcePreferences(context).edit().putBoolean(PrivateSourcesKey, enabled).apply()
}

@Composable
internal fun tvPrivateSourcesEnabled(): Boolean {
    val context = LocalContext.current
    val preferences = remember(context) { privateSourcePreferences(context) }
    val enabled = remember(preferences) {
        mutableStateOf(preferences.getBoolean(PrivateSourcesKey, false))
    }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == null || key == PrivateSourcesKey) {
                enabled.value = prefs.getBoolean(PrivateSourcesKey, false)
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        enabled.value = preferences.getBoolean(PrivateSourcesKey, false)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled.value
}

/** Assign once per list session, independently of filtering or later ranking changes. */
internal class TvPrivateSourceLabels(private val prefix: String = "Server") {
    private val numbers = mutableMapOf<String, Int>()

    fun label(key: String): String =
        "$prefix ${numbers.getOrPut(key) { numbers.size + 1 }}"
}
