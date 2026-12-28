package com.magpie.android.ui.models

import com.magpie.android.api.CatalogModelDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.ProviderModelDto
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelsViewModelTest {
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
    fun loadsModelsAndTogglesDisabledRulesAndAddsCustomModel() = runTest(testDispatcher) {
        var lastDisabledBody: String? = null
        var lastSaveBody: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers" -> MockResponse().setBody(
                    """
                    {
                      "providers": [
                        {
                          "id": "deepseek",
                          "name": "DeepSeek",
                          "icon": "deepseek-color",
                          "models": [
                            {"id": "deepseek-chat", "name": "DeepSeek Chat", "on": true},
                            {"id": "deepseek-reasoner", "name": "DeepSeek R1", "on": true}
                          ]
                        }
                      ],
                      "presets": []
                    }
                    """.trimIndent(),
                )
                "/api/settings" -> MockResponse().setBody(
                    """{"port":3425,"lan":false,"disabledModels":["*mini*"]}""",
                )
                "/api/settings/disabled-models" -> {
                    lastDisabledBody = request.body.readUtf8()
                    MockResponse().setBody(
                        if (lastDisabledBody!!.contains("deepseek/deepseek-chat")) {
                            """{"port":3425,"disabledModels":["*mini*","deepseek/deepseek-chat"]}"""
                        } else {
                            """{"port":3425,"disabledModels":["*mini*"]}"""
                        },
                    )
                }
                "/api/provider/save" -> {
                    lastSaveBody = request.body.readUtf8()
                    MockResponse().setBody("""{}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ModelsViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.totalModelCount)
        assertEquals(listOf("*mini*"), vm.uiState.value.disabledRules)

        vm.toggleModelEnabled("deepseek", "deepseek-chat", enabled = false)
        advanceUntilIdle()
        assertTrue(lastDisabledBody?.contains("deepseek/deepseek-chat") == true)
        assertEquals(listOf("*mini*", "deepseek/deepseek-chat"), vm.uiState.value.disabledRules)

        vm.toggleModelEnabled("deepseek", "deepseek-chat", enabled = true)
        advanceUntilIdle()
        assertEquals(listOf("*mini*"), vm.uiState.value.disabledRules)

        vm.addCustomModelToProvider(
            ProviderItemDto(
                id = "deepseek",
                name = "DeepSeek",
                models = listOf(ProviderModelDto(id = "deepseek-chat")),
            ),
            "deepseek-v3.2",
        )
        advanceUntilIdle()
        assertTrue(lastSaveBody?.contains("deepseek-v3.2") == true)
        assertTrue(lastSaveBody?.contains("deepseek-chat") == true)
    }

    @Test
    fun wildcardAndExactMatchingWorksForDisabledRules() {
        val rules = listOf("*mini*", "deepseek/deepseek-reasoner")
        assertEquals("*mini*", ModelsViewModel.matchingDisableRule("openai", "gpt-4o-mini", rules))
        assertEquals("deepseek/deepseek-reasoner", ModelsViewModel.matchingDisableRule("deepseek", "deepseek-reasoner", rules))
        assertNull(ModelsViewModel.matchingDisableRule("deepseek", "deepseek-chat", rules))
    }

    @Test
    fun suggestOfficialModelsRanksClosestOfficialCatalogEntriesAndActiveEffortsWorks() {
        val catalog = listOf(
            CatalogModelDto(id = "claude-opus-5-5", name = "Claude Opus 5.5", maker = "Anthropic"),
            CatalogModelDto(id = "claude-sonnet-5", name = "Claude Sonnet 5", maker = "Anthropic"),
            CatalogModelDto(id = "deepseek-v4-flash", name = "DeepSeek V4 Flash", maker = "DeepSeek"),
            CatalogModelDto(id = "gpt-6-astra", name = "GPT-6 Astra", maker = "OpenAI"),
        )
        val picks = ModelsViewModel.suggestOfficialModels("vip/anthropic/Claude_Opus_5.5_pro", catalog, limit = 3)
        assertEquals("claude-opus-5-5", picks.first().id)

        val official = ProviderModelDto(
            id = "claude-opus-5-5",
            efforts = listOf("low", "medium", "high", "xhigh", "max"),
            given = false,
        )
        assertEquals(listOf("low", "medium", "high", "xhigh", "max"), official.activeEfforts())

        val unmatched = ProviderModelDto(
            id = "custom-x",
            efforts = listOf("low", "medium", "high"),
            given = true,
        )
        assertEquals(emptyList<String>(), unmatched.activeEfforts())

        val disabled = official.copy(reasonless = true)
        assertEquals(emptyList<String>(), disabled.activeEfforts())
    }
}
