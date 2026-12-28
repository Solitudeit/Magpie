package com.magpie.android.core

import com.magpie.android.api.CallerKeyDto
import com.magpie.android.api.MagpieApiClient
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LanGuardTest {
    private lateinit var server: MockWebServer
    private lateinit var api: MagpieApiClient
    private lateinit var guard: LanGuard

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("").toString().trimEnd('/')
        api = MagpieApiClient(
            baseUrlProvider = { baseUrl },
            cookieHeaderProvider = { "magpie_web_${server.port}=0123456789abcdef0123456789abcdef" },
            gatewayBaseUrlProvider = { baseUrl },
        )
        guard = LanGuard(api)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun downgradesToLoopbackOnStartupWhenLanPersistedButZeroActiveKeys() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"keys":[{"id":"k1","name":"Disabled","off":true,"masked":"mgp_***"}]}""",
            ),
        )
        server.enqueue(MockResponse().setBody("""{"lan":false,"port":3425}"""))

        val result = guard.ensureSafeLanOnStartup(persistedLanEnabled = true)

        assertFalse(result.lanActive)
        assertNotNull(result.warning)

        val keysReq = server.takeRequest()
        assertEquals("/api/caller-keys", keysReq.path)

        val lanReq = server.takeRequest()
        assertEquals("/api/settings/lan", lanReq.path)
        assertTrue(lanReq.body.readUtf8().contains(""""on":false"""))
    }

    @Test
    fun keepsLanEnabledOnStartupWhenActiveKeyExists() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"keys":[{"id":"k1","name":"Primary","off":false,"masked":"mgp_***"}]}""",
            ),
        )
        server.enqueue(MockResponse().setBody("""{"lan":true,"port":3425}"""))

        val result = guard.ensureSafeLanOnStartup(persistedLanEnabled = true)

        assertTrue(result.lanActive)
        assertNull(result.warning)

        server.takeRequest() // /api/caller-keys
        val lanReq = server.takeRequest()
        assertEquals("/api/settings/lan", lanReq.path)
        assertTrue(lanReq.body.readUtf8().contains(""""on":true"""))
    }

    @Test
    fun autoCreatesKeyWhenEnablingLanWithNoActiveKeys() = runTest {
        server.enqueue(MockResponse().setBody("""{"keys":[]}"""))
        server.enqueue(
            MockResponse().setBody(
                """{"keys":[{"id":"k-new","name":"LAN Gateway","off":false,"masked":"mgp_***"}],"secret":"mgp_live_secret_123"}""",
            ),
        )
        server.enqueue(MockResponse().setBody("""{"lan":true,"port":3425}"""))

        val result = guard.enableLanSafely()

        assertTrue(result.lanActive)
        assertEquals("mgp_live_secret_123", result.createdKeySecret)

        assertEquals("/api/caller-keys", server.takeRequest().path)
        val addKeyReq = server.takeRequest()
        assertEquals("/api/caller-keys/add-key", addKeyReq.path)
        val lanReq = server.takeRequest()
        assertEquals("/api/settings/lan", lanReq.path)
        assertTrue(lanReq.body.readUtf8().contains(""""on":true"""))
    }

    @Test
    fun blocksDisablingLastActiveKeyWhileLanEnabled() {
        val singleActive = listOf(
            CallerKeyDto(id = "k1", name = "Primary", off = false),
            CallerKeyDto(id = "k2", name = "Disabled", off = true),
            CallerKeyDto(id = "k3", name = "BrowserOnly", off = false, browser = true),
        )

        assertFalse(guard.canDisableOrRemoveKey(singleActive, "k1", lanEnabled = true))
        assertTrue(guard.canDisableOrRemoveKey(singleActive, "k2", lanEnabled = true))
        assertTrue(guard.canDisableOrRemoveKey(singleActive, "k1", lanEnabled = false))

        val twoActive = singleActive + CallerKeyDto(id = "k4", name = "Secondary", off = false)
        assertTrue(guard.canDisableOrRemoveKey(twoActive, "k1", lanEnabled = true))
    }
}
