package com.magpie.android.ui.common

object MagpieMessageLocalizer {

    fun localizeCheckinOutcome(outcome: String): String = when (outcome.trim().lowercase()) {
        "claimed" -> "簽到成功"
        "done", "already", "ok", "checked" -> "今日已簽"
        "ineligible" -> "不符合條件"
        "inactive" -> "暫無活動"
        "captcha" -> "需驗證碼"
        "own-app" -> "限原 App 簽到"
        "failed" -> "簽到失敗"
        "" -> "待簽到"
        else -> outcome
    }

    fun isCheckinSucceeded(outcome: String): Boolean =
        outcome.trim().lowercase() in setOf("claimed", "done", "already", "ok", "checked")

    fun localizeQuotaWindowLabel(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "額度"
        val lower = trimmed.lowercase()
        return when {
            lower == "5 hours" || lower == "5h" -> "5 小時額度"
            lower == "24 hours" || lower == "daily" || lower == "1 day" || lower == "day" -> "每日額度"
            lower == "7 days" || lower == "weekly" || lower == "week" -> "每週額度"
            lower == "30 days" || lower == "monthly" || lower == "month" -> "每月額度"
            lower == "session" -> "目前工作階段"
            lower == "credits" || lower == "credit" -> "積分額度"
            lower == "balance" -> "帳戶餘額"
            lower == "unlimited" -> "無上限"
            lower.endsWith(" hours") -> "${trimmed.substringBefore(' ')} 小時額度"
            lower.endsWith(" days") -> "${trimmed.substringBefore(' ')} 天額度"
            else -> trimmed
        }
    }

    data class PluginMethodDisplay(
        val title: String,
        val subtitle: String,
    )

    private enum class PluginMethodChannel {
        SMS,
        QR,
        DEVICE,
        COOKIE,
        API_KEY,
        CLI,
        TOKEN,
        BROWSER,
        OTHER,
    }

    private data class ParsedPluginMethod(
        val raw: String,
        val type: String,
        val isCjk: Boolean,
        val channel: PluginMethodChannel,
        val region: String?,
        val edition: String?,
        val flow: String?,
        val customTag: String?,
    )

    private val cnWordRegex = Regex("""\bcn\b""")
    private val intlWordRegex = Regex("""\bintl\b""")
    private val parenRegex = Regex("""\(([^)]+)\)""")
    private val genericParenWords = setOf(
        "browser", "oauth", "web", "web oauth", "browser oauth",
        "china", "cn", "global", "international", "intl",
        "enterprise", "business", "corp", "team", "personal", "individual",
        "manual", "manual code", "paste", "callback", "local", "headless",
        "api", "api key", "key", "cli", "token", "cookie", "qr", "qr code", "sms", "phone", "device",
    )

    private fun parsePluginMethod(rawLabel: String, type: String): ParsedPluginMethod {
        val trimmed = rawLabel.trim()
        val isCjk = trimmed.any { it.code in 0x4E00..0x9FFF }
        val lower = trimmed.lowercase()
        val channel = when {
            lower.contains("sms") || lower.contains("phone") || lower.contains("mobile") -> PluginMethodChannel.SMS
            lower.contains("qr") -> PluginMethodChannel.QR
            lower.contains("device") -> PluginMethodChannel.DEVICE
            lower.contains("cookie") -> PluginMethodChannel.COOKIE
            lower.contains("api key") || lower == "api" || type.equals("api", ignoreCase = true) -> PluginMethodChannel.API_KEY
            lower.contains("cli") -> PluginMethodChannel.CLI
            lower.contains("token") -> PluginMethodChannel.TOKEN
            lower.contains("browser") || lower.contains("oauth") || lower.contains("web") -> PluginMethodChannel.BROWSER
            else -> PluginMethodChannel.OTHER
        }
        val region = when {
            lower.contains("china") || cnWordRegex.containsMatchIn(lower) -> "國內站"
            lower.contains("global") || lower.contains("international") || intlWordRegex.containsMatchIn(lower) -> "國際站"
            else -> null
        }
        val edition = when {
            lower.contains("enterprise") || lower.contains("business") || lower.contains("corp") -> "企業帳號"
            lower.contains("team") -> "團隊帳號"
            lower.contains("personal") || lower.contains("individual") -> "個人帳號"
            else -> null
        }
        val flow = when {
            lower.contains("manual") || lower.contains("paste") || lower.contains("callback") -> "手動貼碼登入"
            lower.contains("local") -> "本機授權"
            lower.contains("headless") -> "無頭模式"
            else -> null
        }
        val paren = parenRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        val customTag = paren?.takeIf { it.isNotBlank() && it.lowercase() !in genericParenWords }

        return ParsedPluginMethod(
            raw = trimmed,
            type = type,
            isCjk = isCjk,
            channel = channel,
            region = region,
            edition = edition,
            flow = flow,
            customTag = customTag,
        )
    }

