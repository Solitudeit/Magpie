package com.magpie.android.ui.common

import android.util.Base64

data class ResolvedBrandIcon(
    val assetFileName: String,
    val isMonochrome: Boolean,
) {
    val assetUri: String get() = "file:///android_asset/brand-icons/$assetFileName"
}

object BrandIconResolver {
    // Built-in OAuth subscription icons matching upstream yetone/magpie SUBS (internal/gui/assets/app.js).
    private val BUILTIN_OAUTH_ICONS: Map<String, String> = mapOf(
        "codex" to "openai",
        "chatgpt" to "openai",
        "chatgpt-api" to "openai",
        "copilot" to "githubcopilot",
        "github-copilot" to "githubcopilot",
        "gemini" to "geminicli-color",
        "gemini-cli" to "geminicli-color",
        "claude" to "claude-color",
        "mistral" to "mistral-color",
        "opencode" to "opencode",
    )

    // Monochrome SVGs in upstream that omit currentColor (e.g. solid #000 fill), which would turn
    // invisible on dark tiles unless tinted like upstream's toneCheck().
    private val DARK_INK_SVG_ASSETS: Set<String> = setOf(
        "stepfun-color.svg",
    )

    private val ALIASES: Map<String, List<String>> = mapOf(
        "codex" to listOf("openai", "codex-color"),
        "chatgpt" to listOf("openai", "codex-color"),
        "chatgpt-api" to listOf("openai"),
        "openai" to listOf("openai"),
        "copilot" to listOf("githubcopilot", "copilot-color"),
        "github-copilot" to listOf("githubcopilot", "copilot-color"),
        "gemini" to listOf("gemini-color", "geminicli-color"),
        "gemini-cli" to listOf("geminicli-color", "gemini-color"),
        "claude" to listOf("claude-color", "claudecode-color", "anthropic"),
        "claude-code" to listOf("claudecode-color", "claude-color"),
        "anthropic" to listOf("claude-color", "anthropic"),
        "mistral" to listOf("mistral-color"),
        "mistral-vibe" to listOf("mistral-color"),
        "opencode" to listOf("opencode"),
        "opencode-go" to listOf("opencode"),
        "opencode-zen" to listOf("opencode"),
        "opencode-zen-free" to listOf("opencode"),
        "cursor" to listOf("cursor"),
        "grok" to listOf("xai", "grok"),
        "xai" to listOf("xai", "grok"),
        "kiro" to listOf("kiro-color"),
        "devin" to listOf("devin"),
        "factory" to listOf("factory"),
        "zcode" to listOf("zcode"),
        "qoder" to listOf("qoder"),
        "qoder-cn" to listOf("qoder"),
        "qoder-team" to listOf("qoder"),
        "qwenwork" to listOf("qoder", "qwen-color"),
        "qwenwork-enterprise" to listOf("qoder", "qwen-color"),
        "workbuddy" to listOf("workbuddy-color"),
        "workbuddy-ai" to listOf("workbuddy-color"),
        "zed" to listOf("zed"),
        "mimo-app" to listOf("mimocode", "xiaomimimo"),
        "mimo" to listOf("mimocode", "xiaomimimo"),
        "xiaomi" to listOf("mimocode", "xiaomimimo"),
        "commandcode-plan" to listOf("commandcode"),
        "commandcode" to listOf("commandcode"),
        "deepseek" to listOf("deepseek-color"),
        "openrouter" to listOf("openrouter"),
        "kimi" to listOf("kimi", "moonshot"),
        "kimi-code" to listOf("kimi", "moonshot"),
        "kimi-code-cn" to listOf("kimi", "moonshot"),
        "kimi-work" to listOf("kimi", "moonshot"),
        "moonshot" to listOf("kimi", "moonshot"),
        "moonshot-cn" to listOf("kimi", "moonshot"),
        "zhipu" to listOf("zhipu-color", "chatglm-color"),
        "glm" to listOf("zhipu-color", "chatglm-color"),
        "bigmodel" to listOf("zhipu-color"),
        "zai" to listOf("zai", "zhipu-color"),
        "minimax" to listOf("minimax-color"),
        "minimax-cn" to listOf("minimax-color"),
        "minimax-code" to listOf("minimax-color"),
        "minimax-code-global" to listOf("minimax-color"),
        "minimax-design" to listOf("minimax-color"),
        "minimax-design-global" to listOf("minimax-color"),
        "qwen" to listOf("qwen-color", "bailian-color"),
        "qwen-cn" to listOf("qwen-color", "bailian-color"),
        "qwen-token-plan" to listOf("qwen-color", "bailian-color"),
        "qwen-token-plan-cookie" to listOf("qwen-color", "bailian-color"),
        "qwencloud" to listOf("qwen-color", "bailian-color"),
        "qwencloud-token-plan" to listOf("qwen-color", "bailian-color"),
        "qwen-decision" to listOf("qwen-color", "bailian-color"),
        "dashscope" to listOf("bailian-color", "qwen-color"),
        "bailian" to listOf("bailian-color", "alibaba-color"),
        "bailian-token-plan" to listOf("bailian-color", "alibaba-color"),
        "bailian-decision" to listOf("bailian-color", "alibaba-color"),
        "alibaba" to listOf("alibaba-color"),
        "alibaba-token-plan" to listOf("bailian-color", "alibaba-color"),
        "doubao" to listOf("doubao-color", "volcengine-color"),
        "doubao-work" to listOf("doubao-color", "volcengine-color"),
        "volcengine" to listOf("volcengine-color", "doubao-color"),
        "volcengine-decision" to listOf("volcengine-color", "doubao-color"),
        "ark" to listOf("volcengine-color", "doubao-color"),
        "siliconflow" to listOf("siliconcloud-color"),
        "siliconcloud" to listOf("siliconcloud-color"),
        "groq" to listOf("groq"),
        "ollama" to listOf("ollama"),
        "ollama-cloud" to listOf("ollama"),
        "lmstudio" to listOf("lmstudio"),
        "omlx" to listOf("omlx"),
        "gpustack" to listOf("gpustack"),
        "mlx-serve" to listOf("mlx-serve"),
        "llamacpp" to listOf("llamacpp"),
        "strata" to listOf("strata"),
        "magpie" to listOf("magpie"),
        "nvidia" to listOf("nvidia-color"),
        "perplexity" to listOf("perplexity-color"),
        "perplexity-decision" to listOf("perplexity-color"),
        "together" to listOf("together-color"),
        "fireworks" to listOf("fireworks-color"),
        "fireworks-nexus" to listOf("fireworks-color"),
        "cohere" to listOf("cohere-color"),
        "huggingface" to listOf("huggingface-color"),
        "cerebras" to listOf("cerebras"),
        "sambanova" to listOf("sambanova-color"),
        "deepinfra" to listOf("deepinfra-color"),
        "cloudflare" to listOf("cloudflare-color"),
        "cloudflare-jev" to listOf("cloudflare-color"),
        "cloudflare-workers-ai" to listOf("cloudflare-color"),
        "vercel" to listOf("vercel"),
        "vercel-jev" to listOf("vercel"),
        "v0" to listOf("vercel"),
        "vercel-v0" to listOf("vercel"),
        "google" to listOf("gemini-color", "google-color"),
        "google-ai-plan" to listOf("gemini-color"),
        "gemini-web" to listOf("gemini-color", "google-color"),
        "gemini-decision" to listOf("gemini-color", "google-color"),
        "vertex" to listOf("vertexai-color", "googlecloud-color"),
        "gcp" to listOf("googlecloud-color", "google-color"),
        "gcp-ai" to listOf("googlecloud-color", "google-color"),
        "azure" to listOf("azure-color", "azureai-color"),
        "tencent" to listOf("tencentcloud-color", "tencent-color"),
        "tencent-cloud" to listOf("tencentcloud-color", "tencent-color"),
        "hunyuan" to listOf("hunyuan-color"),
        "huaweicloud" to listOf("huaweicloud-color", "huawei-color"),
        "baidu" to listOf("baiducloud-color", "baidu-color"),
        "baidu-qianfan" to listOf("baiducloud-color", "baidu-color"),
        "wenxin" to listOf("wenxin-color"),
        "comate" to listOf("baidu-color", "wenxin-color"),
        "stepfun" to listOf("stepfun", "stepfun-color"),
        "stepfun-cn" to listOf("stepfun", "stepfun-color"),
        "stepfun-studio" to listOf("stepfun", "stepfun-color"),
        "stepcode" to listOf("stepfun", "stepfun-color"),
        "yi" to listOf("yi", "zeroone"),
        "baichuan" to listOf("baichuan-color"),
        "spark" to listOf("spark-color"),
        "xfyun" to listOf("spark-color"),
        "xfyun-maas" to listOf("spark-color"),
        "xfyun-coding" to listOf("spark-color"),
        "xfyun-token" to listOf("spark-color"),
        "novita" to listOf("novita-color"),
        "ppio" to listOf("ppio-color"),
        "modelscope" to listOf("modelscope-color"),
        "302ai" to listOf("ai302-color"),
        "aihubmix" to listOf("aihubmix-color"),
        "pipellm" to listOf("pipellm-color"),
        "cherryin" to listOf("cherryin-color"),
        "yylx" to listOf("yylx"),
        "aigocode" to listOf("aigocode"),
        "typesafe" to listOf("typesafe"),
        "aiand" to listOf("aiand"),
        "gmicloud" to listOf("gmicloud"),
        "nebius" to listOf("nebius"),
        "synthetic" to listOf("synthetic"),
        "teleai" to listOf("teleai-color"),
        "meta" to listOf("meta-color", "metaai-color"),
        "nous" to listOf("nousresearch"),
        "nous-portal" to listOf("nousresearch"),
        "poe" to listOf("poe"),
        "windsurf" to listOf("windsurf"),
        "trae" to listOf("trae"),
        "trae-cn" to listOf("trae"),
        "trae-global" to listOf("trae"),
        "antigravity" to listOf("antigravity-color"),
        "agy" to listOf("antigravity-color"),
        "agy-cli" to listOf("antigravity-color"),
        "agy-tui" to listOf("antigravity-color"),
        "kilo" to listOf("kilo", "kilocode"),
        "openai-decisions" to listOf("openai"),
        "bedrock" to listOf("bedrock-color", "aws"),
        "bedrock-mantle" to listOf("bedrock-color", "aws"),
        "bedrock-sso" to listOf("bedrock-color", "aws"),
        "aws-quick" to listOf("aws"),
        "sensenova" to listOf("sensenova-color"),
        "sensenova-token-plan" to listOf("sensenova-color"),
        "deveco" to listOf("deveco-color"),
        "atomcode" to listOf("atomcode"),
        "catpaw" to listOf("catpaw"),
        "cline" to listOf("cline"),
        "clinepass" to listOf("cline"),
        "longcat" to listOf("longcat"),
        "voyage" to listOf("voyage-color"),
    )

