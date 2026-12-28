package com.magpie.android.core

import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.SecureRandom

data class CoreLaunchConfig(
    val executablePath: String,
    val args: List<String>,
    val env: Map<String, String>,
    val managementPort: Int,
    val webKey: String,
    val gatewayPort: Int,
)

object CoreEnvironment {
    const val DEFAULT_GATEWAY_PORT = 3425
    const val DEFAULT_MANAGEMENT_PORT = 3430
    private const val LOOPBACK = "127.0.0.1"
    private const val BINARY_NAME = "libmagpie.so"
    private const val BUN_BINARY_NAME = "libbun.so"
    private val secureRandom = SecureRandom()

    fun buildLaunchConfig(
        nativeLibDir: File,
        filesDir: File,
        cacheDir: File,
        gatewayPort: Int,
        preferredMgmtPort: Int = DEFAULT_MANAGEMENT_PORT,
        systemHttpProxy: String? = null,
        portProber: (Int) -> Int = ::pickAvailableLoopbackPort,
        keyGenerator: () -> String = ::generateWebKey,
    ): CoreLaunchConfig {
        val homeDir = File(filesDir, "magpie/home").apply { mkdirs() }
        val configDir = File(filesDir, "magpie/config").apply { mkdirs() }
        val magpieCacheDir = File(cacheDir, "magpie/cache").apply { mkdirs() }
        val tmpDir = File(cacheDir, "magpie/tmp").apply { mkdirs() }

        val mgmtPort = portProber(preferredMgmtPort)
        val webKey = keyGenerator()

        val env = linkedMapOf(
            "HOME" to homeDir.absolutePath,
            "XDG_CONFIG_HOME" to configDir.absolutePath,
            "XDG_CACHE_HOME" to magpieCacheDir.absolutePath,
            "TMPDIR" to tmpDir.absolutePath,
            "MAGPIE_WEB_KEY" to webKey,
        )

        val bunBinary = File(nativeLibDir, BUN_BINARY_NAME)
        if (bunBinary.isFile) {
            env["MAGPIE_BUN"] = bunBinary.absolutePath
        }

        val normalizedProxy = systemHttpProxy?.trim().orEmpty()
        if (normalizedProxy.isNotEmpty()) {
            val noProxy = "127.0.0.1,localhost,::1,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16"
            env["HTTP_PROXY"] = normalizedProxy
            env["HTTPS_PROXY"] = normalizedProxy
            env["NO_PROXY"] = noProxy
            env["no_proxy"] = noProxy
        }

        return CoreLaunchConfig(
            executablePath = File(nativeLibDir, BINARY_NAME).absolutePath,
            args = listOf("web", "--addr", "$LOOPBACK:$mgmtPort", "--no-open", "--gateway"),
            env = env,
            managementPort = mgmtPort,
            webKey = webKey,
            gatewayPort = gatewayPort,
        )
    }

    fun generateWebKey(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        val sb = StringBuilder(32)
        for (b in bytes) {
            sb.append(String.format("%02x", b.toInt() and 0xff))
        }
        return sb.toString()
    }

    fun pickAvailableLoopbackPort(preferred: Int): Int {
        val loopback = InetAddress.getByName(LOOPBACK)
        if (preferred in 1024..65535) {
            try {
                ServerSocket(preferred, 1, loopback).use { socket ->
                    return socket.localPort
                }
            } catch (_: IOException) {
                // Preferred port is occupied; fall through to ephemeral port selection.
            }
        }
        ServerSocket(0, 1, loopback).use { socket ->
            return socket.localPort
        }
    }
}