    private fun defaultChannelTitle(channel: PluginMethodChannel, rawFallback: String): String = when (channel) {
        PluginMethodChannel.SMS -> "手機簡訊驗證碼登入"
        PluginMethodChannel.QR -> "掃碼登入"
        PluginMethodChannel.DEVICE -> "裝置驗證碼登入"
        PluginMethodChannel.COOKIE -> "Cookie 登入"
        PluginMethodChannel.API_KEY -> "API 金鑰登入"
        PluginMethodChannel.CLI -> "沿用 CLI 登入憑證"
        PluginMethodChannel.TOKEN -> "授權權杖登入"
        PluginMethodChannel.BROWSER -> "瀏覽器授權登入"
        PluginMethodChannel.OTHER -> rawFallback.ifBlank { "授權登入" }
    }

    /**
     * Context-aware localization for a provider's login methods list.
     * When multiple methods share the same login channel (e.g., two browser OAuth methods),
     * the distinguishing account/edition/region becomes the primary title instead of
     * repeating "瀏覽器授權登入", and the channel explanation moves cleanly to the Chinese subtitle.
     */
    fun localizePluginMethods(
        methods: List<Pair<String, String>>,
        providerName: String = "",
    ): List<PluginMethodDisplay> {
        if (methods.isEmpty()) return emptyList()
        val parsed = methods.map { (raw, type) -> parsePluginMethod(raw, type) }
        val channelCounts = parsed.groupingBy { it.channel }.eachCount()

        val providerLower = providerName.trim().lowercase()
        val providerHasCn = providerLower.contains("china") ||
            cnWordRegex.containsMatchIn(providerLower) ||
            providerName.contains("國內")
        val providerHasGlobal = providerLower.contains("global") ||
            providerLower.contains("international") ||
            intlWordRegex.containsMatchIn(providerLower) ||
            providerName.contains("國際")
        val distinctRegions = parsed.mapNotNull { it.region }.distinct()

        fun isRegionRedundant(region: String?): Boolean {
            if (region == null) return true
            if (distinctRegions.size > 1) return false
            return (region == "國內站" && providerHasCn) || (region == "國際站" && providerHasGlobal)
        }

        val initialDisplays = parsed.mapIndexed { idx, item ->
            val sharedChannel = (channelCounts[item.channel] ?: 0) > 1
            val hasEnterpriseSibling = parsed.any { other ->
                other !== item &&
                    other.channel == item.channel &&
                    other.region == item.region &&
                    (other.edition == "企業帳號" || other.edition == "團隊帳號")
            }
            val effectiveEdition = item.edition ?: if (
                sharedChannel &&
                hasEnterpriseSibling &&
                item.flow == null &&
                item.customTag == null
            ) {
                "個人帳號"
            } else {
                null
            }
            val visibleRegion = item.region.takeUnless { isRegionRedundant(it) }

            val title = when {
                item.isCjk -> item.raw
                sharedChannel -> when {
                    item.flow != null ->
                        if (visibleRegion != null) "$visibleRegion · ${item.flow}" else item.flow
                    effectiveEdition != null ->
                        if (visibleRegion != null) "$visibleRegion · $effectiveEdition" else effectiveEdition
                    visibleRegion != null -> "${visibleRegion}帳號"
                    item.customTag != null ->
                        if (item.channel == PluginMethodChannel.BROWSER) "${item.customTag} 帳號" else item.customTag
                    else -> defaultChannelTitle(item.channel, item.raw)
                }
                else -> when {
                    item.flow != null -> item.flow
                    effectiveEdition != null -> effectiveEdition
                    item.customTag != null && item.channel == PluginMethodChannel.BROWSER -> "${item.customTag} 帳號"
                    else -> defaultChannelTitle(item.channel, item.raw)
                }
            }

            val subtitle = when (item.channel) {
                PluginMethodChannel.BROWSER -> when {
                    item.flow == "手動貼碼登入" -> "於瀏覽器授權後貼上回呼碼"
                    effectiveEdition == "企業帳號" -> "透過瀏覽器授權登入（企業／團隊租戶）"
                    effectiveEdition == "團隊帳號" -> "透過瀏覽器授權登入（團隊空間）"
                    title == "瀏覽器授權登入" -> "在瀏覽器完成帳號授權"
                    else -> "透過瀏覽器授權登入"
                }
                PluginMethodChannel.API_KEY -> "輸入平台 API Key 完成認證"
                PluginMethodChannel.SMS -> "透過手機簡訊驗證碼完成登入"
                PluginMethodChannel.QR -> "使用官方 App 掃描 QR Code 完成授權"
                PluginMethodChannel.DEVICE -> "輸入裝置驗證碼完成授權"
                PluginMethodChannel.CLI -> "直接沿用本機 CLI 登入憑證"
                PluginMethodChannel.TOKEN -> "貼上授權權杖（Token）完成登入"
                PluginMethodChannel.COOKIE -> "匯入登入 Cookie 完成授權"
                PluginMethodChannel.OTHER -> if (item.type.equals("api", ignoreCase = true)) {
                    "輸入平台 API Key 完成認證"
                } else {
                    "依插件指引完成授權驗證"
                }
            }

            PluginMethodDisplay(title = title, subtitle = subtitle)
        }

        val titleCounts = initialDisplays.groupingBy { it.title }.eachCount()
        return initialDisplays.mapIndexed { idx, display ->
            if ((titleCounts[display.title] ?: 0) > 1) {
                val raw = parsed[idx].raw
                val disambiguated = if (raw.isNotEmpty() && raw != display.title) {
                    "${display.title}（$raw）"
                } else {
                    "${display.title} #${idx + 1}"
                }
                display.copy(title = disambiguated)
            } else {
                display
            }
        }
    }

