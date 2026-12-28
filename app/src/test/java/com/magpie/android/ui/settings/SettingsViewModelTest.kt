package com.magpie.android.ui.settings

import com.magpie.android.api.MagpieApiClient
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import com.magpie.android.core.LanGuard
import com.magpie.android.data.UserSettings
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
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
    fun rejectsInvalidPortOutside1024To65535() = runTest(testDispatcher) {
        val seenPaths = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seenPaths.add(request.path.orEmpty())
                return MockResponse().setBody("""{"keys":[]}""")
            }
        }

        val vm = SettingsViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            logsFlow = MutableStateFlow(emptyList()),
            userSettingsFlow = MutableStateFlow(UserSettings()),
            api = api,
            lanGuard = LanGuard(api),
            onSavePort = {},
            onUpdateRuntimePort = {},
            onSaveBootAutoStart = {},
            onSaveLanKeepAliveLock = {},
            noticesLoader = { "MIT License" },
            coreVersionLoader = { "v0.1.6068" },
        )
        advanceUntilIdle()
        seenPaths.clear()

        vm.updateGatewayPort(80)
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(seenPaths.isEmpty())

        vm.updateGatewayPort(70000)
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(seenPaths.isEmpty())
    }

    @Test
    fun blocksDisablingOrDeletingLastActiveKeyWhileLanEnabled() = runTest(testDispatcher) {
        val seenPaths = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seenPaths.add(request.path.orEmpty())
                return when (request.path) {
                    "/api/caller-keys" -> MockResponse().setBody(
                        """{"keys":[{"id":"only-key","name":"Primary","off":false,"masked":"mgp_***"}]}""",
                    )
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }

        val vm = SettingsViewModel(
            runtimeState = MutableStateFlow(
                GatewayRuntimeState(status = GatewayStatus.RUNNING, lanEnabled = true),
            ),
            logsFlow = MutableStateFlow(emptyList()),
            userSettingsFlow = MutableStateFlow(UserSettings(lanEnabled = true)),
            api = api,
            lanGuard = LanGuard(api),
            onSavePort = {},
            onUpdateRuntimePort = {},
            onSaveBootAutoStart = {},
            onSaveLanKeepAliveLock = {},
            noticesLoader = { "MIT" },
            coreVersionLoader = { "v0.1.6068" },
        )
        advanceUntilIdle()
        seenPaths.clear()

        vm.toggleCallerKey("only-key", enabled = false)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.errorMessage?.contains("最後一組") == true)
        assertTrue(seenPaths.isEmpty())

        vm.deleteCallerKey("only-key")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.errorMessage?.contains("最後一組") == true)
        assertTrue(seenPaths.isEmpty())
    }

    @Test
    fun addAndRotateCallerKeyReturnsFreshSecretOnce() = runTest(testDispatcher) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/caller-keys" -> MockResponse().setBody("""{"keys":[]}""")
                "/api/caller-keys/add-key" -> MockResponse().setBody(
                    """{"keys":[{"id":"k1","name":"Laptop","off":false,"masked":"mgp_1***"}],"secret":"mgp_fresh_add"}""",
                )
                "/api/caller-keys/rotate-key" -> MockResponse().setBody(
                    """{"keys":[{"id":"k1","name":"Laptop","off":false,"masked":"mgp_2***"}],"secret":"mgp_fresh_rot"}""",
                )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = SettingsViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            logsFlow = MutableStateFlow(emptyList()),
            userSettingsFlow = MutableStateFlow(UserSettings()),
            api = api,
            lanGuard = LanGuard(api),
            onSavePort = {},
            onUpdateRuntimePort = {},
            onSaveBootAutoStart = {},
            onSaveLanKeepAliveLock = {},
            noticesLoader = { "MIT" },
            coreVersionLoader = { "v0.1.6068" },
        )
        advanceUntilIdle()

        vm.addCallerKey("Laptop")
        advanceUntilIdle()
        assertEquals("mgp_fresh_add", vm.uiState.value.freshSecret)

        vm.rotateCallerKey("k1")
        advanceUntilIdle()
        assertEquals("mgp_fresh_rot", vm.uiState.value.freshSecret)
    }

    @Test
    fun updatesBootAutoStartAndLanKeepAlivePreferences() = runTest(testDispatcher) {
        val settingsFlow = MutableStateFlow(UserSettings(bootAutoStart = false, lanKeepAliveLock = true, floatingNavBar = false))
        var savedBoot: Boolean? = null
        var savedLock: Boolean? = null
        var savedFloating: Boolean? = null

        val vm = SettingsViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.STOPPED)),
            logsFlow = MutableStateFlow(emptyList()),
            userSettingsFlow = settingsFlow,
            api = api,
            lanGuard = LanGuard(api),
            onSavePort = {},
            onUpdateRuntimePort = {},
            onSaveBootAutoStart = {
                savedBoot = it
                settingsFlow.value = settingsFlow.value.copy(bootAutoStart = it)
            },
            onSaveLanKeepAliveLock = {
                savedLock = it
                settingsFlow.value = settingsFlow.value.copy(lanKeepAliveLock = it)
            },
            onSaveFloatingNavBar = {
                savedFloating = it
                settingsFlow.value = settingsFlow.value.copy(floatingNavBar = it)
            },
            noticesLoader = { "MIT" },
            coreVersionLoader = { "v0.1.6068" },
        )
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.floatingNavBar)

        vm.setBootAutoStart(true)
        vm.setLanKeepAliveLock(false)
        vm.setFloatingNavBar(true)
        advanceUntilIdle()

        assertEquals(true, savedBoot)
        assertEquals(false, savedLock)
        assertEquals(true, savedFloating)
        assertEquals(true, vm.uiState.value.bootAutoStart)
        assertEquals(false, vm.uiState.value.lanKeepAliveLock)
        assertEquals(true, vm.uiState.value.floatingNavBar)
    }

    @Test
    fun loadNoticesPopulatesAllThreeLicenseDocumentsAndClearsCleanly() = runTest(testDispatcher) {
        val vm = SettingsViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.STOPPED)),
            logsFlow = MutableStateFlow(emptyList()),
            userSettingsFlow = MutableStateFlow(UserSettings()),
            api = api,
            lanGuard = LanGuard(api),
            onSavePort = {},
            onUpdateRuntimePort = {},
            onSaveBootAutoStart = {},
            onSaveLanKeepAliveLock = {},
            noticesLoader = { "Temml 0.14.1" },
            noticeSummaryLoader = { "3-layer NOTICE (MIT + LGPL-2.1)" },
            shellLicenseLoader = { "MIT License\nCopyright (c) 2026 Solitude" },
            coreVersionLoader = { "v0.1.7006" },
        )
        advanceUntilIdle()
        assertEquals("v0.1.7006", vm.uiState.value.coreVersion)

        vm.loadNotices()
        val docs = vm.uiState.value.licenseDocuments
        assertNotNull(docs)
        assertEquals("3-layer NOTICE (MIT + LGPL-2.1)", docs?.noticeText)
        assertTrue(docs?.shellLicenseText?.contains("Solitude") == true)
        assertEquals("Temml 0.14.1", docs?.thirdPartyNoticesText)

        vm.clearNotices()
        assertEquals(null, vm.uiState.value.licenseDocuments)
    }

    @Test
    fun updateCorsOriginsParsesMultilineAndSavesToCore() = runTest(testDispatcher) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/caller-keys" -> MockResponse().setBody("""{"keys":[]}""")
                "/api/settings" -> MockResponse().setBody("""{"port":3425,"corsOrigins":[]}""")
                "/api/settings/cors" -> MockResponse().setBody(
                    """{"port":3425,"corsOrigins":["https://web.chatboxai.app","http://127.0.0.1:*"]}""",
                )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = SettingsViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            logsFlow = MutableStateFlow(emptyList()),
            userSettingsFlow = MutableStateFlow(UserSettings()),
            api = api,
            lanGuard = LanGuard(api),
            onSavePort = {},
            onUpdateRuntimePort = {},
            onSaveBootAutoStart = {},
            onSaveLanKeepAliveLock = {},
            noticesLoader = { "MIT" },
            coreVersionLoader = { "v0.1.7006" },
        )
        advanceUntilIdle()

        vm.updateCorsOrigins("https://web.chatboxai.app\nhttp://127.0.0.1:*")
        advanceUntilIdle()

        assertEquals(
            listOf("https://web.chatboxai.app", "http://127.0.0.1:*"),
            vm.uiState.value.corsOrigins,
        )
        assertTrue(vm.uiState.value.actionMessage?.contains("2 條 CORS") == true)
    }
}
