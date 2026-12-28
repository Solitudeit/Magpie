package com.magpie.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FrpcConfigStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `read and write config persists frpc toml cleanly`() {
        val store = FrpcConfigStore(tempFolder.root)
        assertEquals("", store.readConfig())

        val sample = FrpcConfigStore.defaultTemplate(gatewayPort = 4321)
        assertTrue(sample.contains("localPort = 4321"))
        store.writeConfig(sample)

        assertEquals(sample, store.readConfig())
        assertTrue(store.certsDir.exists())
    }

    @Test
    fun `validateConfig rejects empty or comments-only toml and accepts valid config`() {
        assertNotNull(FrpcConfigStore.validateConfig(""))
        assertNotNull(FrpcConfigStore.validateConfig("# only comments\n  # another\n"))
        assertNull(FrpcConfigStore.validateConfig("serverAddr = \"1.2.3.4\"\nserverPort = 7000\n"))
    }

    @Test
    fun `detectExternalStoragePaths finds sdcard and storage cert paths and ignores comments`() {
        val toml = """
            # transport.tls.certFile = "/sdcard/ignored.crt"
            serverAddr = "frp.example.com"
            transport.tls.certFile = "/sdcard/Download/certs/client.crt"
            plugin.keyPath = "/storage/emulated/0/certs/privkey.pem"
            other = "/data/user/0/com.magpie.android/files/frpc/certs/local.crt"
        """.trimIndent()

        val extPaths = FrpcConfigStore.detectExternalStoragePaths(toml)
        assertEquals(
            listOf("/sdcard/Download/certs/client.crt", "/storage/emulated/0/certs/privkey.pem"),
            extPaths,
        )

        val certPaths = FrpcConfigStore.detectCertificatePaths(toml)
        assertTrue(certPaths.contains("/sdcard/Download/certs/client.crt"))
        assertTrue(certPaths.contains("/storage/emulated/0/certs/privkey.pem"))
        assertTrue(certPaths.contains("/data/user/0/com.magpie.android/files/frpc/certs/local.crt"))
    }

    @Test
    fun `sanitizeLogLine masks auth tokens`() {
        val masked = FrpcConfigStore.sanitizeLogLine("auth.token = \"super-secret-123\" connected")
        assertTrue(masked.contains("***"))
        assertTrue(!masked.contains("super-secret-123"))
    }
}
