package com.magpie.android.core

import com.magpie.android.data.ResolvedLanguage
import com.magpie.android.ui.common.ZhHansConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
data class ReleaseManifestDto(
    val version: String = "",
    val versionCode: Int? = null,
    val minVersion: String? = null,
    val size: String = "",
    val apkUrl: String = "",
    val sha256: String = "",
    val generatedAt: String = "",
    val releases: List<ReleaseEntryDto> = emptyList(),
)

@Serializable
data class ReleaseEntryDto(
    val version: String = "",
    val date: String = "",
    val notes: String = "",
    val notesSimplified: String = "",
    val page: String = "",
)

data class AppUpdateInfo(
    val version: String,
    val versionCode: Int?,
    val size: String,
    val date: String,
    val apkUrl: String,
    val pageUrl: String,
    val sha256: String,
    val notesTraditional: String,
    val notesSimplified: String,
    val isStronglyRecommended: Boolean,
) {
    fun notesFor(language: ResolvedLanguage): String = when (language) {
        ResolvedLanguage.ZH_HANS -> {
            notesSimplified.trim().ifBlank {
                ZhHansConverter.toSimplified(notesTraditional.trim())
            }
        }
        ResolvedLanguage.ZH_HANT -> notesTraditional.trim()
    }

    fun noteItemsFor(language: ResolvedLanguage): List<String> {
        val raw = notesFor(language)
        if (raw.isBlank()) return emptyList()
        return raw.split(" · ", "\n")
            .map { it.trim().trimStart('•', '-', '*') .trim() }
            .filter { it.isNotBlank() }
    }
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val latestVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        return when {
            preRelease == null && other.preRelease == null -> 0
            preRelease == null -> 1 // stable > pre-release
            other.preRelease == null -> -1
            else -> comparePreRelease(preRelease, other.preRelease)
        }
    }

    companion object {
        private val regex = Regex("""^[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+.*)?$""")

        fun parse(raw: String): SemVer? {
            val match = regex.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: 0
            val patch = match.groupValues[3].toIntOrNull() ?: 0
            val pre = match.groupValues[4].takeIf { it.isNotBlank() }
            return SemVer(major, minor, patch, pre)
        }

        private fun comparePreRelease(a: String, b: String): Int {
            val partsA = a.split('.')
            val partsB = b.split('.')
            val count = maxOf(partsA.size, partsB.size)
            for (i in 0 until count) {
                val pa = partsA.getOrNull(i) ?: return -1
                val pb = partsB.getOrNull(i) ?: return 1
                val na = pa.toIntOrNull()
                val nb = pb.toIntOrNull()
                val cmp = when {
                    na != null && nb != null -> na.compareTo(nb)
                    na != null -> -1
                    nb != null -> 1
                    else -> pa.compareTo(pb)
                }
                if (cmp != 0) return cmp
            }
            return 0
        }
    }
}

