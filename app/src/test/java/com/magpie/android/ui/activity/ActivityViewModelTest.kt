package com.magpie.android.ui.activity

import com.magpie.android.api.CheckinAccountDto
import com.magpie.android.api.CheckinResultDto
import com.magpie.android.api.DynamicCheckinProviderDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.ProviderAccountDto
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.SettingsResponseDto
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModelTest {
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
    fun hidesCheckinChannelsForPluginsWithoutSignedInAccounts() {
        val settings = SettingsResponseDto(
            checkinPlugins = listOf(
                DynamicCheckinProviderDto(id = "workbuddy-ai", name = "WorkBuddy AI"),
                DynamicCheckinProviderDto(id = "minimax-code-global", name = "MiniMax Code"),
            ),
        )

        val without = ActivityViewModel.buildCheckinChannels(
            settings,
            listOf(ProviderItemDto(id = "workbuddy")),
        )
        assertEquals(emptyList<CheckinChannelItem>(), without)

        val with = ActivityViewModel.buildCheckinChannels(
            settings,
            listOf(
                ProviderItemDto(
                    id = "workbuddy-ai",
                    name = "WorkBuddy AI",
                    accounts = listOf(ProviderAccountDto(user = "me@example.com")),
                ),
            ),
        )
        assertEquals(listOf("workbuddy-ai"), with.map { it.providerId })
    }

    @Test
    fun loadsUsageSummaryQuotasAndFirstPageOfRequests() = runTest(testDispatcher) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/api/usage/quotas") -> MockResponse().setBody(
                        """[{"provider":"claude","name":"Claude","kind":"subscription","user":"me@example.com","windows":[{"label":"5h","used":40,"remaining":60}]}]""",
                    )
                    path.startsWith("/api/usage/requests") -> MockResponse().setBody(
                        """{"rows":[{"id":"r1","time":"10:00","model":"claude-sonnet","provider":"claude","account":"me","status":200,"durationMs":820}],"total":2,"hasMore":true}""",
                    )
                    path.startsWith("/api/usage") -> MockResponse().setBody(
                        """{"period":"24h","requests":42,"inputTokens":12000,"outputTokens":4000,"totalTokens":16000}""",
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ActivityViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        assertEquals(42L, vm.uiState.value.usage?.requests)
        assertEquals(1, vm.uiState.value.quotas.size)
        assertEquals(1, vm.uiState.value.requests.size)
        assertTrue(vm.uiState.value.hasMore)
    }

    @Test
    fun loadNextPageAppendsWithoutDuplicatingRows() = runTest(testDispatcher) {
        val seenPaths = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                seenPaths.add(path)
                return when {
                    path.startsWith("/api/usage/quotas") -> MockResponse().setBody("""[]""")
                    path.contains("offset=0") -> MockResponse().setBody(
                        """{"rows":[{"id":"r1","model":"m1","status":200},{"id":"r2","model":"m2","status":200}],"total":3,"hasMore":true}""",
                    )
                    path.contains("offset=50") -> MockResponse().setBody(
                        """{"rows":[{"id":"r2","model":"m2","status":200},{"id":"r3","model":"m3","status":429,"error":"rate limited"}],"total":3,"hasMore":false}""",
                    )
                    path.startsWith("/api/usage") -> MockResponse().setBody("""{"requests":3,"totalTokens":300}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ActivityViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        vm.loadNextPage()
        advanceUntilIdle()

        assertEquals(listOf("r1", "r2", "r3"), vm.uiState.value.requests.map { it.id })
        assertTrue(seenPaths.any { it.contains("offset=50") })
    }

    @Test
    fun periodSwitchResetsPaginationToOffsetZero() = runTest(testDispatcher) {
        val seenPaths = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                seenPaths.add(path)
                return when {
                    path.startsWith("/api/usage/quotas") -> MockResponse().setBody("""[]""")
                    path.startsWith("/api/usage/requests") && path.contains("period=7d") -> MockResponse().setBody(
                        """{"rows":[{"id":"week-1","model":"m7","status":200}],"total":1,"hasMore":false}""",
                    )
                    path.startsWith("/api/usage/requests") -> MockResponse().setBody(
                        """{"rows":[{"id":"day-1","model":"m1","status":200}],"total":100,"hasMore":true}""",
                    )
                    path.startsWith("/api/usage") -> MockResponse().setBody("""{"requests":10,"totalTokens":1000}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ActivityViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()
        assertEquals(listOf("day-1"), vm.uiState.value.requests.map { it.id })

        vm.selectPeriod("7d")
        advanceUntilIdle()

        assertEquals("7d", vm.uiState.value.selectedPeriod)
        assertEquals(listOf("week-1"), vm.uiState.value.requests.map { it.id })
        assertTrue(seenPaths.any { it.contains("period=7d") && it.contains("offset=0") })
    }

    @Test
    fun parsesRealUpstreamUsageQuotasAndRequestsAndPreservesPaginationOnAutoRefresh() = runTest(testDispatcher) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/api/usage/quotas") -> MockResponse().setBody(
                        """[{"provider":"codex","name":"ChatGPT","kind":"subscription","user":"me@example.com","windows":[{"name":"5 hours","used":40.0,"resetsAt":"2026-12-10T18:00:00Z"}]}]""",
                    )
                    path.contains("offset=0") -> MockResponse().setBody(
                        """{"offset":0,"total":52,"rows":[{"t":"2026-12-10T10:00:00Z","model":"gpt-5.2","req":"group/daily","provider":"codex","providerAccount":"me@example.com","status":200,"ms":820,"in":1000,"out":500,"err":""}]}""",
                    )
                    path.contains("offset=50") -> MockResponse().setBody(
                        """{"offset":50,"total":52,"rows":[{"t":"2026-12-10T09:50:00Z","model":"gpt-5.2","req":"group/daily","provider":"codex","providerAccount":"me@example.com","status":429,"ms":120,"in":100,"out":0,"err":"rate_limit_error"}]}""",
                    )
                    path.startsWith("/api/usage") -> MockResponse().setBody(
                        """{"period":"24h","calls":42,"input":12000,"output":4000,"cost":1.25}""",
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ActivityViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        assertEquals(42L, vm.uiState.value.usage?.calls)
        assertEquals(16_000L, vm.uiState.value.usage?.effectiveTotalTokens())
        assertEquals("5 hours", vm.uiState.value.quotas.first().windows.first().displayLabel())
        assertEquals(0.4f, vm.uiState.value.quotas.first().windows.first().usageFraction(), 0.001f)
        assertTrue(vm.uiState.value.hasMore)
        assertEquals(820L, vm.uiState.value.requests.first().durationMs)
        assertEquals("me@example.com", vm.uiState.value.requests.first().account)

        vm.loadNextPage()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.requests.size)
        assertEquals("rate_limit_error", vm.uiState.value.requests[1].error)

        // Periodic foreground refresh must not wipe paginated pages
        vm.refresh(preservePagination = true)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.requests.size)
    }

    @Test
    fun loadsCheckinChannelsTogglesAutoAndTriggersManualCheckin() = runTest(testDispatcher) {
        var qoderToggleBody: String? = null
        val triggeredPaths = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/api/settings" -> MockResponse().setBody(
                        """
                        {
                          "qoder": true,
                          "qoderCheckin": false,
                          "qoderCheckins": [{"user":"u@cn","day":"2026-12-10","outcome":"ok","credit":100,"streak":3}],
                          "checkinRelays": [
                            {"id":"my-relay","name":"My NewAPI","on":true,"checkins":[]}
                          ]
                        }
                        """.trimIndent(),
                    )
                    path == "/api/settings/qoder-checkin" -> {
                        qoderToggleBody = request.body.readUtf8()
                        MockResponse().setBody(
                            """{"qoder":true,"qoderCheckin":true,"checkinRelays":[{"id":"my-relay","name":"My NewAPI","on":true}]}""",
                        )
                    }
                    path == "/api/usage/qoder-checkin" -> {
                        triggeredPaths.add(path)
                        MockResponse().setBody("""[{"user":"u@cn","day":"2026-12-10","outcome":"claimed","credit":100,"streak":4}]""")
                    }
                    path == "/api/usage/relay-checkin" -> {
                        triggeredPaths.add(path)
                        MockResponse().setBody("""[{"user":"relay-user","day":"2026-12-10","outcome":"done"}]""")
                    }
                    path.startsWith("/api/usage/quotas") -> MockResponse().setBody("""[]""")
                    path.startsWith("/api/usage/requests") -> MockResponse().setBody("""{"rows":[],"total":0}""")
                    path.startsWith("/api/usage") -> MockResponse().setBody("""{"calls":0}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ActivityViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        assertEquals(listOf("qoder", "relay:my-relay"), vm.uiState.value.checkinChannels.map { it.key })

        val qoder = vm.uiState.value.checkinChannels.first { it.key == "qoder" }
        vm.toggleAutoCheckin(qoder, true)
        advanceUntilIdle()
        assertTrue(qoderToggleBody?.contains(""""on":true""") == true)
        assertTrue(vm.uiState.value.checkinChannels.first { it.key == "qoder" }.autoEnabled)

        vm.triggerAllCheckins()
        advanceUntilIdle()
        assertTrue(triggeredPaths.contains("/api/usage/qoder-checkin"))
        assertTrue(triggeredPaths.contains("/api/usage/relay-checkin"))
        assertTrue(vm.uiState.value.actionMessage?.contains("+100") == true)
    }

    @Test
    fun keepsPluginCheckinChannelWithPluginSuffixAndMapsDuplicateUserAccountsByKey() {
        val settings = SettingsResponseDto(
            checkinPlugins = listOf(
                DynamicCheckinProviderDto(
                    id = "kuku",
                    name = "百度庫庫 AI",
                    on = true,
                    checkins = listOf(
                        CheckinResultDto(user = "default", outcome = "claimed", credit = 50.0, by = "plugin:kuku"),
                    ),
                ),
            ),
            checkinAccounts = listOf(
                CheckinAccountDto(key = "kuku|kuku#a1", by = "plugin:kuku", user = "default", name = "主號", on = true),
                CheckinAccountDto(key = "kuku|kuku#b2", by = "plugin:kuku", user = "default", name = "副號", on = false),
            ),
        )
        val providers = listOf(
            ProviderItemDto(
                id = "kuku-plugin",
                name = "百度庫庫 AI",
                accounts = listOf(
                    ProviderAccountDto(user = "default", name = "主號", off = false),
                    ProviderAccountDto(user = "default", name = "副號", off = false),
                    ProviderAccountDto(user = "disabled", name = "停用號", off = true),
                ),
            ),
        )
        val quotas = listOf(
            QuotaItemDto(
                provider = "kuku-plugin",
                user = "default",
                checkinBy = "plugin:kuku",
                checkinKey = "kuku|kuku#a1",
                checkin = CheckinResultDto(user = "default", outcome = "claimed", credit = 50.0, day = "2026-12-30"),
            ),
            QuotaItemDto(
                provider = "kuku-plugin",
                user = "default",
                checkinBy = "plugin:kuku",
                checkinKey = "kuku|kuku#b2",
                checkin = CheckinResultDto(user = "default", outcome = "failed", msg = "expired", day = "2026-12-30"),
            ),
        )

        val channels = ActivityViewModel.buildCheckinChannels(settings, providers, quotas)
        assertEquals(1, channels.size)
        val ch = channels.first()
        assertEquals("plugin:kuku", ch.key)
        assertEquals(2, ch.accounts.size)
        assertEquals(1, ch.disabledAccountCount)
        assertEquals(2, ch.totalAccountCount)
        assertEquals(1, ch.checkedAccountCount)
        assertEquals("claimed", ch.accounts[0].latestRecord?.outcome)
        assertEquals("failed", ch.accounts[1].latestRecord?.outcome)
        assertEquals(false, ch.accounts[1].autoEnabled)
    }

    @Test
    fun checksInAllMultipleAccountsViaPerAccountEndpointAndReportsPartialFailure() = runTest(testDispatcher) {
        val checkedKeys = CopyOnWriteArrayList<String>()
        var toggledBody: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/api/settings" -> MockResponse().setBody(
                        """
                        {
                          "checkinPlugins": [
                            {"id":"kuku","name":"Kuku","on":true,"checkins":[]}
                          ],
                          "checkinAccounts": [
                            {"key":"kuku|a1","by":"plugin:kuku","user":"alice","name":"帳號一","on":true},
                            {"key":"kuku|a2","by":"plugin:kuku","user":"bob","name":"帳號二","on":true},
                            {"key":"kuku|a3","by":"plugin:kuku","user":"carol","name":"帳號三","on":false}
                          ]
                        }
                        """.trimIndent(),
                    )
                    path == "/api/usage/checkin-account" -> {
                        val body = request.body.readUtf8()
                        checkedKeys.add(body)
                        when {
                            body.contains("kuku|a1") -> MockResponse().setBody("""{"user":"alice","day":"2026-12-30","outcome":"claimed","credit":50,"streak":2}""")
                            body.contains("kuku|a2") -> MockResponse().setBody("""{"user":"bob","day":"2026-12-30","outcome":"claimed","credit":30,"streak":1}""")
                            else -> MockResponse().setBody("""{"user":"carol","day":"2026-12-30","outcome":"failed","msg":"need login"}""")
                        }
                    }
                    path == "/api/settings/checkin-account" -> {
                        toggledBody = request.body.readUtf8()
                        MockResponse().setBody(
                            """
                            {
                              "checkinPlugins": [{"id":"kuku","name":"Kuku","on":true,"checkins":[]}],
                              "checkinAccounts": [
                                {"key":"kuku|a1","by":"plugin:kuku","user":"alice","name":"帳號一","on":true},
                                {"key":"kuku|a2","by":"plugin:kuku","user":"bob","name":"帳號二","on":true},
                                {"key":"kuku|a3","by":"plugin:kuku","user":"carol","name":"帳號三","on":true}
                              ]
                            }
                            """.trimIndent(),
                        )
                    }
                    path.startsWith("/api/providers") -> MockResponse().setBody(
                        """{"providers":[{"id":"kuku","name":"Kuku","accounts":[{"user":"alice"},{"user":"bob"},{"user":"carol"}]}]}""",
                    )
                    path.startsWith("/api/usage/quotas") -> MockResponse().setBody("""[]""")
                    path.startsWith("/api/usage/requests") -> MockResponse().setBody("""{"rows":[],"total":0}""")
                    path.startsWith("/api/usage") -> MockResponse().setBody("""{"calls":0}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ActivityViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        val channel = vm.uiState.value.checkinChannels.single()
        assertEquals(3, channel.accounts.size)

        vm.triggerCheckin(channel)
        advanceUntilIdle()

        assertEquals(3, checkedKeys.size)
        assertTrue(checkedKeys.any { it.contains("kuku|a1") })
        assertTrue(checkedKeys.any { it.contains("kuku|a2") })
        assertTrue(checkedKeys.any { it.contains("kuku|a3") })
        val msg = vm.uiState.value.actionMessage.orEmpty()
        assertTrue("Expected partial summary with 2/3 and +80, got: $msg", msg.contains("2/3") && msg.contains("+80"))

        vm.toggleAccountAutoCheckin(channel, channel.accounts[2], true)
        advanceUntilIdle()
        val toggled = toggledBody
        assertTrue(toggled != null && toggled.contains("kuku|a3") && toggled.contains(""""on":true"""))
    }

    @Test
    fun hidesUnsignedInOrDisabledPlatformsEvenWhenSettingsFlagsOrCheckinAccountsExist() {
        val settings = SettingsResponseDto(
            workbuddy = true,
            trae = true,
            minimax = true,
            qoder = true,
            checkinPlugins = listOf(
                DynamicCheckinProviderDto(id = "kuku", name = "Kuku", on = true),
                DynamicCheckinProviderDto(id = "zcode", name = "ZCode", on = true),
            ),
            checkinAccounts = listOf(
                CheckinAccountDto(key = "kuku|stale", by = "plugin:kuku", user = "ghost", on = true),
                CheckinAccountDto(key = "zcode|ok", by = "plugin:zcode", user = "real@user", on = true),
            ),
        )
        val providers = listOf(
            // Built-ins with no active signed-in accounts or turned off
            ProviderItemDto(id = "workbuddy", accounts = emptyList()),
            ProviderItemDto(id = "trae-cn", off = true, accounts = listOf(ProviderAccountDto(user = "off-user"))),
            ProviderItemDto(id = "minimax-code", accounts = listOf(ProviderAccountDto(user = "disabled-acct", off = true))),
            ProviderItemDto(id = "qoder-cn", accounts = emptyList()),
            // Stale plugin not signed in
            ProviderItemDto(id = "kuku", accounts = emptyList()),
            // Only zcode actually has an active signed-in account
            ProviderItemDto(id = "zcode", accounts = listOf(ProviderAccountDto(user = "real@user", off = false))),
        )

        val channels = ActivityViewModel.buildCheckinChannels(settings, providers)
        assertEquals(listOf("plugin:zcode"), channels.map { it.key })
    }

    @Test
    fun clarifiesMisleadingDesktopBrowserCheckinErrorWithoutTellingUserToReimportCookie() {
        val summary = ActivityViewModel.formatCheckinOutcomeSummary(
            vendorName = "百度庫庫 AI",
            results = listOf(
                CheckinResultDto(
                    user = "me",
                    outcome = "failed",
                    msg = "库库网页登录需要本机 Chrome 或 Edge。请先安装其中一个浏览器，或选择手动导入 Cookie。",
                ),
            ),
        )
        assertTrue("Expected non-misleading desktop-browser check-in notice, got: $summary", summary.contains("帳號已保存") && summary.contains("無需重導"))
    }
}
