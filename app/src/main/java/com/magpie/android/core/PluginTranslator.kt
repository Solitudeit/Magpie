package com.magpie.android.core

import android.content.Context
import android.content.SharedPreferences
import com.magpie.android.data.ResolvedLanguage
import com.magpie.android.ui.common.ZhHansConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class PluginTranslationResult(
    val translatedText: String,
    val engineLabel: String,
    val fromCache: Boolean,
)

class PluginTranslator(
    context: Context? = null,
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    private val prefs: SharedPreferences? =
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val memCache = LinkedHashMap<String, String>(128, 0.75f, true)
    private val cacheLock = Any()

    private val edgeTokenMutex = Mutex()
    @Volatile
    private var cachedEdgeToken: String? = null
    @Volatile
    private var edgeTokenExpiryMs: Long = 0L

    private val json = Json { ignoreUnknownKeys = true }

    fun getCached(text: String, target: ResolvedLanguage): String? {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return null
        val key = cacheKey(cleaned, target)
        synchronized(cacheLock) {
            memCache[key]?.let { return it }
        }
        val persisted = prefs?.getString(key, null)
        if (!persisted.isNullOrBlank()) {
            synchronized(cacheLock) { memCache[key] = persisted }
            return persisted
        }
        return null
    }

    suspend fun translate(
        text: String,
        target: ResolvedLanguage,
    ): PluginTranslationResult? = withContext(Dispatchers.IO) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return@withContext null

        if (!needsTranslation(cleaned)) {
            val localized = if (target == ResolvedLanguage.ZH_HANS) {
                ZhHansConverter.toSimplified(cleaned)
            } else {
                cleaned
            }
            return@withContext PluginTranslationResult(
                translatedText = localized,
                engineLabel = "內建中文",
                fromCache = true,
            )
        }

        getCached(cleaned, target)?.let { cached ->
            return@withContext PluginTranslationResult(
                translatedText = cached,
                engineLabel = "已快取",
                fromCache = true,
            )
        }

        val truncated = if (cleaned.length > MAX_INPUT_CHARS) cleaned.take(MAX_INPUT_CHARS) else cleaned

        // 1. Primary: Microsoft Edge / Bing free endpoint (works reliably in mainland China & globally)
        val edgeTranslated = runCatching { translateViaEdge(truncated, target) }.getOrNull()
        if (!edgeTranslated.isNullOrBlank()) {
            val finalOut = normalizeTargetScript(edgeTranslated, target)
            putCache(cleaned, target, finalOut)
            return@withContext PluginTranslationResult(
                translatedText = finalOut,
                engineLabel = "Bing 免費翻譯",
                fromCache = false,
            )
        }

        // 2. Fallback: Google Translate public gtx endpoint (zero-key)
        val googleTranslated = runCatching { translateViaGoogle(truncated, target) }.getOrNull()
        if (!googleTranslated.isNullOrBlank()) {
            val finalOut = normalizeTargetScript(googleTranslated, target)
            putCache(cleaned, target, finalOut)
            return@withContext PluginTranslationResult(
                translatedText = finalOut,
                engineLabel = "Google 免費翻譯",
                fromCache = false,
            )
        }

        null
    }

    /**
     * Best-effort fetch of a short plain-text README excerpt for a GitHub or npm plugin
     * so users can understand what a community plugin does before tapping Install.
     */
    suspend fun fetchReadmeExcerpt(
        pkg: String,
        githubRepo: String = "",
    ): String? = withContext(Dispatchers.IO) {
        val repo = githubRepo.trim()
            .removePrefix("github:")
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
        if (repo.contains('/')) {
            val raw = runCatching {
                val req = Request.Builder()
                    .url("https://raw.githubusercontent.com/$repo/HEAD/README.md")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body?.string()
                }
            }.getOrNull()
            if (!raw.isNullOrBlank()) {
                return@withContext cleanMarkdownExcerpt(raw)
            }
        }
        val cleanPkg = pkg.trim().removePrefix("npm:")
        if (cleanPkg.isNotBlank() && !cleanPkg.startsWith("github:")) {
            val npmDesc = runCatching {
                val encodedPkg = cleanPkg.split('/').joinToString("%2F") { URLEncoder.encode(it, "UTF-8") }
                val req = Request.Builder()
                    .url("https://registry.npmjs.org/$encodedPkg")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    val obj = json.parseToJsonElement(body).jsonObject
                    val readme = (obj["readme"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    val desc = (obj["description"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (readme.length > desc.length + 30) readme else desc
                }
            }.getOrNull()
            if (!npmDesc.isNullOrBlank()) {
                return@withContext cleanMarkdownExcerpt(npmDesc)
            }
        }
        null
    }

    private suspend fun getEdgeToken(): String? {
        val now = System.currentTimeMillis()
        val existing = cachedEdgeToken
        if (!existing.isNullOrBlank() && now < edgeTokenExpiryMs) {
            return existing
        }
        return edgeTokenMutex.withLock {
            val now2 = System.currentTimeMillis()
            val cur = cachedEdgeToken
            if (!cur.isNullOrBlank() && now2 < edgeTokenExpiryMs) {
                return@withLock cur
            }
            val req = Request.Builder()
                .url("https://edge.microsoft.com/translate/auth")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val token = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()?.trim()?.takeIf { it.isNotEmpty() }
            }
            if (token != null) {
                cachedEdgeToken = token
                edgeTokenExpiryMs = now2 + 8 * 60_000L
            }
            token
        }
    }

    private suspend fun translateViaEdge(text: String, target: ResolvedLanguage): String? {
        val token = getEdgeToken() ?: return null
        val toLang = if (target == ResolvedLanguage.ZH_HANS) "zh-Hans" else "zh-Hant"
        val payload = JsonArray(listOf(JsonObject(mapOf("Text" to JsonPrimitive(text))))).toString()
        val req = Request.Builder()
            .url("https://api-edge.cognitive.microsofttranslator.com/translate?from=&to=$toLang&api-version=3.0&includeSentenceLength=false")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", USER_AGENT)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403) {
                cachedEdgeToken = null
                edgeTokenExpiryMs = 0L
                return@use null
            }
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            parseEdgeResponse(body)
        }
    }

    private fun translateViaGoogle(text: String, target: ResolvedLanguage): String? {
        val tl = if (target == ResolvedLanguage.ZH_HANS) "zh-CN" else "zh-TW"
        val q = URLEncoder.encode(text, "UTF-8")
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$tl&dt=t&q=$q")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            parseGoogleResponse(body)
        }
    }

    private fun putCache(source: String, target: ResolvedLanguage, translated: String) {
        val key = cacheKey(source, target)
        synchronized(cacheLock) {
            if (memCache.size >= 256) {
                val firstKey = memCache.keys.firstOrNull()
                if (firstKey != null) memCache.remove(firstKey)
            }
            memCache[key] = translated
        }
        prefs?.edit()?.putString(key, translated)?.apply()
    }

    private fun cacheKey(text: String, target: ResolvedLanguage): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        val lang = if (target == ResolvedLanguage.ZH_HANS) "hans" else "hant"
        return "${lang}_$digest"
    }

    private fun normalizeTargetScript(text: String, target: ResolvedLanguage): String =
        if (target == ResolvedLanguage.ZH_HANS) ZhHansConverter.toSimplified(text.trim()) else text.trim()

    companion object {
        private const val PREFS_NAME = "magpie_plugin_translations_v1"
        private const val MAX_INPUT_CHARS = 1_500
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val jsonParser = Json { ignoreUnknownKeys = true }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(7, TimeUnit.SECONDS)
            .build()

        /**
         * Returns true when text contains meaningful non-Chinese words (English, Japanese, Korean, etc.)
         * that would benefit from translation into Chinese.
         */
        fun needsTranslation(text: String): Boolean {
            val trimmed = text.trim()
            if (trimmed.length < 3) return false
            var cjkCount = 0
            var foreignLetterCount = 0
            for (ch in trimmed) {
                val cp = ch.code
                when {
                    cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF -> cjkCount++
                    // Hiragana, Katakana, Hangul
                    cp in 0x3040..0x30FF || cp in 0xAC00..0xD7AF -> foreignLetterCount += 2
                    ch in 'A'..'Z' || ch in 'a'..'z' -> foreignLetterCount++
                }
            }
            if (foreignLetterCount < 4) return false
            // If mostly Chinese with just a few brand terms (e.g. "支援 Claude / OpenAI 登入"), no need to translate.
            if (cjkCount >= 6 && cjkCount * 3 >= foreignLetterCount) return false
            return true
        }

        internal fun parseEdgeResponse(body: String): String? = runCatching {
            val root = jsonParser.parseToJsonElement(body).jsonArray
            val translations = root.firstOrNull()?.jsonObject?.get("translations")?.jsonArray ?: return null
            val text = translations.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            text?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()

        internal fun parseGoogleResponse(body: String): String? = runCatching {
            val root = jsonParser.parseToJsonElement(body).jsonArray
            val segments = root.firstOrNull()?.jsonArray ?: return null
            buildString {
                for (seg in segments) {
                    val piece = seg.jsonArray.firstOrNull()?.jsonPrimitive?.contentOrNull.orEmpty()
                    append(piece)
                }
            }.trim().takeIf { it.isNotEmpty() }
        }.getOrNull()

        internal fun cleanMarkdownExcerpt(raw: String, maxChars: Int = 900): String {
            val cleanedLines = raw.lineSequence()
                .map { it.trim() }
                .filter { line ->
                    line.isNotEmpty() &&
                        !line.startsWith("![") &&
                        !line.startsWith("[![") &&
                        !line.startsWith("<img", ignoreCase = true) &&
                        !line.startsWith("<p align=", ignoreCase = true) &&
                        !line.startsWith("</p>", ignoreCase = true) &&
                        !line.startsWith("<div", ignoreCase = true) &&
                        !line.startsWith("</div>", ignoreCase = true) &&
                        !line.startsWith("```")
                }
                .map { line ->
                    line.replace(Regex("""^#+\s*"""), "")
                        .replace(Regex("""!\[[^\]]*]\([^)]*\)"""), "")
                        .replace(Regex("""\[([^]]+)]\([^)]*\)"""), "$1")
                        .replace(Regex("""<[^>]+>"""), "")
                        .replace(Regex("""\*\*([^*]+)\*\*"""), "$1")
                        .replace("`", "")
                        .trim()
                }
                .filter { it.isNotEmpty() }
                .take(12)
                .toList()
            val joined = cleanedLines.joinToString("\n")
            return if (joined.length > maxChars) joined.take(maxChars).trimEnd() + "…" else joined
        }
    }
}
