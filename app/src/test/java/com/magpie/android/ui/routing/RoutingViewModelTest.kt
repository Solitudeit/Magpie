package com.magpie.android.ui.routing

import com.magpie.android.api.GroupsResponseDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.ModelRefDto
import com.magpie.android.api.ProviderAccountDto
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.QuotaWindowDto
import com.magpie.android.api.RoutingRuleDto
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
class RoutingViewModelTest {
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
    fun aiPicksTheBestReasoningModelAndKeepsOnlyKnownPinnedMembers() {
        val groups = GroupsResponseDto(
            models = listOf(
                ModelRefDto(id = "pa/pa-flash", name = "Flash", provider = "pa", providerName = "PA"),
                ModelRefDto(id = "pa/pa-opus", name = "Opus", provider = "pa", providerName = "PA"),
                ModelRefDto(id = "pa/pa-image", name = "Image", provider = "pa", providerName = "PA"),
                ModelRefDto(id = "pb/pb-gpt5", name = "GPT-5", provider = "pb", providerName = "PB"),
            ),
        )
        val providers = listOf(
            ProviderItemDto(
                id = "pa",
                name = "PA",
                accounts = listOf(
                    ProviderAccountDto(id = "a", user = "low@example.com"),
                    ProviderAccountDto(id = "b", user = "high@example.com"),
                ),
            ),
            ProviderItemDto(
                id = "pb",
                name = "PB",
                accounts = listOf(ProviderAccountDto(id = "c", user = "pb@example.com")),
            ),
        )
        val quotas = listOf(
            QuotaItemDto(
                provider = "pa",
                user = "low@example.com",
                windows = listOf(QuotaWindowDto(name = "daily", used = 90.0, remaining = 10.0)),
            ),
            QuotaItemDto(
                provider = "pa",
                user = "high@example.com",
                windows = listOf(QuotaWindowDto(name = "daily", used = 10.0, remaining = 90.0)),
            ),
        )

        assertEquals("pa/pa-opus", RoutingViewModel.pickAiModel(groups.models))

        val reply = """
            ```json
            {"groups":[{"id":"ai-pa-7","name":"PA 智能路由","routing":"order","members":[
              "pa/pa-opus#low@example.com",
              "pa/pa-opus#high@example.com",
              "pa/pa-opus#ghost@example.com",
              "pa/pa-image#high@example.com"
            ]}]}
            ```
        """.trimIndent()

        val proposals = RoutingViewModel.parseAiGroups(reply, groups, providers, quotas)

        assertEquals(1, proposals.size)
        assertEquals("ai-pa", proposals[0].id)
        assertEquals("PA AI 路由", proposals[0].name)
        assertEquals(
            listOf(
                "pa/pa-opus#high@example.com",
                "pa/pa-opus#low@example.com",
            ),
            proposals[0].members,
        )
    }

    @Test
    fun staleAiGroupsAreTheOldDuplicatesAndDroppedPlatforms() {
        val providers = listOf(
            ProviderItemDto(id = "pa", name = "PA"),
            ProviderItemDto(id = "pb", name = "PB"),
        )

        val stale = RoutingViewModel.staleAiGroupIds(
            existingIds = listOf(
                "ai-pa",
                "ai-pa-2",
                "ai-pa-3",
                "ai-pb-2",
                "user-pa",
                "ai-custom",
            ),
            providers = providers,
            keepIds = setOf("ai-pa", "ai-pb"),
        )

        assertEquals(listOf("ai-pa-2", "ai-pa-3", "ai-pb-2"), stale)
    }