class AppUpdateChecker(
    private val manifestUrls: List<String> = DEFAULT_MANIFEST_URLS,
    private val httpClient: OkHttpClient = defaultClient(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun check(
        currentVersionName: String,
        currentVersionCode: Int = 0,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        for (url in manifestUrls) {
            try {
                val manifest = fetchManifest(url)
                return@withContext evaluateManifest(
                    manifest = manifest,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                )
            } catch (e: Exception) {
                lastError = e
            }
        }
        UpdateCheckResult.Error(lastError?.message ?: "無法連線至更新伺服器")
    }

    private fun fetchManifest(url: String): ReleaseManifestDto {
        val request = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Accept", "application/json")
            .header("User-Agent", "Magpie-Android-Updater")
            .build()
        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}")
            }
            val body = resp.body?.string()?.trim().orEmpty()
            if (body.isEmpty()) throw IOException("Empty update manifest")
            return json.decodeFromString(ReleaseManifestDto.serializer(), body)
        }
    }

    internal fun evaluateManifest(
        manifest: ReleaseManifestDto,
        currentVersionName: String,
        currentVersionCode: Int,
    ): UpdateCheckResult {
        val remoteVerText = manifest.version.trim()
        val remoteVer = SemVer.parse(remoteVerText)
            ?: return UpdateCheckResult.Error("遠端版本格式無效：$remoteVerText")
        val currentVer = SemVer.parse(currentVersionName)
            ?: return UpdateCheckResult.Error("本機版本格式無效：$currentVersionName")

        val isNewerBySemVer = remoteVer > currentVer
        val isNewerByCode = remoteVer == currentVer &&
            manifest.versionCode != null &&
            currentVersionCode > 0 &&
            manifest.versionCode > currentVersionCode

        val normalizedVersion = if (remoteVerText.startsWith("v", ignoreCase = true)) {
            "v${remoteVerText.substring(1)}"
        } else {
            "v$remoteVerText"
        }

        if (!isNewerBySemVer && !isNewerByCode) {
            return UpdateCheckResult.UpToDate(latestVersion = normalizedVersion)
        }

        val matchingRelease = manifest.releases.firstOrNull {
            SemVer.parse(it.version) == remoteVer
        } ?: manifest.releases.firstOrNull()

        val safeApkUrl = sanitizeHttpsUrl(manifest.apkUrl)
        val safePageUrl = sanitizeHttpsUrl(matchingRelease?.page.orEmpty())
        val minVer = manifest.minVersion?.let { SemVer.parse(it) }
        val stronglyRecommended = minVer != null && currentVer < minVer

        return UpdateCheckResult.UpdateAvailable(
            AppUpdateInfo(
                version = normalizedVersion,
                versionCode = manifest.versionCode,
                size = manifest.size.trim(),
                date = matchingRelease?.date?.trim().orEmpty(),
                apkUrl = safeApkUrl,
                pageUrl = safePageUrl,
                sha256 = manifest.sha256.trim().lowercase(),
                notesTraditional = matchingRelease?.notes?.trim().orEmpty(),
                notesSimplified = matchingRelease?.notesSimplified?.trim().orEmpty(),
                isStronglyRecommended = stronglyRecommended,
            ),
        )
    }

    companion object {
        const val PRIMARY_MANIFEST_URL = "https://magpie.zlfrp.top/assets/data/release.json"
        const val FALLBACK_MANIFEST_URL =
            "https://raw.githubusercontent.com/Solitudeit/Magpie/gh-pages/assets/data/release.json"
        const val WEBSITE_DOWNLOAD_ZH_HANT = "https://magpie.zlfrp.top/#download"
        const val WEBSITE_DOWNLOAD_ZH_HANS = "https://magpie.zlfrp.top/zh-CN/#download"
        const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

        val DEFAULT_MANIFEST_URLS = listOf(
            PRIMARY_MANIFEST_URL,
            FALLBACK_MANIFEST_URL,
        )

        fun websiteDownloadUrl(language: ResolvedLanguage): String = when (language) {
            ResolvedLanguage.ZH_HANS -> WEBSITE_DOWNLOAD_ZH_HANS
            ResolvedLanguage.ZH_HANT -> WEBSITE_DOWNLOAD_ZH_HANT
        }

        fun sanitizeHttpsUrl(raw: String): String {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("https://", ignoreCase = true)) return ""
            val hostPart = trimmed.substringAfter("://").substringBefore('/').substringBefore('?')
            if (hostPart.isBlank() || hostPart.contains('@') || hostPart.any { it.isWhitespace() }) {
                return ""
            }
            return trimmed
        }

        fun shouldAutoCheck(
            autoCheckEnabled: Boolean,
            lastCheckEpochMs: Long,
            nowEpochMs: Long = System.currentTimeMillis(),
        ): Boolean {
            if (!autoCheckEnabled) return false
            if (lastCheckEpochMs <= 0L) return true
            return (nowEpochMs - lastCheckEpochMs) >= AUTO_CHECK_INTERVAL_MS
        }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
