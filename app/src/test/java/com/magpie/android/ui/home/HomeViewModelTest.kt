package com.magpie.android.ui.home

import com.magpie.android.api.MagpieApiClient
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import com.magpie.android.core.LanGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var api: MagpieApiClient

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("").toString().trimEnd('/')
        api = MagpieApiClient(
            baseUrlProvider = { baseUrl },
            cookieHeaderProvider = { "magpie_web_${server.port}=0123456789abcdef0123456789abcdef" },
            gatewayBaseUrlProvider = { baseUrl },
            ioDispatcher = testDispatcher,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    @Test
    fun buildsExactEndpointUrlsForLoopbackAndLanModes() {
        val local = buildEndpointUrls(lanEnabled = false, lanIp = "192.168.1.25", gatewayPort = 3425)
        assertEquals("http://127.0.0.1:3425/v1", local.openAiBaseUrl)
        assertEquals("http://127.0.0.1:3425", local.anthropicBaseUrl)
        assertEquals("http://127.0.0.1:3425/v1beta", local.geminiBaseUrl)

        val lan = buildEndpointUrls(lanEnabled = true, lanIp = "192.168.1.25", gatewayPort = 3425)
        assertEquals("http://192.168.1.25:3425/v1", lan.openAiBaseUrl)
        assertEquals("http://192.168.1.25:3425", lan.anthropicBaseUrl)
        assertEquals("http://192.168.1.25:3425/v1beta", lan.geminiBaseUrl)
    }

    @Test
    fun toggleLanTrueUsesLanGuardAndPersistsPreference() = runTest(testDispatcher) {
        val keyCreated = AtomicBoolean(false)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/caller-keys" -> {
                    val keysJson = if (keyCreated.get()) {
                        """{"keys":[{"id":"k1","name":"Android LAN Gateway","off":false,"masked":"mgp_***"}]}"""
                    } else {
                        """{"keys":[]}"""
                    }
                    MockResponse().setBody(keysJson)
                }
                "/api/caller-keys/add-key" -> {
                    keyCreated.set(true)
                    MockResponse().setBody(
                        """{"keys":[{"id":"k1","name":"Android LAN Gateway","off":false,"masked":"mgp_***"}],"secret":"mgp_created_secret"}""",
                    )
                }
                "/api/settings/lan" -> MockResponse().setBody("""{"lan":true,"port":3425}""")
                "/api/groups" -> MockResponse().setBody("""{"groups":[],"models":[]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val runtimeFlow = MutableStateFlow(
            GatewayRuntimeState(status = GatewayStatus.RUNNING, gatewayPort = 3425, lanEnabled = false),
        )
        val lanIpFlow = MutableStateFlow<String?>("192.168.1.25")
        var persistedLan: Boolean? = null

        val vm = HomeViewModel(
            runtimeState = runtimeFlow,
            lanIpFlow = lanIpFlow,
            api = api,
            lanGuard = LanGuard(api),
            onStartService = {},
            onStopService = {},
            onPersistLan = { persistedLan = it },
            onUpdateRuntimeLan = { enabled, warning ->
                runtimeFlow.value = runtimeFlow.value.copy(lanEnabled = enabled, lanDowngradeWarning = warning)
            },
        )
        advanceUntilIdle()

        vm.toggleLan(true)
        advanceUntilIdle()

        assertEquals(true, persistedLan)
        assertTrue(vm.uiState.value.lanEnabled)
        assertEquals("mgp_created_secret", vm.uiState.value.revealedKeySecret)
        assertEquals("http://192.168.1.25:3425/v1", vm.uiState.value.endpoints.openAiBaseUrl)
    }

    @Test
    fun runQuickTestUpdatesLatencyAndReplyState() = runTest(testDispatcher) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/caller-keys" -> MockResponse().setBody("""{"keys":[]}""")
                "/api/groups" -> MockResponse().setBody("""{"groups":[],"models":[]}""")
                "/v1/chat/completions" -> MockResponse().setBody(
                    """{"id":"1","choices":[{"message":{"role":"assistant","content":"OK!"}}]}""",
                )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val runtimeFlow = MutableStateFlow(
            GatewayRuntimeState(status = GatewayStatus.RUNNING, gatewayPort = 3425),
        )
        val vm = HomeViewModel(
            runtimeState = runtimeFlow,
            lanIpFlow = MutableStateFlow(null),
            api = api,
            lanGuard = LanGuard(api),
            onStartService = {},
            onStopService = {},
            onPersistLan = {},
            onUpdateRuntimeLan = { _, _ -> },
        )
        advanceUntilIdle()

        vm.runQuickTest(modelId = "group/daily")
        advanceUntilIdle()

        val result = vm.uiState.value.quickTestResult
        assertFalse(vm.uiState.value.isTestingModel)
        assertTrue(result?.ok == true)
        assertEquals("OK!", result?.replyText)
    }

    @Test
    fun clearsStaleErrorAndDoesNotRefreshOnLanIpOnlyChange() = runTest(testDispatcher) {
        val callerKeyFetches = java.util.concurrent.atomic.AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/caller-keys" -> {
                    callerKeyFetches.incrementAndGet()
                    MockResponse().setBody("""{"keys":[]}""")
                }
                "/api/groups" -> MockResponse().setBody("""{"groups":[],"models":[]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val runtimeFlow = MutableStateFlow(
            GatewayRuntimeState(status = GatewayStatus.RUNNING, gatewayPort = 3425, lanEnabled = true),
        )
        val lanIpFlow = MutableStateFlow<String?>("192.168.1.10")
        val vm = HomeViewModel(
            runtimeState = runtimeFlow,
            lanIpFlow = lanIpFlow,
            api = api,
            lanGuard = LanGuard(api),
            onStartService = {},
            onStopService = {},
            onPersistLan = {},
            onUpdateRuntimeLan = { _, _ -> },
        )
        advanceUntilIdle()
        val initialFetches = callerKeyFetches.get()

        // Wi-Fi IP changes without status change -> updates URLs, must not trigger redundant API refresh
        lanIpFlow.value = "192.168.1.99"
        advanceUntilIdle()
        assertEquals("http://192.168.1.99:3425/v1", vm.uiState.value.endpoints.openAiBaseUrl)
        assertEquals(initialFetches, callerKeyFetches.get())

        // Stale UI error clears on service restart
        runtimeFlow.value = runtimeFlow.value.copy(status = GatewayStatus.STOPPED)
        advanceUntilIdle()
        vm.toggleLan(true) // sets errorMessage
        assertTrue(vm.uiState.value.errorMessage != null)
        runtimeFlow.value = runtimeFlow.value.copy(status = GatewayStatus.STARTING, errorMessage = null)
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.errorMessage)
    }

    @Test
    fun refreshLoadsActiveProvidersTodayUsageAndRequestPulse() = runTest(testDispatcher) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/api/caller-keys" -> MockResponse().setBody("""{"keys":[{"id":"k1","name":"Main","masked":"mp-***99"}]}""")
                    path == "/api/groups" -> MockResponse().setBody("""{"groups":[{"id":"daily","ref":"group/daily"}],"models":[{"id":"p1/m1"},{"id":"p2/m2"}]}""")
                    path.startsWith("/api/providers") -> MockResponse().setBody(
                        """{"providers":[{"id":"minimax-code","name":"MiniMax Code","icon":"minimax","off":false},{"id":"paused","name":"Paused","off":true}]}""",
                    )
                    path.startsWith("/api/usage/quotas") -> MockResponse().setBody(
                        """{"quotas":[{"provider":"minimax-code","name":"MiniMax Code","plan":"Coding","user":"demo-minimax","windows":[{"name":"5 hours","used":30,"remaining":70}]}]}""",
                    )
                    path.startsWith("/api/usage/requests") -> MockResponse().setBody(
                        """{"rows":[{"id":"r1","t":"2026-12-14T00:13:48Z","ms":4200,"ttft_ms":1500,"sent_ms":12,"out":180}]}""",
                    )
                    path.startsWith("/api/usage") -> MockResponse().setBody(
                        """{"calls":14,"input":12000,"output":3500}""",
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val runtimeFlow = MutableStateFlow(
            GatewayRuntimeState(status = GatewayStatus.RUNNING, gatewayPort = 3425),
        )
        val vm = HomeViewModel(
            runtimeState = runtimeFlow,
            lanIpFlow = MutableStateFlow(null),
            api = api,
            lanGuard = LanGuard(api),
            onStartService = {},
            onStopService = {},
            onPersistLan = {},
            onUpdateRuntimeLan = { _, _ -> },
        )
        advanceUntilIdle()

        val ui = vm.uiState.value
        assertEquals(1, ui.activeProviders.size)
        assertEquals("MiniMax Code", ui.activeProviders.first().name)
        assertEquals(14L, ui.todayCalls)
        assertEquals(15500L, ui.todayTokens)
        assertEquals(1500L, ui.avgTtftMs)
        assertEquals(12, ui.pulseBuckets.size)
        assertEquals(1, ui.quotas.size)
        assertEquals("last:24h", ui.selectedPeriod)

        vm.selectPeriod("7d")
        advanceUntilIdle()
        assertEquals("7d", vm.uiState.value.selectedPeriod)
    }
}