    @Test
    fun expandsEachModelByQuotaOrderedAccounts() {
        val providers = listOf(
            ProviderItemDto(
                id = "workbuddy",
                name = "WorkBuddy",
                accounts = listOf(
                    ProviderAccountDto(id = "a", user = "low@example.com"),
                    ProviderAccountDto(id = "b", user = "high@example.com"),
                ),
            ),
        )
        val quotas = listOf(
            QuotaItemDto(
                provider = "workbuddy",
                user = "low@example.com",
                windows = listOf(QuotaWindowDto(name = "daily", used = 90.0, remaining = 10.0)),
            ),
            QuotaItemDto(
                provider = "workbuddy",
                user = "high@example.com",
                windows = listOf(QuotaWindowDto(name = "daily", used = 10.0, remaining = 90.0)),
            ),
        )

        val result = RoutingViewModel.buildQuotaOrderedMembers(
            members = listOf("workbuddy/model-a", "workbuddy/model-b"),
            providers = providers,
            quotas = quotas,
        )

        assertEquals(
            listOf(
                "workbuddy/model-a#high@example.com",
                "workbuddy/model-a#low@example.com",
                "workbuddy/model-b#high@example.com",
                "workbuddy/model-b#low@example.com",
            ),
            result,
        )
    }

    @Test
    fun loadsRoutingGroupsAndAvailableModels() = runTest(testDispatcher) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/groups" -> MockResponse().setBody(
                    """
                    {
                      "groups": [
                        {"id":"daily","name":"Daily Coding","routing":"smart","members":["claude/sonnet","deepseek/chat"],"disabled":false}
                      ],
                      "models": [
                        {"id":"claude/sonnet","name":"Claude Sonnet","provider":"claude","providerName":"Claude"},
                        {"id":"deepseek/chat","name":"DeepSeek Chat","provider":"deepseek","providerName":"DeepSeek"}
                      ]
                    }
                    """.trimIndent(),
                )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = RoutingViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.groups.size)
        assertEquals("daily", vm.uiState.value.groups.first().id)
        assertEquals("smart", vm.uiState.value.groups.first().routing)
        assertEquals(2, vm.uiState.value.availableModels.size)
    }

    @Test
    fun saveGroupPostsExactStrategyAndOrderedMembers() = runTest(testDispatcher) {
        val saveBodies = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/groups" -> MockResponse().setBody("""{"groups":[],"models":[]}""")
                "/api/groups/save" -> {
                    saveBodies.add(request.body.readUtf8())
                    MockResponse().setBody("""{"groups":[],"models":[]}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = RoutingViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        listOf("order", "rotate", "smart").forEach { strategy ->
            vm.saveGroup(
                id = "coding-$strategy",
                name = "Coding $strategy",
                strategy = strategy,
                members = listOf("claude/sonnet", "deepseek/chat"),
                fromId = null,
            )
            advanceUntilIdle()
        }

        assertEquals(3, saveBodies.size)
        assertTrue(saveBodies[0].contains(""""routing":"order""""))
        assertTrue(saveBodies[1].contains(""""routing":"rotate""""))
        assertTrue(
            "Upstream Magpie encodes Smart routing as empty string",
            saveBodies[2].contains(""""routing":""""),
        )
        assertTrue(saveBodies[0].contains(""""members":["claude/sonnet","deepseek/chat"]"""))
    }

    @Test
    fun parsesRealUpstreamGroupsWithDisabledFlagAndOffMembersListAndTogglesWithOn() = runTest(testDispatcher) {
        var switchBody: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/groups" -> MockResponse().setBody(
                    """
                    {
                      "groups": [
                        {"id":"daily","name":"Daily","routing":"","members":["claude/sonnet","deepseek/chat"],"off":["deepseek/chat"],"disabled":true}
                      ],
                      "models": []
                    }
                    """.trimIndent(),
                )
                "/api/groups/switch" -> {
                    switchBody = request.body.readUtf8()
                    MockResponse().setBody("""{"groups":[],"models":[]}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = RoutingViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        val g = vm.uiState.value.groups.first()
        assertTrue(g.disabled)
        assertEquals(listOf("deepseek/chat"), g.off)

        vm.toggleGroup("daily", enabled = true)
        advanceUntilIdle()

        assertTrue("Expected on:true in switch body: $switchBody", switchBody?.contains(""""on":true""") == true)
        assertTrue("Must not send off boolean to switch: $switchBody", switchBody?.contains(""""off"""") != true)
    }

    @Test
    fun reorderMemberSwapsOrderDeterministically() {
        val vm = RoutingViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.STOPPED)),
            api = api,
        )
        val initial = listOf("m1", "m2", "m3")
        assertEquals(listOf("m2", "m1", "m3"), vm.reorderMember(initial, 1, 0))
        assertEquals(listOf("m1", "m3", "m2"), vm.reorderMember(initial, 1, 2))
        assertEquals(initial, vm.reorderMember(initial, 0, -1))
        assertEquals(initial, vm.reorderMember(initial, 2, 3))
    }

    @Test
    fun deleteGroupInvokesDeleteActionAndRefreshes() = runTest(testDispatcher) {
        var deleteBody: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/groups" -> MockResponse().setBody("""{"groups":[],"models":[]}""")
                "/api/groups/delete" -> {
                    deleteBody = request.body.readUtf8()
                    MockResponse().setBody("""{"groups":[],"models":[]}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = RoutingViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        vm.deleteGroup("daily")
        advanceUntilIdle()

        assertTrue(deleteBody?.contains(""""id":"daily"""") == true)
    }

    @Test
    fun filtersHiddenAutoGroupsAndTogglingAutoGroupOffCallsDeleteInsteadOfSwitch() = runTest(testDispatcher) {
        val seenActions = CopyOnWriteArrayList<String>()
        var autoHidden = false
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                seenActions.add(path)
                return when (path) {
                    "/api/groups" -> MockResponse().setBody(
                        """
                        {
                          "found": true,
                          "groups": [
                            {"id":"auto-claude","name":"Claude Sonnet","ref":"auto/claude-sonnet","auto":true,"hidden":$autoHidden,"routing":"","members":["a/m1","b/m1"]},
                            {"id":"mine","name":"My Group","ref":"group/mine","auto":false,"hidden":false,"routing":"order","members":["a/m1"]}
                          ],
                          "models": []
                        }
                        """.trimIndent(),
                    )
                    "/api/groups/delete" -> {
                        autoHidden = true
                        MockResponse().setBody("""{"found":true,"groups":[],"models":[]}""")
                    }
                    "/api/groups/show" -> {
                        autoHidden = false
                        MockResponse().setBody("""{"found":true,"groups":[],"models":[]}""")
                    }
                    "/api/groups/found" -> MockResponse().setBody("""{"found":false,"groups":[],"models":[]}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = RoutingViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        assertEquals(listOf("auto-claude", "mine"), vm.uiState.value.groups.map { it.id })
        assertTrue(vm.uiState.value.hiddenAutoGroups.isEmpty())

        // Turning off an auto-found group calls /api/groups/delete (not /api/groups/switch) and hides it from visible list
        vm.toggleGroup("auto-claude", enabled = false)
        advanceUntilIdle()
        assertTrue(seenActions.contains("/api/groups/delete"))
        assertTrue(!seenActions.contains("/api/groups/switch"))
        assertEquals(listOf("mine"), vm.uiState.value.groups.map { it.id })
        assertEquals(listOf("auto-claude"), vm.uiState.value.hiddenAutoGroups.map { it.id })

        // Restoring it calls /api/groups/show
        vm.restoreAutoGroup("auto-claude")
        advanceUntilIdle()
        assertTrue(seenActions.contains("/api/groups/show"))
        assertEquals(listOf("auto-claude", "mine"), vm.uiState.value.groups.map { it.id })

        // Master auto-found toggle calls /api/groups/found
        vm.setAutoFoundEnabled(false)
        advanceUntilIdle()
        assertTrue(seenActions.contains("/api/groups/found"))
    }

    @Test
    fun routingDefaultsBusyLoadAndAdvancedGroupSaveWork() = runTest(testDispatcher) {
        val posted = CopyOnWriteArrayList<Pair<String, String>>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (request.method == "POST") {
                    posted.add(path to request.body.readUtf8())
                }
                return when (path) {
                    "/api/groups" -> MockResponse().setBody(
                        """
                        {
                          "found": true,
                          "defaults": {"sink": true, "firstToken": 30, "patience": 120},
                          "groups": [
                            {
                              "id": "smart-pool",
                              "name": "主力智能池",
                              "routing": "usage",
                              "members": ["claude/sonnet", "gemini/pro"],
                              "firstToken": 15,
                              "patience": 120,
                              "sink": true,
                              "effort": "auto",
                              "classifier": "gemini/flash",
                              "weights": {"claude/sonnet": 3, "gemini/pro": 1},
                              "rules": [
                                {"images": true, "use": "gemini/pro", "more": ["claude/sonnet", "removed/model"]},
                                {"tokens": 64000, "use": "gemini/pro", "useEffort": "medium", "folders": ["/work"]}
                              ]
                            }
                          ],
                          "models": [
                            {"id": "claude/sonnet", "name": "Sonnet", "provider": "claude"},
                            {"id": "gemini/pro", "name": "Gemini Pro", "provider": "gemini"}
                          ]
                        }
                        """.trimIndent(),
                    )
                    "/api/settings" -> MockResponse().setBody("""{"busyLoad":80}""")
                    "/api/groups/defaults" -> MockResponse().setBody(
                        """{"found":true,"defaults":{"sink":true,"firstToken":15,"patience":60},"groups":[],"models":[]}""",
                    )
                    "/api/settings/busy-load" -> MockResponse().setBody("""{"busyLoad":70}""")
                    "/api/groups/save" -> MockResponse().setBody("""{"found":true,"groups":[],"models":[]}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = RoutingViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        assertEquals(30, vm.uiState.value.defaults.firstToken)
        assertEquals(120, vm.uiState.value.defaults.patience)
        assertTrue(vm.uiState.value.defaults.sink)
        assertEquals(80, vm.uiState.value.busyLoad)
        assertEquals(2, vm.uiState.value.groups.first().rules.size)
        assertEquals("auto", vm.uiState.value.groups.first().effort)

        vm.updateRoutingDefaults(firstToken = 15, patience = 60, sink = true)
        vm.setBusyLoad(70)
        vm.saveGroup(
            id = "smart-pool",
            name = "主力智能池",
            strategy = "usage",
            members = listOf("claude/sonnet", "gemini/pro"),
            fromId = "smart-pool",
            firstToken = 15,
            patience = 120,
            sinkMode = "sink",
            effort = "high", // Invalid group-level effort must be dropped (only "auto" is valid upstream)
            rules = vm.uiState.value.groups.first().rules,
        )
        advanceUntilIdle()

        assertTrue(posted.any { it.first == "/api/groups/defaults" && it.second.contains(""""firstToken":15""") && it.second.contains(""""sink":true""") })
        assertTrue(posted.any { it.first == "/api/settings/busy-load" && it.second.contains(""""at":70""") })
        val saveBody = posted.firstOrNull { it.first == "/api/groups/save" }?.second.orEmpty()
        assertTrue(saveBody.contains(""""routing":"usage""""))
        assertTrue(saveBody.contains(""""firstToken":15"""))
        assertTrue(saveBody.contains(""""patience":120"""))
        assertTrue(saveBody.contains(""""sink":true"""))
        assertTrue("Invalid group-level effort must not be sent", !saveBody.contains(""""effort":"high""""))
        assertTrue("Existing desktop/CLI classifier must be preserved", saveBody.contains(""""classifier":"gemini/flash""""))
        assertTrue("Existing weights must be preserved", saveBody.contains(""""weights":{"""))
        assertTrue("Existing rule folders must be preserved", saveBody.contains(""""folders":["/work"]"""))
        assertTrue("Removed member must be pruned from rule.more", !saveBody.contains("removed/model"))
        assertTrue(saveBody.contains(""""images":true"""))
        assertTrue(saveBody.contains(""""tokens":64000"""))
        assertTrue(saveBody.contains(""""useEffort":"medium""""))
    }
}