    fun localizePluginMethodLabel(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "授權登入"
        // If it already contains CJK characters, keep upstream's localized label as-is.
        if (trimmed.any { it.code in 0x4E00..0x9FFF }) return trimmed
        val lower = trimmed.lowercase()

        // Exact / purely generic labels without extra qualifiers
        val exact = when (lower) {
            "oauth", "browser", "browser oauth", "web", "web oauth",
            "sign in with browser", "sign in with oauth", "login with browser",
            -> "瀏覽器授權登入"
            "device", "device code", "device flow" -> "裝置驗證碼登入"
            "sms", "phone", "mobile", "phone sms", "sms code" -> "手機簡訊驗證碼登入"
            "api", "api key", "key" -> "API 金鑰登入"
            "cli" -> "沿用 CLI 登入憑證"
            "token" -> "匯入授權權杖（Token）"
            "cookie" -> "匯入 Cookie 登入"
            "qr", "qr code" -> "掃碼登入"
            else -> null
        }
        if (exact != null) return exact

        val base = when {
            lower.contains("sms") || lower.contains("phone") || lower.contains("mobile") -> "手機簡訊驗證碼登入"
            lower.contains("qr") -> "掃碼登入"
            lower.contains("device") -> "裝置驗證碼登入"
            lower.contains("cookie") -> "Cookie 登入"
            lower.contains("api key") || lower == "api" -> "API 金鑰登入"
            lower.contains("cli") -> "沿用 CLI 登入憑證"
            lower.contains("token") -> "授權權杖登入"
            lower.contains("browser") || lower.contains("oauth") || lower.contains("web") -> "瀏覽器授權登入"
            else -> return trimmed
        }

        // Preserve any distinguishing qualifier (region, plan/edition, manual flow, etc.)
        // so two different OAuth/browser methods never collapse to identical labels.
        val qualifierTokens = mutableListOf<String>()
        if (lower.contains("china") || Regex("""\bcn\b""").containsMatchIn(lower)) qualifierTokens += "國內站"
        if (lower.contains("global") || lower.contains("international") || Regex("""\bintl\b""").containsMatchIn(lower)) qualifierTokens += "國際站"
        if (lower.contains("enterprise") || lower.contains("business") || lower.contains("corp")) qualifierTokens += "企業版"
        if (lower.contains("team")) qualifierTokens += "團隊版"
        if (lower.contains("personal") || lower.contains("individual")) qualifierTokens += "個人版"
        if (lower.contains("manual") || lower.contains("paste") || lower.contains("callback")) qualifierTokens += "手動貼碼"
        if (lower.contains("local")) qualifierTokens += "本機"
        if (lower.contains("headless")) qualifierTokens += "無頭模式"

        if (qualifierTokens.isNotEmpty()) {
            return "$base（${qualifierTokens.distinct().joinToString(" · ")}）"
        }

        // If there is a parenthetical or extra text not matched above (e.g. "OAuth (Google)" or "Antigravity OAuth"),
        // keep the original text alongside the Chinese category so it remains unmistakable.
        val paren = Regex("""\(([^)]+)\)""").find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        if (!paren.isNullOrBlank()) {
            return "$base（$paren）"
        }
        return "$base · $trimmed"
    }

