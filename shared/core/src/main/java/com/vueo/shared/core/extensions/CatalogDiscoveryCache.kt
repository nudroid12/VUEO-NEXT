package com.vueo.shared.core.extensions

import com.vueo.shared.core.search.SearchPolicy
import android.content.Context
import com.vueo.shared.core.media.CatalogRow
import com.vueo.shared.core.media.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object CatalogDiscoveryCache {
    private const val HOME_TTL_MS =
        10 * 60_000L

    private const val DISK_HOME_MAX_AGE_MS =
        48 * 60 * 60_000L

    private const val SEARCH_TTL_MS =
        5 * 60_000L

    private const val MAX_SEARCH_ENTRIES =
        20

    private const val MAX_DISK_ROWS =
        64

    private const val MAX_DISK_ITEMS_PER_ROW =
        50

    private const val PREFS_NAME =
        "vueo_catalog_cache"

    // v2 invalidates the old cache that could only contain the first 10 rows.
    private const val KEY_HOME =
        "home_v2"

    private var homeRows:
        List<CatalogRow> =
        emptyList()

    private var homeUpdatedAt:
        Long = 0L

    private val searches =
        object :
            LinkedHashMap<
                String,
                SearchEntry
            >(
                24,
                0.75f,
                true,
            ) {
            override fun removeEldestEntry(
                eldest:
                    MutableMap.MutableEntry<
                        String,
                        SearchEntry
                    >?,
            ): Boolean =
                size >
                    MAX_SEARCH_ENTRIES
        }

    @Synchronized
    fun home(
        allowStale: Boolean = false,
    ): List<CatalogRow>? {
        if (homeRows.isEmpty()) {
            return null
        }

        val age =
            System.currentTimeMillis() -
                homeUpdatedAt

        if (
            !allowStale &&
            age > HOME_TTL_MS
        ) {
            return null
        }

        return homeRows
    }

    @Synchronized
    fun putHome(
        rows: List<CatalogRow>,
    ) {
        if (rows.isEmpty()) {
            return
        }

        homeRows = rows
        homeUpdatedAt =
            System.currentTimeMillis()
    }

    suspend fun restoreHome(
        context: Context,
    ): List<CatalogRow> =
        withContext(
            Dispatchers.IO
        ) {
            val prefs =
                context
                    .applicationContext
                    .getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE,
                    )

            val raw =
                prefs.getString(
                    KEY_HOME,
                    null,
                )
                    ?: return@withContext emptyList<CatalogRow>()

            val decoded =
                runCatching {
                    val root =
                        JSONObject(raw)

                    val updatedAt =
                        root.optLong(
                            "updatedAt",
                            0L,
                        )

                    val age =
                        System
                            .currentTimeMillis() -
                            updatedAt

                    if (
                        updatedAt <= 0L ||
                        age >
                            DISK_HOME_MAX_AGE_MS
                    ) {
                        prefs.edit()
                            .remove(
                                KEY_HOME
                            )
                            .apply()

                        return@runCatching emptyList<CatalogRow>()
                    }

                    val rows =
                        root.optJSONArray(
                            "rows"
                        ).toCatalogRows()

                    if (
                        rows.isNotEmpty()
                    ) {
                        synchronized(this@CatalogDiscoveryCache) {
                            homeRows =
                                rows

                            homeUpdatedAt =
                                updatedAt
                        }
                    }

                    rows
                }.getOrElse {
                    prefs.edit()
                        .remove(KEY_HOME)
                        .apply()


                    emptyList<CatalogRow>()
                }

            decoded
        }

    suspend fun persistHome(
        context: Context,
        rows: List<CatalogRow>,
    ) {
        if (rows.isEmpty()) {
            return
        }

        val snapshot =
            rows
                .take(
                    MAX_DISK_ROWS
                )
                .map {
                    row ->

                    row.copy(
                        items =
                            row.items.take(
                                MAX_DISK_ITEMS_PER_ROW
                            )
                    )
                }

        withContext(
            Dispatchers.IO
        ) {
            val root =
                JSONObject()
                    .put(
                        "updatedAt",
                        System
                            .currentTimeMillis(),
                    )
                    .put(
                        "rows",
                        snapshot.toJson(),
                    )

            context
                .applicationContext
                .getSharedPreferences(
                    PREFS_NAME,
                    Context.MODE_PRIVATE,
                )
                .edit()
                .putString(
                    KEY_HOME,
                    root.toString(),
                )
                .apply()
        }
    }

    @Synchronized
    fun invalidateHomeMemory() {
        homeUpdatedAt = 0L
    }

    @Synchronized
    fun clearMemory() {
        homeRows =
            emptyList()

        homeUpdatedAt = 0L
        searches.clear()
    }

    suspend fun clearAll(
        context: Context,
    ) {
        clearMemory()

        withContext(
            Dispatchers.IO
        ) {
            context
                .applicationContext
                .getSharedPreferences(
                    PREFS_NAME,
                    Context.MODE_PRIVATE,
                )
                .edit()
                .clear()
                .apply()
        }
    }

    @Synchronized
    fun search(
        query: String,
    ): List<MediaItem>? {
        val key =
            normalizeCatalogQuery(query)

        val entry =
            searches[key]
                ?: return null

        val age =
            System.currentTimeMillis() -
                entry.updatedAt

        if (
            age > SEARCH_TTL_MS
        ) {
            searches.remove(key)
            return null
        }

        return entry.items
    }

    @Synchronized
    fun putSearch(
        query: String,
        items: List<MediaItem>,
    ) {
        val key =
            normalizeCatalogQuery(query)

        if (
            key.isBlank() ||
            items.isEmpty()
        ) {
            return
        }

        searches[key] =
            SearchEntry(
                items = items,
                updatedAt =
                    System
                        .currentTimeMillis(),
            )
    }

    fun searchLocal(query: String, limit: Int = 60): List<MediaItem> {
        if (SearchPolicy.normalizeText(query).length < 2 || limit <= 0) return emptyList()
        return SearchPolicy.rankAndDedupe(allCachedItems(), query).take(limit)
    }

    fun companyTitles(
        companyName: String,
        networkOnly: Boolean = false,
        limit: Int = 80,
    ): List<MediaItem> {
        val needle = normalizeCatalogQuery(companyName)
        if (needle.length < 2 || limit <= 0) return emptyList()

        return allCachedItems()
            .asSequence()
            .filter { item ->
                val companies = if (networkOnly) {
                    item.networks
                } else {
                    item.productionCompanies
                }
                companies.any { company -> normalizeCatalogQuery(company.name) == needle }
            }
            .groupBy(::localSearchIdentityKey)
            .values
            .mapNotNull { duplicates ->
                duplicates.maxByOrNull(RelatedCatalogRanker::relatedMetadataRichness)
            }
            .sortedWith(
                compareByDescending<MediaItem> { RelatedCatalogRanker.relatedMetadataRichness(it) }
                    .thenByDescending { it.tmdbRating ?: it.imdbRating ?: 0.0 }
                    .thenBy { it.name }
            )
            .take(limit)
            .toList()
    }

    fun related(
        item: MediaItem,
        limit: Int = 16,
        checkActive: () -> Unit = {},
    ): List<MediaItem> =
        RelatedCatalogRanker.related(item, limit, checkActive, ::allCachedItems)

    fun blendRelated(
        item: MediaItem,
        localItems: List<MediaItem>,
        remoteItems: List<MediaItem>,
        limit: Int = 18,
    ): List<MediaItem> =
        RelatedCatalogRanker.blendRelated(item, localItems, remoteItems, limit) {
            cacheSnapshot().rows
        }

    // Capture references while protected; flattening, filtering and ranking happen
    // after releasing the monitor used by Home's cheap freshness/read operations.
    private data class CacheSnapshot(
        val rows: List<CatalogRow>,
        val searchItems: List<List<MediaItem>>,
    ) {
        fun allItems(): List<MediaItem> = buildList {
            rows.forEach { addAll(it.items) }
            searchItems.forEach { addAll(it) }
        }
    }

    @Synchronized
    private fun cacheSnapshot(): CacheSnapshot =
        CacheSnapshot(homeRows, searches.values.map { it.items })

    private fun allCachedItems(): List<MediaItem> = cacheSnapshot().allItems()

    private fun localSearchIdentityKey(
        item: MediaItem,
    ): String {
        val type =
            when (
                item.type
                    .trim()
                    .lowercase()
            ) {
                "tv",
                "show",
                "shows",
                "series" ->
                    "series"

                "film",
                "films",
                "movies",
                "movie" ->
                    "movie"

                else ->
                    item.type
                        .trim()
                        .lowercase()
            }

        var title =
            normalizeCatalogQuery(
                item.name
            )

        title =
            title.replace(
                Regex(
                    """\s+(19|20)\d{2}$"""
                ),
                "",
            )

        if (type == "series") {
            title =
                title
                    .replace(
                        Regex(
                            """\s+season\s+\d+.*$"""
                        ),
                        "",
                    )
                    .replace(
                        Regex(
                            """\s+(tv\s+)?series\s*$"""
                        ),
                        "",
                    )
        }
        val year =
            item.releaseInfo
                ?.let {
                    Regex(
                        """\b(19|20)\d{2}\b"""
                    )
                        .find(it)
                        ?.value
                }
                .orEmpty()

        return "$type|$title|$year"
    }

    private data class SearchEntry(
        val items: List<MediaItem>,
        val updatedAt: Long,
    )
}
