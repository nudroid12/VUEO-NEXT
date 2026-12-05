package com.vueo.shared.core.update

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateRelease(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val changelog: List<String>,
    val downloadUrl: String?,
    val sha256: String?,
    val publishedAt: String?,
) {
    fun isNewerThan(currentVersionCode: Int): Boolean = versionCode > currentVersionCode
}

data class UpdateCheckResult(
    val release: UpdateRelease?,
    val checkedAtEpochMs: Long,
    val error: String? = null,
)

class UpdateStore internal constructor(context: Context, preferencesName: String) {
    private val prefs = context.applicationContext.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    fun latestRelease(): UpdateRelease? {
        val raw = prefs.getString("latest_release_json", null) ?: return null
        return runCatching { parseRelease(JSONObject(raw)) }.getOrNull()
    }

    fun lastCheckedAt(): Long = prefs.getLong("last_checked_at", 0L)
    fun lastError(): String? = prefs.getString("last_error", null)?.takeIf(String::isNotBlank)

    fun saveSuccess(release: UpdateRelease, checkedAt: Long) {
        prefs.edit()
            .putString("latest_release_json", release.toJson().toString())
            .putLong("last_checked_at", checkedAt)
            .remove("last_error")
            .apply()
    }

    fun saveFailure(error: String, checkedAt: Long) {
        prefs.edit().putLong("last_checked_at", checkedAt).putString("last_error", error.take(240)).apply()
    }
}

class UpdateManager(
    private val manifestUrl: String,
    private val preferencesName: String,
    private val userAgent: String,
    private val filePrefix: String,
    private val legacyFileName: String,
) {
    fun store(context: Context): UpdateStore = UpdateStore(context, preferencesName)

    suspend fun check(context: Context, force: Boolean = false): UpdateCheckResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val store = store(appContext)
        val now = System.currentTimeMillis()
        if (!force && store.lastCheckedAt() > 0L && now - store.lastCheckedAt() < UPDATE_CHECK_INTERVAL_MS) {
            return@withContext UpdateCheckResult(store.latestRelease(), store.lastCheckedAt(), store.lastError())
        }

        try {
            val separator = if ('?' in manifestUrl) "&" else "?"
            val raw = SimpleHttp.getResilient(manifestUrl + separator + "t=$now")
            val root = JSONObject(raw)
            require(root.optInt("schemaVersion", -1) == 1) { "Unsupported update feed schema." }
            val release = parseRelease(root) ?: error("Update feed is missing release information.")
            store.saveSuccess(release, now)
            UpdateCheckResult(release, now)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            val message = failure.message ?: "Unable to check for updates."
            store.saveFailure(message, now)
            UpdateCheckResult(store.latestRelease(), now, message)
        }
    }

    fun needsInstallPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openInstallPermissionSettings(context: Context) {
        installPermissionIntent(context)?.let { context.startActivity(it) }
    }

    suspend fun downloadAndInstall(
        context: Context,
        release: UpdateRelease,
        onProgress: (Int) -> Unit = {},
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            if (needsInstallPermission(appContext)) error("Allow VUEO to install unknown apps first.")
            val url = release.downloadUrl ?: error("This update does not include an APK download.")
            val updates = File(appContext.cacheDir, "updates")
            updates.mkdirs()
            check(updates.isDirectory) { "Unable to create the update cache." }

            val expiry = System.currentTimeMillis() - UPDATE_FILE_MAX_AGE_MS
            updates.listFiles { file ->
                file.isFile && file.name.endsWith(".apk") && file.lastModified() < expiry &&
                    (file.name.startsWith(filePrefix) || file.name == legacyFileName)
            }?.forEach { it.delete() }

            val target = File.createTempFile("$filePrefix${release.versionCode}-", ".apk", updates)
            var handedOff = false
            try {
                download(url, target, onProgress)
                verifySha256(target, release.sha256)
                val info = appContext.packageManager.getPackageArchiveInfo(target.absolutePath, 0)
                    ?: error("Downloaded file is not a valid Android APK.")
                require(info.packageName == appContext.packageName) {
                    "Downloaded APK is for ${info.packageName}, not ${appContext.packageName}."
                }
                withContext(Dispatchers.Main) {
                    val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.vueo.updates", target)
                    val install = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        clipData = ClipData.newRawUri("VUEO update", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    appContext.startActivity(install)
                    // Keep the APK readable after the installer takes over.
                    handedOff = true
                }
                Result.success(Unit)
            } finally {
                if (!handedOff) target.delete()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: ActivityNotFoundException) {
            Result.failure(IllegalStateException("Unable to open the Android package installer.", error))
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private suspend fun download(url: String, target: File, onProgress: (Int) -> Unit) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        connection.setRequestProperty("User-Agent", userAgent)
        try {
            require(connection.responseCode in 200..299) { "APK download failed with HTTP ${connection.responseCode}." }
            val total = connection.contentLengthLong
            var downloaded = 0L
            var last = -1
            connection.inputStream.buffered().use { input ->
                target.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0L) {
                            val progress = (downloaded * 100L / total).toInt().coerceIn(0, 100)
                            if (progress != last) {
                                last = progress
                                withContext(Dispatchers.Main) { onProgress(progress) }
                            }
                        }
                    }
                }
            }
            withContext(Dispatchers.Main) { onProgress(100) }
        } finally {
            connection.disconnect()
        }
    }

    private fun verifySha256(file: File, expected: String?) {
        if (expected.isNullOrBlank()) return
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        require(actual.equals(expected, ignoreCase = true)) { "Downloaded APK failed integrity verification." }
    }
}

private const val UPDATE_CHECK_INTERVAL_MS = 60L * 60L * 1000L
private const val UPDATE_FILE_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

private fun parseRelease(json: JSONObject): UpdateRelease? {
    val versionCode = json.optInt("versionCode", -1)
    val versionName = json.optString("versionName").takeIf(String::isNotBlank) ?: return null
    if (versionCode <= 0) return null
    return UpdateRelease(
        versionCode = versionCode,
        versionName = versionName,
        title = json.optString("title", "VUEO $versionName"),
        changelog = json.optJSONArray("changelog").toStringList(),
        downloadUrl = json.optHttpsUrl("downloadUrl"),
        sha256 = json.optString("sha256").trim().lowercase().takeIf { it.matches(Regex("[0-9a-f]{64}")) },
        publishedAt = json.optString("publishedAt").takeIf(String::isNotBlank),
    )
}

private fun UpdateRelease.toJson(): JSONObject = JSONObject()
    .put("versionCode", versionCode)
    .put("versionName", versionName)
    .put("title", title)
    .put("changelog", JSONArray(changelog))
    .put("downloadUrl", downloadUrl)
    .put("sha256", sha256)
    .put("publishedAt", publishedAt)

private fun JSONArray?.toStringList(): List<String> = buildList {
    val array = this@toStringList ?: return@buildList
    for (index in 0 until array.length()) {
        array.optString(index).takeIf(String::isNotBlank)?.let(::add)
    }
}

private fun JSONObject.optHttpsUrl(
    key: String,
): String? =
    optString(key)
        .trim()
        .takeIf {
            it.startsWith(
                "https://"
            )
        }
