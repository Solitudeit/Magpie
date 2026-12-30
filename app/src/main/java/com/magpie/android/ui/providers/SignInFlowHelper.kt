package com.magpie.android.ui.providers

object SignInFlowHelper {

    /**
     * Auto-open browser ONLY for pure browser OAuth flows.
     * Device-code, SMS/OTP (`pasteCode`), and API-key/cookie (`pasteKey`) flows should
     * stay on the sheet so the user isn't yanked into Chrome before reading or pasting.
     */
    fun shouldAutoLaunchBrowser(flow: OAuthFlowState): Boolean =
        flow.state == "waiting" &&
            flow.url.isNotBlank() &&
            flow.code.isBlank() &&
            !flow.pasteCode &&
            !flow.pasteKey

    /**
     * Extracts a plausible OAuth callback URL from clipboard text while ignoring normal browsing links.
     */
    fun extractCallbackFromClipboard(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.contains('\n') || text.contains(' ')) return null
        val lower = text.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null

        val scheme = lower.substringBefore("://")
        val authority = text.substringAfter("://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        val isLoopback = runCatching {
            val parsed = java.net.URI("$scheme://$authority")
            val host = parsed.host?.trim('[', ']')?.lowercase().orEmpty()
            parsed.userInfo == null && (
                host == "localhost" ||
                    host == "::1" ||
                    host == "127.0.0.1" ||
                    isIpv4Loopback(host)
                )
        }.getOrDefault(false)
        if (isLoopback) return text