    fun localizePluginMethodSubtitle(rawLabel: String, type: String, localizedTitle: String): String {
        val cleanRaw = rawLabel.trim()
        if (cleanRaw.isNotEmpty() && !localizedTitle.contains(cleanRaw, ignoreCase = true) &&
            !cleanRaw.any { it.code in 0x4E00..0x9FFF }
        ) {
            return cleanRaw
        }
        return if (type.equals("api", ignoreCase = true)) {
            "輸入平台 API Key 完成認證"
        } else {
            "依插件指引完成授權驗證"
        }
    }

    fun localizeErrorOrHint(raw: String?, fallback: String = "操作失敗，請稍後重試"): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return fallback
        // Intercept misleading desktop-browser errors (e.g. plugins calling findBrowser() and
        // reusing their "install Chrome/Edge or import Cookie" message during check-in or usage)
        // before the generic CJK passthrough so Android users are never misled to re-import cookies.
        if (com.magpie.android.ui.providers.SignInFlowHelper.isDesktopEnvironmentError(text)) {
            return "此操作依賴電腦端 Chrome／Edge 或桌面客戶端，手機環境無法直接啟動（已登入的帳號與 Cookie 仍正常保存，無需重導）"
        }
        // Already mostly Chinese
        if (text.count { it.code in 0x4E00..0x9FFF } >= 4 &&
            !text.contains("UND_ERR_") &&
            !text.contains("circuit open")
        ) {
            return text
        }
        val lower = text.lowercase()
        return when {
            lower.contains("und_err_connect_timeout") || lower.contains("connect-timeout") ->
                "連線逾時（無法在時限內連上目標伺服器，請檢查網路、代理或手機省電設定）"
            lower.contains("circuit open") ->
                "目標節點剛發生連線逾時，熔斷保護暫停請求中，請稍候約 1 分鐘再試"
            lower.contains("connection refused") || lower.contains("econnrefused") ->
                "連線被拒絕（目標服務或埠號未開啟，請確認閘道運行狀態與埠號）"
            lower.contains("connection reset") || lower.contains("econnreset") ->
                "連線遭對方中斷，請檢查網路或代理設定後重試"
            lower.contains("context deadline exceeded") || lower.contains("timed out") || lower.contains("timeout") ->
                "請求逾時，上游伺服器回應過慢或網路不穩，請稍後再試"
            lower.contains("no such host") || lower.contains("enotfound") || lower.contains("eai_again") ->
                "無法解析伺服器網域（DNS 解析失敗），請檢查手機網路連線"
            lower.contains("unauthorized") || lower.contains("http 401") || lower.contains("invalid api key") ->
                "認證失敗（401）：API Key 無效或帳號授權已過期，請重新登入"
            lower.contains("forbidden") || lower.contains("http 403") ->
                "權限不足（403）：帳號無權存取此模型或受地區限制"
            lower.contains("rate limit") || lower.contains("too many requests") || lower.contains("http 429") ->
                "觸發頻率限制（429）：請求過於頻繁或額度暫時用盡，建議稍後再試或改用路由組切換"
            lower.contains("bad gateway") || lower.contains("http 502") ->
                "上游閘道錯誤（502）：無法從上游模型伺服器取得有效回應"
            lower.contains("service unavailable") || lower.contains("http 503") ->
                "服務暫時無法使用（503）：上游負載過高或暫時維護中"
            lower.contains("was found by magpie") ->
                "此為系統自動發現的路由組，請使用刪除／隱藏或關閉頂部的「自動發現路由組」"
            lower.contains("take it out first") ->
                "此路由組正被其他路由組引用，請先從引用它的路由組移除後再刪除"
            lower.contains("already exists") ->
                "名稱或項目已存在，請更換名稱後再試"
            lower.contains("address already in use") ->
                "埠號已被其他程式佔用，請更換其他埠號（例如 3426）"
            lower.contains("canceled") || lower.contains("cancelled") ->
                "操作已取消"
            lower.contains("captcha") ->
                "需要圖形驗證碼，請前往該平台官方 App 完成操作"
            lower.contains("own-app") || lower.contains("own app") ->
                "此平台限制只能在官方 App 內完成此操作"
            lower.contains("ineligible") ->
                "目前帳號不符合此活動或功能條件"
            lower.contains("no check-in event") || lower.contains("inactive") ->
                "該平台目前沒有進行中的簽到活動"
            lower.contains("one word of at most 120") ->
                "別名格式不符：必須為單一連續字串（不可含空白、* 或 re: 開頭，最多 120 字）"
            lower.contains("must differ from the model") ->
                "別名不可與原始「平台/模型 ID」完全相同，請輸入不同的名稱"
            lower.contains("may not use") && lower.contains("name it") ->
                "此閘道 API Key 的模型白名單尚未包含此模型，請先到設定開放權限"
            lower.contains("given once") ->
                "此別名已被其他模型佔用，請更換其他名稱"
            lower.contains("sharing key is the one magpie gives") ->
                "系統預設共用金鑰固定僅列對話模型；請先「新增金鑰」後，再為新金鑰開啟生圖／向量模型權限"
            lower.contains("a backup needs a passphrase") || lower.contains("sealing needs a passphrase") ->
                "請先設定備份密碼（還原時需輸入相同密碼）"
            lower.contains("wrong passphrase") || lower.contains("the file was changed") ->
                "備份密碼錯誤，或備份檔已損壞"
            lower.contains("no bark device key") ->
                "尚未設定 Bark Device Key，請先填入並儲存後再測試"
            lower.contains("proxy is in use") ->
                "此代理正被全域或某個平台使用中，請先取消使用後再刪除"
            lower.contains("key not found") ->
                "找不到該閘道 API Key（可能已被刪除），請重新整理後再試"
            lower.contains("eof") ->
                "與上游伺服器連線意外關閉，請重試"
            else -> text
        }
    }
}
