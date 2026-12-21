package io.github.hrvergilyogurt.sinonexus.data

import android.content.Context
import android.content.SharedPreferences
import io.github.hrvergilyogurt.sinonexus.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PortalSource {
    BUNDLED,
    CACHED_ONLINE
}

data class PortalSyncState(
    val source: PortalSource = PortalSource.BUNDLED,
    val lastSyncTimeText: String = "尚未在线同步",
    val versionLabel: String = "读取中…",
    val isChecking: Boolean = false,
    val hasPendingReload: Boolean = false,
    val statusMessage: String? = null,
    val cachedSizeKb: Long = 0L
)

sealed interface SyncResult {
    data class Updated(val sizeKb: Long) : SyncResult
    data object UpToDate : SyncResult
    data class Failed(val reason: String) : SyncResult
}

/**
 * Manages the offline bundled copy of `index.html` and incremental hot-updates
 * fetched from GitHub Pages using conditional HTTP headers (ETag / Last-Modified)
 * and SHA-256 verification.
 */
class PortalSyncManager(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val portalDir: File
        get() = File(context.filesDir, "portal").apply { if (!exists()) mkdirs() }

    private val cachedIndexFile: File
        get() = File(portalDir, "index.html")

    init {
        // If the user upgraded to a newer APK, discard stale cached HTML from older app versions
        // so the freshly bundled index.html is active immediately until a newer online version arrives.
        val cachedForVersion = prefs.getInt(KEY_CACHED_FOR_VERSION_CODE, -1)
        if (cachedForVersion in 0 until BuildConfig.VERSION_CODE) {
            clearCachedUpdate()
        }
    }

    fun hasCachedUpdate(): Boolean =
        cachedIndexFile.exists() && cachedIndexFile.length() > MIN_VALID_HTML_BYTES

    fun lastSyncTimestampMs(): Long = prefs.getLong(KEY_LAST_SYNC_MS, 0L)

    fun openActiveIndexStream(): InputStream {
        return if (hasCachedUpdate()) {
            FileInputStream(cachedIndexFile)
        } else {
            context.assets.open("portal/index.html")
        }
    }

    fun readCurrentState(
        isChecking: Boolean = false,
        hasPendingReload: Boolean = false,
        statusMessage: String? = null,
        versionLabel: String? = null
    ): PortalSyncState {
        val hasCache = hasCachedUpdate()
        val lastSyncMs = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
        val formattedTime = if (lastSyncMs > 0L) {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(lastSyncMs))
        } else {
            "尚未在线同步"
        }
        return PortalSyncState(
            source = if (hasCache) PortalSource.CACHED_ONLINE else PortalSource.BUNDLED,
            lastSyncTimeText = formattedTime,
            versionLabel = versionLabel ?: prefs.getString(KEY_VERSION_LABEL, null) ?: "内置离线快照",
            isChecking = isChecking,
            hasPendingReload = hasPendingReload,
            statusMessage = statusMessage,
            cachedSizeKb = if (hasCache) cachedIndexFile.length() / 1024L else 0L
        )
    }

    fun saveDetectedVersionLabel(label: String) {
        if (label.isNotBlank()) {
            prefs.edit().putString(KEY_VERSION_LABEL, label.trim()).apply()
        }
    }

    fun clearCachedUpdate() {
        if (cachedIndexFile.exists()) {
            cachedIndexFile.delete()
        }
        prefs.edit()
            .remove(KEY_ETAG)
            .remove(KEY_LAST_MODIFIED)
            .remove(KEY_SHA256)
            .remove(KEY_VERSION_LABEL)
            .remove(KEY_CACHED_FOR_VERSION_CODE)
            .apply()
    }

    suspend fun checkAndUpdate(forceFullCheck: Boolean = false): SyncResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        val tempFile = File(portalDir, "index.html.tmp")
        try {
            val remoteUrl = if (forceFullCheck) {
                "${BuildConfig.PORTAL_REMOTE_URL}?_=${System.currentTimeMillis()}"
            } else {
                BuildConfig.PORTAL_REMOTE_URL
            }
            val url = URL(remoteUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                useCaches = false
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("Accept-Encoding", "gzip")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("User-Agent", "SinoNexus-Android/${BuildConfig.VERSION_NAME}")

                // Only send conditional headers on background checks when we have a valid cached file.
                if (!forceFullCheck && hasCachedUpdate()) {
                    prefs.getString(KEY_ETAG, null)?.let { setRequestProperty("If-None-Match", it) }
                    prefs.getString(KEY_LAST_MODIFIED, null)?.let { setRequestProperty("If-Modified-Since", it) }
                }
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                prefs.edit().putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis()).apply()
                return@withContext SyncResult.UpToDate
            }

            if (code !in 200..299) {
                return@withContext SyncResult.Failed("服务器返回 HTTP $code")
            }

            val isGzip = connection.contentEncoding.equals("gzip", ignoreCase = true)
            val input = if (isGzip) {
                java.util.zip.GZIPInputStream(connection.inputStream)
            } else {
                connection.inputStream
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            input.use { stream ->
                FileOutputStream(tempFile).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        totalBytes += read
                    }
                    out.flush()
                }
            }

            // Sanity-check that the downloaded document looks like the portal HTML (not an error page).
            if (totalBytes < MIN_VALID_HTML_BYTES || !looksLikePortalHtml(tempFile)) {
                tempFile.delete()
                return@withContext SyncResult.Failed("下载内容校验未通过，已保留本地版本")
            }

            val newHash = digest.digest().joinToString("") { "%02x".format(it) }
            val currentHash = currentActiveHash()

            val etag = connection.getHeaderField("ETag")
            val lastModified = connection.getHeaderField("Last-Modified")

            if (newHash == currentHash) {
                tempFile.delete()
                prefs.edit()
                    .putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis())
                    .apply {
                        if (etag != null && hasCachedUpdate()) putString(KEY_ETAG, etag)
                        if (lastModified != null && hasCachedUpdate()) putString(KEY_LAST_MODIFIED, lastModified)
                    }
                    .apply()
                return@withContext SyncResult.UpToDate
            }

            // Atomic-ish swap.
            if (cachedIndexFile.exists()) {
                cachedIndexFile.delete()
            }
            if (!tempFile.renameTo(cachedIndexFile)) {
                tempFile.copyTo(cachedIndexFile, overwrite = true)
                tempFile.delete()
            }

            prefs.edit()
                .putString(KEY_SHA256, newHash)
                .putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis())
                .putInt(KEY_CACHED_FOR_VERSION_CODE, BuildConfig.VERSION_CODE)
                .apply {
                    if (etag != null) putString(KEY_ETAG, etag) else remove(KEY_ETAG)
                    if (lastModified != null) putString(KEY_LAST_MODIFIED, lastModified) else remove(KEY_LAST_MODIFIED)
                }
                .apply()

            SyncResult.Updated(sizeKb = totalBytes / 1024L)
        } catch (e: Exception) {
            if (tempFile.exists()) tempFile.delete()
            val message = e.localizedMessage?.take(80) ?: e.javaClass.simpleName
            SyncResult.Failed("网络不可用或同步超时（$message）")
        } finally {
            connection?.disconnect()
        }
    }

    private fun currentActiveHash(): String {
        if (hasCachedUpdate()) {
            prefs.getString(KEY_SHA256, null)?.let { return it }
            return sha256OfStream(FileInputStream(cachedIndexFile))
        }
        val bundledHashKey = "${KEY_BUNDLED_SHA256_PREFIX}${BuildConfig.VERSION_CODE}"
        prefs.getString(bundledHashKey, null)?.let { return it }
        val computed = sha256OfStream(context.assets.open("portal/index.html"))
        prefs.edit().putString(bundledHashKey, computed).apply()
        return computed
    }

    private fun sha256OfStream(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        input.use { stream ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = stream.read(buf)
                if (read == -1) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun looksLikePortalHtml(file: File): Boolean {
        val headBytes = ByteArray(4096)
        val count = FileInputStream(file).use { it.read(headBytes) }
        if (count <= 0) return false
        val head = String(headBytes, 0, count, Charsets.UTF_8).lowercase(Locale.US)
        return head.contains("<!doctype html") || head.contains("<html")
    }

    companion object {
        private const val PREFS_NAME = "sinonexus_sync_prefs"
        private const val KEY_ETAG = "etag"
        private const val KEY_LAST_MODIFIED = "last_modified"
        private const val KEY_SHA256 = "sha256"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_VERSION_LABEL = "version_label"
        private const val KEY_CACHED_FOR_VERSION_CODE = "cached_for_version_code"
        private const val KEY_BUNDLED_SHA256_PREFIX = "bundled_sha256_v"
        private const val MIN_VALID_HTML_BYTES = 100 * 1024L // 100 KB minimum sanity threshold
    }
}