        val hasOAuthCodeAndState = lower.contains("code=") &&
            (lower.contains("state=") || lower.contains("callback") || lower.contains("oauth"))
        return if (hasOAuthCodeAndState) text else null
    }

    private fun isIpv4Loopback(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4 || parts[0] != "127") return false
        return parts.all { part ->
            val num = part.toIntOrNull()
            num != null && num in 0..255
        }
    }

    /**
     * Detects multi-line secret prompts (cookies, JWTs, JSON credentials) so the UI can offer
     * multi-line display + 1-tap paste instead of single-line truncation.
     */
    fun isLongSecretPrompt(key: String, message: String, placeholder: String): Boolean {
        val combined = "$key $message $placeholder".lowercase()
        val keywords = listOf("cookie", "token", "jwt", "credential", "json", "session", "auth_file", "setup-token")
        return keywords.any { combined.contains(it) }
    }

    /**
     * Validates a custom OpenAI/Anthropic/Gemini compatible Base URL before submitting.
     */
    fun validateCustomEndpointUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "請輸入 Base URL"
        val lower = trimmed.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return "位址須以 http:// 或 https:// 開頭"
        }
        val afterScheme = trimmed.substringAfter("://")
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (host.isBlank() || host.startsWith(":")) {
            return "請填入完整伺服器主機名稱或 IP（例如 https://api.example.com/v1）"
        }
        return null
    }

    fun resolveBuiltInReAuthTransport(agentId: String): SignInTransport = when (agentId.trim().lowercase()) {
        "mistral" -> SignInTransport.MISTRAL
        "opencode" -> SignInTransport.OPENCODE
        else -> SignInTransport.STANDARD
    }

    /**
     * Detects optional plugin prompts (e.g. Loomy's optional web session cookie) so the UI can
     * clearly offer a 1-tap "跳過此步" action instead of blocking progression on empty input.
     */
    fun isOptionalPrompt(message: String, placeholder: String): Boolean {
        val combined = "$message $placeholder".lowercase()
        return listOf("可选", "可選", "optional", "留空", "跳过", "跳過", "选填", "選填").any { combined.contains(it) }
    }

    /**
     * Only allow standard http/https URLs to be launched in Custom Tabs or external browsers,
     * preventing untrusted plugins from dispatching arbitrary intent://, content://, or custom-scheme URIs.
     */
    fun isSafeBrowserUrl(raw: String?): Boolean {
        val trimmed = raw?.trim().orEmpty()
        val lower = trimmed.lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    enum class PasteCodeKind {
        COOKIE_OR_TOKEN,
        SMS_OTP,
        GENERAL_CODE,
    }

    /**
     * Classifies a plugin's `method == "code"` (`pasteCode`) flow based on its instructions/URL
     * so cookie/token/JSON/OAuth-code inputs get multi-line text keyboards + built-in WebView
     * extraction instead of being trapped on a single-line numeric keypad.
     */
    fun classifyPasteCodeKind(instructions: String, url: String = ""): PasteCodeKind {
        val lower = "$instructions $url".lowercase()
        val cookieOrTokenKeywords = listOf(
            "cookie", "token", "jwt", "localstorage", "sessionstorage", "session",
            "json", "authorization:", "bearer", "bduss", "stoken", "ptoken",
            "憑證", "凭证", "令牌", "登入態", "登录态",
        )
        if (cookieOrTokenKeywords.any { lower.contains(it) }) {
            return PasteCodeKind.COOKIE_OR_TOKEN
        }
        val smsOtpKeywords = listOf(
            "sms", "otp", "簡訊", "短信", "手機驗證碼", "手机验证码", "6位", "6 位", "4位", "4 位",
        )
        if (smsOtpKeywords.any { lower.contains(it) }) {
            return PasteCodeKind.SMS_OTP
        }
        return PasteCodeKind.GENERAL_CODE
    }

    /**
     * Universally identifies login methods that rely on desktop browser automation (Chrome/Edge CDP,
     * Playwright/Puppeteer) or local desktop CLI/clients unavailable inside Android's app sandbox.
     *
     * When [siblingLabels] are provided, a generic "浏览器登录 / Browser Login" method that sits
     * beside an explicit "Cookie / 网页令牌 / 无需浏览器 / 服务器 / Docker" method is also recognized
     * as likely desktop-browser automation so the mobile-friendly method surfaces first.
     */
    fun isDesktopOnlyMethod(
        label: String,
        type: String = "",
        siblingLabels: List<String> = emptyList(),
    ): Boolean {
        val lower = label.trim().lowercase()
        if (lower.isEmpty()) return false
        // Explicitly mobile/server/headless-safe methods are NOT desktop-only.
        val mobileSafeHints = listOf(
            "cookie", "api key", "apikey", "token", "令牌", "手動", "手动", "manual",
            "伺服器", "服务器", "server", "docker", "無需瀏覽器", "无需浏览器",
            "sms", "phone", "手機", "手机", "簡訊", "短信", "qr", "掃碼", "扫码",
            "device", "裝置碼", "设备码", "paste", "匯入", "导入",
        )
        if (mobileSafeHints.any { lower.contains(it) }) return false

        val desktopHints = listOf(
            "chrome", "edge", "chromium", "firefox", "cdp", "playwright", "puppeteer",
            "本機瀏覽器", "本机浏览器", "桌面瀏覽器", "桌面浏览器", "桌面客戶端", "桌面客户端",
            "桌面端", "desktop", "headless",
        )
        if (desktopHints.any { lower.contains(it) }) return true

        // Local CLI credential reuse (`cli`) generally requires a desktop CLI installed on PATH.
        if (Regex("""\bcli\b""").containsMatchIn(lower) || lower.contains("沿用 cli")) return true

        // Generic web-browser login paired with a sibling explicit Cookie / headless web-token method
        // (e.g. "浏览器登录（可自动签到）" next to "网页令牌（服务器/Docker 可用，无需浏览器）").
        val looksLikeBrowserLogin = listOf("瀏覽器", "浏览器", "網頁登入", "网页登录", "browser").any { lower.contains(it) }
        if (looksLikeBrowserLogin && siblingLabels.isNotEmpty()) {
            val hasHeadlessTokenSibling = siblingLabels.any { sib ->
                val s = sib.trim().lowercase()
                s != lower && listOf("cookie", "網頁令牌", "网页令牌", "無需瀏覽器", "无需浏览器", "docker", "伺服器", "服务器").any { s.contains(it) }
            }
            if (hasHeadlessTokenSibling) return true
        }
        return false
    }

    /**
     * Picks the best mobile-compatible fallback method index (preferring Cookie / Web Token /
     * Manual / SMS / QR / API Key) when a desktop-only method fails on Android.
     */
    fun findPreferredMobileFallbackMethodIndex(
        methods: List<Pair<String, String>>,
        excludeIndex: Int? = null,
    ): Int? {
        if (methods.size <= 1) return null
        val labels = methods.map { it.first }
        fun score(label: String, type: String): Int {
            if (isDesktopOnlyMethod(label, type, labels)) return -1
            val lower = label.lowercase()
            return when {
                lower.contains("cookie") -> 100
                lower.contains("令牌") || lower.contains("token") -> 90
                lower.contains("無需瀏覽器") || lower.contains("无需浏览器") || lower.contains("docker") -> 85
                lower.contains("手動") || lower.contains("手动") || lower.contains("manual") -> 80
                lower.contains("sms") || lower.contains("簡訊") || lower.contains("短信") || lower.contains("手機") || lower.contains("手机") -> 75
                lower.contains("qr") || lower.contains("掃碼") || lower.contains("扫码") || lower.contains("device") -> 70
                type.equals("api", ignoreCase = true) || lower.contains("api") -> 60
                else -> 50
            }
        }
        return methods.indices
            .filter { it != excludeIndex }
            .map { idx -> idx to score(methods[idx].first, methods[idx].second) }
            .filter { it.second >= 0 }
            .maxByOrNull { it.second }
            ?.first
    }

    /**
     * Detects generic desktop-environment errors returned by plugins that attempted to spawn
     * desktop Chrome/Edge/Chromium/Playwright or read a local PC client binary.
     */
    fun isDesktopEnvironmentError(error: String?): Boolean {
        val lower = error?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        val patterns = listOf(
            "chrome", "edge", "chromium", "playwright", "puppeteer",
            "browser executable", "no browser", "cdp", "remote-debugging",
            "未找到浏览器", "未找到瀏覽器", "安装其中一个浏览器", "安裝其中一個瀏覽器",
            "需要本机", "需要本機", "桌面客户端", "桌面客戶端", "桌面端",
            "not found in path", "executable file not found", "enoent",
        )
        return patterns.any { lower.contains(it) }
    }

    private val httpUrlRegex = Regex("""https?://[^\s"'<>()\[\]{}，。；、]+""", RegexOption.IGNORE_CASE)

    /**
     * Extracts the first safe http(s) URL mentioned across prompt text / placeholders / metadata.
     */
    fun extractFirstHttpUrl(vararg texts: String?): String? {
        for (raw in texts) {
            if (raw.isNullOrBlank()) continue
            val candidate = httpUrlRegex.find(raw)?.value?.trimEnd('.', ',', ';', ')', ']', '"', '\'')
            if (!candidate.isNullOrBlank() && isSafeBrowserUrl(candidate)) {
                return candidate
            }
        }
        return null
    }

    private val multiPartPublicSuffixes = setOf(
        "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn",
        "co.uk", "org.uk", "ac.uk",
        "co.jp", "ne.jp", "or.jp",
        "com.hk", "com.tw", "com.sg", "com.au", "co.kr",
    )

    /**
     * Returns the URL plus its origin and parent registrable domains so Android's CookieManager
     * captures both host-only cookies (e.g. sub.example.com) and parent-domain HttpOnly cookies
     * (e.g. .example.com) generically for any website.
     */
    fun extractCandidateParentUrls(rawUrl: String): List<String> {
        if (!isSafeBrowserUrl(rawUrl)) return emptyList()
        val parsed = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return listOf(rawUrl.trim())
        val scheme = parsed.scheme?.lowercase() ?: return listOf(rawUrl.trim())
        val host = parsed.host?.lowercase()?.trimEnd('.') ?: return listOf(rawUrl.trim())
        val portPart = if (parsed.port > 0) ":${parsed.port}" else ""

        val out = LinkedHashSet<String>()
        out += rawUrl.trim()
        out += "$scheme://$host$portPart"

        val labels = host.split('.').filter { it.isNotBlank() }
        // Only walk parent domains for non-IP hostnames with >= 3 labels (e.g. a.b.com -> b.com).
        val isIpv4 = labels.size == 4 && labels.all { it.toIntOrNull() in 0..255 }
        if (!isIpv4 && labels.size >= 3) {
            for (start in 1..(labels.size - 2)) {
                val parent = labels.subList(start, labels.size).joinToString(".")
                if (parent in multiPartPublicSuffixes) break
                out += "$scheme://$parent"
            }
        }
        return out.toList()
    }

    /**
     * Merges multiple semicolon-separated `Cookie` header strings (from specific host first, then
     * parent/visited domains) into one deduplicated `name=value; name2=value2` header string.
     * Earlier headers take precedence when the same cookie name appears multiple times.
     */
    fun mergeCookieHeaders(vararg rawHeaders: String?): String {
        val merged = LinkedHashMap<String, String>()
        for (header in rawHeaders) {
            if (header.isNullOrBlank()) continue
            val cleaned = header.trim().removePrefix("Cookie:").removePrefix("cookie:").trim()
            for (part in cleaned.split(';')) {
                val eq = part.indexOf('=')
                if (eq <= 0) continue
                val name = part.substring(0, eq).trim()
                val value = part.substring(eq + 1).trim()
                if (name.isNotEmpty() && value.isNotEmpty() && !merged.containsKey(name)) {
                    merged[name] = value
                }
            }
        }
        return merged.entries.joinToString("; ") { (k, v) -> "$k=$v" }
    }

    /**
     * Sorts WebStorage (`localStorage` / `sessionStorage`) entries so token/auth/session/JWT keys
     * appear at the top for 1-tap extraction across any SPA provider portal.
     */
    fun rankStorageEntries(entries: List<Pair<String, String>>): List<Pair<String, String>> {
        val priorityKeywords = listOf(
            "access_token", "accesstoken", "refresh_token", "refreshtoken",
            "id_token", "auth_token", "token", "jwt", "session", "auth", "cookie", "credential", "apikey", "api_key",
        )
        fun score(key: String, value: String): Int {
            val lk = key.lowercase()
            val lv = value.trim()
            var s = 0
            for ((idx, kw) in priorityKeywords.withIndex()) {
                if (lk == kw) s += 200 - idx
                else if (lk.contains(kw)) s += 100 - idx
            }
            // JWT-shaped values (eyJ...) get a strong boost regardless of key name
            if (lv.startsWith("eyJ") && lv.count { it == '.' } >= 2) s += 150
            return s
        }
        return entries
            .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
            .sortedWith(compareByDescending<Pair<String, String>> { score(it.first, it.second) }.thenBy { it.first })
    }
}