    fun iconHintForBuiltInAgent(agent: String): String {
        val key = agent.trim().lowercase()
        return BUILTIN_OAUTH_ICONS[key] ?: agent
    }

    fun isExplicitImageIcon(iconHint: String): Boolean =
        extractCoreIconFileName(iconHint) != null ||
            iconHint.trim().startsWith("data:image/", ignoreCase = true) ||
            isRemoteUrl(iconHint)

    fun isLikelyRasterIconHint(iconHint: String): Boolean {
        val trimmed = iconHint.trim().lowercase()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("data:image/")) {
            return !trimmed.startsWith("data:image/svg+xml")
        }
        val path = trimmed.substringBefore('?').substringBefore('#')
        return path.endsWith(".png") ||
            path.endsWith(".jpg") ||
            path.endsWith(".jpeg") ||
            path.endsWith(".webp") ||
            path.endsWith(".ico") ||
            path.endsWith(".gif")
    }

    fun resolve(
        iconHint: String,
        idHint: String,
        availableAssets: Set<String>,
    ): ResolvedBrandIcon? {
        if (availableAssets.isEmpty()) return null
        val candidates = linkedSetOf<String>()

        fun addCandidate(raw: String) {
            var cleaned = raw.trim().lowercase()
            if (cleaned.isEmpty() || cleaned == "generic") return
            if (cleaned.startsWith("https://") || cleaned.startsWith("http://") || cleaned.startsWith("data:")) {
                return
            }
            // Allow matching bundled icons even when wrapped in file:, /api/icons/, or assets/icons/
            cleaned = cleaned
                .removePrefix("file:")
                .removePrefix("/api/icons/")
                .removePrefix("assets/icons/")
                .removePrefix("icons/")
                .substringAfterLast('/')
                .removeSuffix(".svg")
                .removeSuffix(".png")
                .removePrefix("magpie-plugin-")
                .removePrefix("plugin-")
                .trim()
            if (cleaned.isEmpty() || cleaned == "generic" || cleaned.contains(':')) {
                return
            }
            ALIASES[cleaned]?.forEach { candidates.add(it) }
            candidates.add(cleaned)

            val suffixes = listOf(
                "-cn", "-intl", "-global", "-plan", "-app", "-coding", "-code",
                "-api", "-free", "-pro", "-web", "-cli", "-relay", "-proxy",
                "-token", "-sso", "-ai", "-work",
            )
            var stripped = cleaned
            for (suffix in suffixes) {
                if (stripped.endsWith(suffix) && stripped.length > suffix.length + 2) {
                    stripped = stripped.removeSuffix(suffix)
                    ALIASES[stripped]?.forEach { candidates.add(it) }
                    candidates.add(stripped)
                }
            }
            val head = cleaned.substringBefore(' ').substringBefore('-').substringBefore('_')
            if (head != cleaned && head.length >= 3) {
                ALIASES[head]?.forEach { candidates.add(it) }
                candidates.add(head)
            }
        }

        // Preserve explicit upstream bundled names verbatim before alias/fallback guesses.
        val normalizedIconHint = iconHint.trim().lowercase()
            .removePrefix("assets/icons/")
            .removePrefix("icons/")
            .substringAfterLast('/')
            .removeSuffix(".svg")
            .removeSuffix(".png")
            .trim()
        if (normalizedIconHint.isNotEmpty() &&
            normalizedIconHint != "generic" &&
            !isExplicitImageIcon(iconHint) &&
            !normalizedIconHint.contains(':')
        ) {
            if ("$normalizedIconHint.svg" in availableAssets) {
                val fileName = "$normalizedIconHint.svg"
                return ResolvedBrandIcon(
                    assetFileName = fileName,
                    isMonochrome = !normalizedIconHint.endsWith("-color") || fileName in DARK_INK_SVG_ASSETS,
                )
            }
            if ("$normalizedIconHint.png" in availableAssets) {
                return ResolvedBrandIcon(
                    assetFileName = "$normalizedIconHint.png",
                    isMonochrome = false,
                )
            }
        }

        addCandidate(iconHint)
        addCandidate(idHint)

        for (name in candidates) {
            // 1. Exact SVG name first so upstream marks like "stepfun" or "openai" are never
            // overridden by a different sibling variant.
            if ("$name.svg" in availableAssets) {
                val fileName = "$name.svg"
                return ResolvedBrandIcon(
                    assetFileName = fileName,
                    isMonochrome = !name.endsWith("-color") || fileName in DARK_INK_SVG_ASSETS,
                )
            }
            // 2. Exact PNG icon (e.g. "zcode" -> "zcode.png")
            if ("$name.png" in availableAssets) {
                return ResolvedBrandIcon(
                    assetFileName = "$name.png",
                    isMonochrome = false,
                )
            }
            // 3. Color SVG fallback when only a "-color" asset exists (e.g. "deepseek" -> "deepseek-color.svg")
            if (!name.endsWith("-color") && "$name-color.svg" in availableAssets) {
                val fileName = "$name-color.svg"
                return ResolvedBrandIcon(
                    assetFileName = fileName,
                    isMonochrome = fileName in DARK_INK_SVG_ASSETS,
                )
            }
        }
        return null
    }

    fun isRemoteUrl(iconHint: String): Boolean {
        val trimmed = iconHint.trim().lowercase()
        return trimmed.startsWith("https://") || trimmed.startsWith("http://")
    }

    fun extractCoreIconFileName(iconHint: String): String? {
        val trimmed = iconHint.trim()
        return when {
            trimmed.startsWith("file:", ignoreCase = true) ->
                trimmed.substring(5).trim().takeIf { it.isNotEmpty() && !it.contains('/') }
            trimmed.startsWith("/api/icons/") ->
                trimmed.removePrefix("/api/icons/").trim().takeIf { it.isNotEmpty() && !it.contains('/') }
            else -> null
        }
    }

    fun decodeDataImageBytes(iconHint: String): ByteArray? {
        val trimmed = iconHint.trim()
        if (!trimmed.startsWith("data:image/", ignoreCase = true)) return null
        val comma = trimmed.indexOf(',')
        if (comma <= 0 || comma >= trimmed.lastIndex) return null
        val meta = trimmed.substring(0, comma).lowercase()
        val body = trimmed.substring(comma + 1)
        return runCatching {
            if (meta.contains(";base64")) {
                Base64.decode(body, Base64.DEFAULT)
            } else {
                java.net.URLDecoder.decode(body, "UTF-8").toByteArray(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    fun isLikelyMonochromeSvgBytes(bytes: ByteArray): Boolean {
        val text = runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull() ?: return false
        val lower = text.lowercase()
        if (!lower.contains("<svg")) return false
        return lower.contains("currentcolor") && !lower.contains("lineargradient")
    }

    fun monogramFor(displayName: String, idHint: String): String {
        val src = displayName.trim().ifBlank { idHint.trim() }
        if (src.isEmpty()) return "M"
        val first = src.first()
        if (first.code in 0x4E00..0x9FFF) {
            return first.toString()
        }
        val words = src.split(' ', '-', '_', '/').filter { it.isNotBlank() }
        return when {
            words.size >= 2 -> "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
            src.length >= 2 -> src.take(2).uppercase()
            else -> src.uppercase()
        }
    }
}
