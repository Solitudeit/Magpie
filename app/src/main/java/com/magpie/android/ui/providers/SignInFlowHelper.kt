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
}
