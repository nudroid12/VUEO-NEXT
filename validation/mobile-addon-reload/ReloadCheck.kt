package com.vueo.shared.core.extensions
import com.vueo.shared.core.storage.ContentManagerStore
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    var checks = 0
    fun verify(value: Boolean) { check(value); checks++ }
    fun ext(url: String, id: String = url) = MediaExtension(Descriptor(id, url))
    val engine = UnifiedMediaEngine()
    val store = ContentManagerStore()
    store.urls += "https://old"
    engine.install(ext("https://old"))
    val calls = AtomicInteger()
    val reloader = AddonConfigurationReloader(engine, store, platform = "Test") { url -> calls.incrementAndGet(); ext(url) }
    verify(reloader.reload().reused == 1)
    verify(calls.get() == 0)
    store.disabled += "https://old"
    reloader.reload()
    verify(!engine.isExtensionEnabled("https://old"))
    verify(calls.get() == 0)
    store.urls += "https://new"
    verify(reloader.reload().loaded == 1)
    verify(engine.stremioAddons().size == 2)
    store.urls -= "https://new"
    verify(reloader.reload().removed == 1)
    verify(engine.stremioAddons().single().descriptor.baseUrl == "https://old")
    val failing = AddonConfigurationReloader(engine, store, platform = "Test") { error("offline") }
    verify(failing.reload(forceRefresh = true).failed == 1)
    verify(engine.stremioAddons().single().descriptor.id == "https://old")
    val offlineStore = ContentManagerStore().apply { urls += "https://old"; urls += "https://offline" }
    val offlineEngine = UnifiedMediaEngine().apply { install(ext("https://old")) }
    val offline = AddonConfigurationReloader(offlineEngine, offlineStore, platform = "Test") { error("offline") }
    verify(offline.reload().failed == 1)
    verify(offlineEngine.stremioAddons().single().descriptor.baseUrl == "https://old")
    val changedId = AddonConfigurationReloader(engine, store, platform = "Test") { url -> ext(url,"changed") }
    verify(changedId.reload(true).loaded == 1)
    verify(engine.stremioAddons().single().descriptor.id == "changed")
    verify(!engine.isExtensionEnabled("https://old"))
    store.urls += "https://collision"
    val conflict = AddonConfigurationReloader(engine, store, platform = "Test") { url -> ext(url,"changed") }
    verify(conflict.reload().loaded == 1)
    verify(engine.stremioAddons().map { it.descriptor.baseUrl }.toSet() == setOf("https://old", "https://collision"))

    val manyEngine = UnifiedMediaEngine()
    val manyStore = ContentManagerStore()
    repeat(9) { manyStore.urls += "https://$it" }
    val active = AtomicInteger()
    val peak = AtomicInteger()
    val total = AtomicInteger()
    val bounded = AddonConfigurationReloader(manyEngine, manyStore, platform = "Test") { url ->
        val count = active.incrementAndGet(); peak.updateAndGet { maxOf(it,count) }; total.incrementAndGet()
        try { delay(30); ext(url) } finally { active.decrementAndGet() }
    }
    coroutineScope { listOf(async { bounded.reload() }, async { bounded.reload() }).awaitAll() }
    verify(peak.get() == 2)
    verify(total.get() == 9) // second reload reuses the first, rather than fetching twice
    verify(manyEngine.stremioAddons().size == 9)

    val entered = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    val movingStore = ContentManagerStore().apply { urls += "https://moving" }
    val movingEngine = UnifiedMediaEngine()
    val moving = AddonConfigurationReloader(movingEngine, movingStore, platform = "Test") { url ->
        entered.complete(Unit); release.await(); ext(url)
    }
    val pending = async { moving.reload() }
    entered.await(); movingStore.urls.clear(); release.complete(Unit)
    verify(pending.await().loaded == 0)
    verify(movingEngine.stremioAddons().isEmpty())

    val cancelEntered = CompletableDeferred<Unit>()
    val cancelStore = ContentManagerStore().apply { urls += "https://old"; urls += "https://waiting" }
    val cancelEngine = UnifiedMediaEngine().apply { install(ext("https://old")) }
    val cancellable = AddonConfigurationReloader(cancelEngine, cancelStore, platform = "Test") {
        cancelEntered.complete(Unit); awaitCancellation()
    }
    val cancelled = launch { cancellable.reload() }
    cancelEntered.await(); cancelled.cancelAndJoin()
    verify(cancelEngine.stremioAddons().single().descriptor.baseUrl == "https://old")

    val toggleEntered = CompletableDeferred<Unit>()
    val toggleRelease = CompletableDeferred<Unit>()
    val toggles = ContentManagerStore().apply { urls += "https://toggle" }
    val toggledEngine = UnifiedMediaEngine()
    val toggler = AddonConfigurationReloader(toggledEngine,toggles, platform = "Test") { url ->
        toggleEntered.complete(Unit); toggleRelease.await(); ext(url)
    }
    val toggling = async { toggler.reload() }
    toggleEntered.await(); toggles.disabled += "https://toggle"; toggleRelease.complete(Unit); toggling.await()
    verify(!toggledEngine.isExtensionEnabled("https://toggle"))
    println("Addon reload: $checks behavioral checks passed")
}
