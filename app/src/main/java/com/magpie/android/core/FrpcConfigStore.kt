package com.magpie.android.core

import java.io.File

class FrpcConfigStore(private val rootDir: File) {
    val configDir: File = File(rootDir, "frpc")
    val certsDir: File = File(configDir, "certs")
    val configFile: File = File(configDir, "frpc.toml")

    fun ensureDirs() {
        configDir.mkdirs()
        certsDir.mkdirs()
    }

    fun readConfig(): String {
        ensureDirs()
        if (!configFile.exists()) return ""
        return runCatching { configFile.readText(Charsets.UTF_8) }.getOrDefault("")
    }

    fun writeConfig(content: String) {
        ensureDirs()
        val tmp = File(configDir, "frpc.toml.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(configFile)) {
            configFile.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private val EXTERNAL_PATH_REGEX = Regex(
            pattern = """["']?((?:/sdcard|/storage/emulated/\d+|/storage/[A-Za-z0-9._-]+|/mnt/sdcard)[^"'\r\n\s]*)["']?""",
            option = RegexOption.IGNORE_CASE,
        )
        private val CERT_FIELD_REGEX = Regex(
            pattern = """(?i)^\s*(?:[a-z0-9_.]*(?:certFile|keyFile|trustedCaFile|crtPath|keyPath|tlsCertFile|tlsKeyFile|caFile))\s*=\s*["']([^"']+)["']""",
        )
        private val CERT_EXT_REGEX = Regex(
            pattern = """(?i)\.(?:pem|crt|cer|key|p12|pfx|jks)$""",
        )
        private val QUOTED_CERT_PATH_REGEX = Regex(
            pattern = """["'](/[^"'\r\n]+\.(?:pem|crt|cer|key|p12|pfx|jks))["']""",
            option = RegexOption.IGNORE_CASE,
        )

        fun defaultTemplate(gatewayPort: Int = CoreEnvironment.DEFAULT_GATEWAY_PORT): String =
            """
            |# Magpie 內建 FRPC 設定範本（TOML 格式）
            |# 請將伺服器位址、埠號與 Token 改為您自己的 frps 資訊
            |serverAddr = "your-frps.example.com"
            |serverPort = 7000
            |
            |auth.method = "token"
            |auth.token = "your-secret-token"
            |
            |[[proxies]]
            |name = "magpie-gateway"
            |type = "tcp"
            |localIP = "127.0.0.1"
            |localPort = $gatewayPort
            |remotePort = 13425
            |
            |# 若使用 HTTPS 憑證（例如 https2http 插件或 TLS 憑證路徑），
            |# 請先在本頁開啟「所有檔案存取權限」，即可直接填寫 /sdcard/... 憑證路徑。
            """.trimMargin() + "\n"

        /**
         * Returns non-null localized validation error when config cannot be started.
         * Keeps validation intentionally permissive so advanced frp TOML/INI features always pass.
         */
        fun validateConfig(content: String): String? {
            val activeLines = content
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith(";") }
                .toList()
            if (activeLines.isEmpty()) {
                return "frpc.toml 內容為空，請先填入您的 FRP 設定"
            }
            return null
        }

        /**
         * Detects paths in frpc.toml that reside on shared Android external storage
         * (e.g. /sdcard/... or /storage/emulated/0/...) or reference local TLS/HTTPS cert files
         * outside app-private storage, which require MANAGE_EXTERNAL_STORAGE on Android 11+.
         */
        fun detectExternalStoragePaths(content: String): List<String> {
            val found = LinkedHashSet<String>()
            content.lineSequence().forEach { rawLine ->
                val line = stripInlineComment(rawLine).trim()
                if (line.isEmpty()) return@forEach

                EXTERNAL_PATH_REGEX.findAll(line).forEach { m ->
                    val path = m.groupValues[1].trim()
                    if (path.isNotEmpty()) found.add(path)
                }
                CERT_FIELD_REGEX.find(line)?.let { m ->
                    val path = m.groupValues[1].trim()
                    if (isSharedExternalPath(path)) {
                        found.add(path)
                    }
                }
            }
            return found.toList()
        }

        /**
         * Detects any certificate/key file paths referenced in frpc.toml (both external and app-private).
         */
        fun detectCertificatePaths(content: String): List<String> {
            val found = LinkedHashSet<String>()
            content.lineSequence().forEach { rawLine ->
                val line = stripInlineComment(rawLine).trim()
                if (line.isEmpty()) return@forEach
                CERT_FIELD_REGEX.find(line)?.let { m ->
                    val path = m.groupValues[1].trim()
                    if (path.isNotEmpty()) found.add(path)
                }
                EXTERNAL_PATH_REGEX.findAll(line).forEach { m ->
                    val path = m.groupValues[1].trim()
                    if (CERT_EXT_REGEX.containsMatchIn(path)) {
                        found.add(path)
                    }
                }
                QUOTED_CERT_PATH_REGEX.findAll(line).forEach { m ->
                    val path = m.groupValues[1].trim()
                    if (path.isNotEmpty()) found.add(path)
                }
            }
            return found.toList()
        }

        fun isSharedExternalPath(path: String): Boolean {
            val lower = path.lowercase()
            return lower.startsWith("/sdcard/") ||
                lower.startsWith("/storage/emulated/") ||
                lower.startsWith("/storage/") ||
                lower.startsWith("/mnt/sdcard/")
        }

        fun sanitizeLogLine(line: String): String {
            return line
                .replace(Regex("""(?i)(token\s*[=:]\s*["']?)([^\s"',}]+)"""), "$1***")
                .replace(Regex("""(?i)(privilege_key\s*[=:]\s*["']?)([^\s"',}]+)"""), "$1***")
        }

        private fun stripInlineComment(line: String): String {
            var inSingle = false
            var inDouble = false
            for (i in line.indices) {
                val c = line[i]
                when {
                    c == '\'' && !inDouble -> inSingle = !inSingle
                    c == '"' && !inSingle -> inDouble = !inDouble
                    c == '#' && !inSingle && !inDouble -> return line.substring(0, i)
                }
            }
            return line
        }
    }
}
