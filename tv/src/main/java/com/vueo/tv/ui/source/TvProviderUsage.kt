package com.vueo.tv.source

import android.content.Context
import android.content.SharedPreferences

internal class TvProviderUsage(context: Context, profileId: String) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("tv_provider_usage", Context.MODE_PRIVATE)
    private val prefix = "${profileId.length}:$profileId:"

    fun snapshot(): Map<String, Long> = buildMap {
        for ((key, value) in prefs.all) {
            if (key.startsWith(prefix) && value is Long) put(key.removePrefix(prefix), value)
        }
    }

    fun record(provider: String) {
        val key = prefix + provider.trim().lowercase()
        prefs.edit().putLong(key, prefs.getLong(key, 0L) + 1L).apply()
    }
}

internal class TvAllSourceOrder<K : Any>(private val usage: Map<String, Long>) {
    private val order = LinkedHashSet<K>()

    fun <T : Any> rank(items: List<T>, key: (T) -> K, provider: (T) -> String?): List<T> {
        val byKey = items.associateBy(key)
        items.asSequence().filter { key(it) !in order }
            .forEach { order.add(key(it)) }
        return order.mapNotNull(byKey::get)
            .sortedByDescending { usage[provider(it)?.trim()?.lowercase()] ?: 0L }
    }
}
