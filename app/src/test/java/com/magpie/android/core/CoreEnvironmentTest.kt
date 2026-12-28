package com.magpie.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket

class CoreEnvironmentTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun generates32CharLowerHexWebKey() {
        val k1 = CoreEnvironment.generateWebKey()
        val k2 = CoreEnvironment.generateWebKey()

        assertTrue("Expected 32-char lowercase hex key, got: $k1", k1.matches(Regex("^[0-9a-f]{32}$")))
        assertTrue("Expected 32-char lowercase hex key, got: $k2", k2.matches(Regex("^[0-9a-f]{32}$")))
        assertNotEquals(k1, k2)
    }

    @Test
    fun isolatesAllSandboxPathsInsideFilesAndCacheDirs() {
        val nativeLibDir = tempFolder.newFolder("jni")
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")

        val config = CoreEnvironment.buildLaunchConfig(
            nativeLibDir = nativeLibDir,
            filesDir = filesDir,
            cacheDir = cacheDir,
            gatewayPort = 3425,
            portProber = { 3430 },
            keyGenerator = { "0123456789abcdef0123456789abcdef" },
        )

        val expectedHome = File(filesDir, "magpie/home")
        val expectedConfig = File(filesDir, "magpie/config")
        val expectedCache = File(cacheDir, "magpie/cache")
        val expectedTmp = File(cacheDir, "magpie/tmp")

        assertEquals(File(nativeLibDir, "libmagpie.so").absolutePath, config.executablePath)
        assertEquals(expectedHome.absolutePath, config.env["HOME"])
        assertEquals(expectedConfig.absolutePath, config.env["XDG_CONFIG_HOME"])
        assertEquals(expectedCache.absolutePath, config.env["XDG_CACHE_HOME"])
        assertEquals(expectedTmp.absolutePath, config.env["TMPDIR"])
        assertTrue(expectedHome.isDirectory)
        assertTrue(expectedConfig.isDirectory)
        assertTrue(expectedCache.isDirectory)
        assertTrue(expectedTmp.isDirectory)
        assertEquals("0123456789abcdef0123456789abcdef", config.env["MAGPIE_WEB_KEY"])
        assertFalse(
            "MAGPIE_ADDR must be omitted so Magpie can bind 0.0.0.0 for LAN and accept live port updates",
            config.env.containsKey("MAGPIE_ADDR"),
        )
        assertEquals(3425, config.gatewayPort)
        assertFalse(config.env.containsKey("MAGPIE_BUN"))
    }

    @Test
    fun wiresMagpieBunEnvWhenLibBunExistsInNativeLibDir() {
        val nativeLibDir = tempFolder.newFolder("jni-bun")
        val bunFile = File(nativeLibDir, "libbun.so").apply { writeText("bun") }
        val filesDir = tempFolder.newFolder("files-bun")
        val cacheDir = tempFolder.newFolder("cache-bun")

        val config = CoreEnvironment.buildLaunchConfig(
            nativeLibDir = nativeLibDir,
            filesDir = filesDir,
            cacheDir = cacheDir,
            gatewayPort = 3425,
            portProber = { 3430 },
            keyGenerator = { "0123456789abcdef0123456789abcdef" },
        )

        assertEquals(bunFile.absolutePath, config.env["MAGPIE_BUN"])
    }

    @Test
    fun fallsBackWhenPreferredManagementPortIsOccupied() {
        val nativeLibDir = tempFolder.newFolder("jni")
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")

        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { occupied ->
            val occupiedPort = occupied.localPort
            val config = CoreEnvironment.buildLaunchConfig(
                nativeLibDir = nativeLibDir,
                filesDir = filesDir,
                cacheDir = cacheDir,
                gatewayPort = 3425,
                preferredMgmtPort = occupiedPort,
                keyGenerator = { "abcdef0123456789abcdef0123456789" },
            )

            assertNotEquals(occupiedPort, config.managementPort)
            assertTrue(config.managementPort in 1024..65535)
            assertEquals(
                listOf("web", "--addr", "127.0.0.1:${config.managementPort}", "--no-open", "--gateway"),
                config.args,
            )
        }
    }

    @Test
    fun forwardsSystemProxyWithLoopbackNoProxy() {
        val nativeLibDir = tempFolder.newFolder("jni")
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")

        val config = CoreEnvironment.buildLaunchConfig(
            nativeLibDir = nativeLibDir,
            filesDir = filesDir,
            cacheDir = cacheDir,
            gatewayPort = 3425,
            systemHttpProxy = "http://127.0.0.1:7890",
            portProber = { 3430 },
            keyGenerator = { "0123456789abcdef0123456789abcdef" },
        )

        assertEquals("http://127.0.0.1:7890", config.env["HTTP_PROXY"])
        assertEquals("http://127.0.0.1:7890", config.env["HTTPS_PROXY"])
        assertEquals("127.0.0.1,localhost,::1,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16", config.env["NO_PROXY"])
        assertEquals(config.env["NO_PROXY"], config.env["no_proxy"])
    }

    @Test
    fun omitsProxyVarsWhenSystemProxyIsBlank() {
        val nativeLibDir = tempFolder.newFolder("jni")
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")

        val config = CoreEnvironment.buildLaunchConfig(
            nativeLibDir = nativeLibDir,
            filesDir = filesDir,
            cacheDir = cacheDir,
            gatewayPort = 3425,
            systemHttpProxy = "   ",
            portProber = { 3430 },
            keyGenerator = { "0123456789abcdef0123456789abcdef" },
        )

        assertFalse(config.env.containsKey("HTTP_PROXY"))
        assertFalse(config.env.containsKey("HTTPS_PROXY"))
        assertNull(config.env["HTTP_PROXY"])
    }
}
