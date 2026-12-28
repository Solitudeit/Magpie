package com.magpie.android.ui.providers

import com.magpie.android.api.MagpieApiClient
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class ProvidersViewModelTest {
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
    fun startOAuthPollsEvery1sUntilDoneAndRefreshesProviders() = runTest(testDispatcher) {
        val pollCount = AtomicInteger(0)
        val seenPaths = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                seenPaths.add(path)
                return when {
                    path == "/api/signin" -> MockResponse().setBody(
                        """{"id":"s1","agent":"copilot","url":"https://github.com/login/device","code":"WXYZ-9999","state":"waiting"}""",
                    )
                    path == "/api/signin/s1" -> {
                        val n = pollCount.incrementAndGet()
                        val st = if (n >= 2) "done" else "waiting"
                        MockResponse().setBody(
                            """{"id":"s1","agent":"copilot","url":"https://github.com/login/device","code":"WXYZ-9999","state":"$st","user":"octocat"}""",
                        )
                    }
                    path.startsWith("/api/providers") -> MockResponse().setBody(
                        """{"providers":[{"id":"copilot","name":"GitHub Copilot","accounts":[{"id":"a1","user":"octocat"}]}],"presets":[]}""",
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        vm.startOAuth("copilot")
        advanceTimeBy(2_500L)
        advanceUntilIdle()

        assertEquals("done", vm.signInState.value?.state)
        assertEquals("octocat", vm.signInState.value?.user)
        assertTrue("Expected /api/providers?wait=1 refresh", seenPaths.contains("/api/providers?wait=1"))
    }

    @Test
    fun submitManualCallbackPostsCallbackUrlAndContinuesPolling() = runTest(testDispatcher) {
        var receivedCallbackBody: String? = null
        val callbackReceived = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/signin" -> MockResponse().setBody(
                    """{"id":"s2","agent":"claude","url":"https://claude.ai/oauth","state":"waiting","pasteCallback":true}""",
                )
                "/api/signin/s2/callback" -> {
                    receivedCallbackBody = request.body.readUtf8()
                    callbackReceived.set(1)
                    MockResponse().setResponseCode(204)
                }
                "/api/signin/s2" -> {
                    val st = if (callbackReceived.get() == 1) "done" else "waiting"
                    MockResponse().setBody("""{"id":"s2","agent":"claude","url":"https://claude.ai/oauth","state":"$st"}""")
                }
                "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody("""{"providers":[],"presets":[]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        vm.startOAuth("claude")
        advanceTimeBy(500L)
        vm.submitManualCallback("http://127.0.0.1:54321/cb?code=abc")
        advanceTimeBy(1_500L)
        advanceUntilIdle()

        assertTrue(receivedCallbackBody?.contains("http://127.0.0.1:54321/cb?code=abc") == true)
        assertEquals("done", vm.signInState.value?.state)
    }

    @Test
    fun cancelOAuthCallsCancelEndpointAndStopsPolling() = runTest(testDispatcher) {
        val canceled = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/signin" -> MockResponse().setBody(
                    """{"id":"s3","agent":"claude","url":"https://claude.ai/oauth","state":"waiting"}""",
                )
                "/api/signin/s3" -> MockResponse().setBody(
                    """{"id":"s3","agent":"claude","url":"https://claude.ai/oauth","state":"waiting"}""",
                )
                "/api/signin/s3/cancel" -> {
                    canceled.incrementAndGet()
                    MockResponse().setResponseCode(204)
                }
                "/api/providers" -> MockResponse().setBody("""{"providers":[],"presets":[]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        vm.startOAuth("claude")
        advanceTimeBy(500L)
        vm.cancelOAuth()
        advanceUntilIdle()

        assertEquals(1, canceled.get())
        assertNull(vm.signInState.value)
    }

    @Test
    fun filtersPresetsThroughProviderFilter() = runTest(testDispatcher) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers" -> MockResponse().setBody(
                    """
                    {
                      "providers": [],
                      "presets": [
                        {"id":"claude","name":"Claude","kind":"subscription"},
                        {"id":"deepseek","name":"DeepSeek","kind":"key"},
                        {"id":"cursor","name":"Cursor","kind":"subscription"},
                        {"id":"vertex","name":"Vertex","kind":"key","vertex":true},
                        {"id":"bedrock","name":"Bedrock","kind":"key"},
                        {"id":"azure","name":"Azure","kind":"key"}
                      ],
                      "onPlugins": ["cursor"],
                      "movable": []
                    }
                    """.trimIndent(),
                )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        assertEquals(listOf("codex", "copilot", "gemini"), vm.uiState.value.oauthPresets.map { it.id })
        assertEquals(listOf("deepseek"), vm.uiState.value.apiKeyPresets.map { it.id })
    }

    @Test
    fun saveProvidersIncludeNewTrueAndClaudeSetupTokenUsesHeadlessEndpoint() = runTest(testDispatcher) {
        val saveBodies = CopyOnWriteArrayList<String>()
        var claudeTokenBody: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody("""{"providers":[],"presets":[]}""")
                "/api/provider/save" -> {
                    saveBodies.add(request.body.readUtf8())
                    MockResponse().setBody("""{}""")
                }
                "/api/signin/claude-token" -> {
                    claudeTokenBody = request.body.readUtf8()
                    MockResponse().setBody("""{"ok":true}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
        )
        advanceUntilIdle()

        vm.saveApiKeyProvider("deepseek", "DeepSeek", "sk-123")
        vm.saveCustomProvider("中轉站", "openai", "https://relay.example.com/v1", "sk-relay")
        vm.submitClaudeSetupToken("sk-ant-oat01-xyz")
        advanceUntilIdle()

        assertEquals(2, saveBodies.size)
        assertTrue(saveBodies[0].contains(""""new":true"""))
        assertTrue(saveBodies[1].contains(""""new":true"""))
        assertTrue(claudeTokenBody?.contains("sk-ant-oat01-xyz") == true)
    }

    @Test
    fun cancelsInFlightOAuthOnDestroy() = runTest(testDispatcher) {
        val canceled = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/signin" -> MockResponse().setBody(
                    """{"id":"s-clear","agent":"codex","url":"https://chatgpt.com/oauth","state":"waiting"}""",
                )
                "/api/signin/s-clear" -> MockResponse().setBody(
                    """{"id":"s-clear","agent":"codex","url":"https://chatgpt.com/oauth","state":"waiting"}""",
                )
                "/api/signin/s-clear/cancel" -> {
                    canceled.incrementAndGet()
                    MockResponse().setResponseCode(204)
                }
                "/api/providers" -> MockResponse().setBody("""{"providers":[],"presets":[]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        vm.startOAuth("codex")
        advanceTimeBy(500L)
        vm.cancelInFlightOnDestroy()
        advanceUntilIdle()

        assertEquals(1, canceled.get())
    }

    @Test
    fun loadsPluginSubsAndCommunityListingsAndTogglesMirror() = runTest(testDispatcher) {
        var mirrorBody: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers" -> MockResponse().setBody(
                    """
                    {
                      "providers": [],
                      "presets": [],
                      "plugins": [
                        {
                          "pid": "cursor",
                          "name": "Cursor",
                          "pkg": "@magpie-community/opencode-cursor",
                          "methods": [{"index": 0, "label": "Cursor OAuth", "type": "oauth"}]
                        }
                      ]
                    }
                    """.trimIndent(),
                )
                "/api/plugins" -> MockResponse().setBody(
                    """
                    {
                      "bun": true,
                      "bunVersion": "1.4.2",
                      "mirror": false,
                      "plugins": [{"spec": "@magpie-community/opencode-cursor", "name": "Cursor", "providers": ["cursor"]}]
                    }
                    """.trimIndent(),
                )
                "/api/plugins/listings" -> MockResponse().setBody(
                    """
                    {
                      "listings": [
                        {"package": "@magpie-community/opencode-cursor", "name": "Cursor", "providers": ["cursor"], "community": true},
                        {"package": "@magpie-community/opencode-grok", "name": "Grok", "providers": ["grok"], "community": true}
                      ]
                    }
                    """.trimIndent(),
                )
                "/api/plugins/mirror" -> {
                    mirrorBody = request.body.readUtf8()
                    MockResponse().setBody("""{"ok":true}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        assertEquals(listOf("cursor"), vm.uiState.value.pluginSubs.map { it.pid })
        assertEquals(listOf("Cursor", "Grok"), vm.uiState.value.pluginListings.map { it.name })
        assertTrue(vm.uiState.value.bunAvailable)
        assertEquals("1.4.2", vm.uiState.value.bunVersion)

        vm.setPluginMirror(true)
        advanceUntilIdle()
        assertTrue(mirrorBody?.contains(""""on":true""") == true)
        assertTrue(vm.uiState.value.pluginMirrorEnabled)
    }

    @Test
    fun installPluginInstallsPackageWithoutAutoOpeningSignInWizard() = runTest(testDispatcher) {
        val installed = AtomicInteger(0)
        val signInCalled = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers", "/api/providers?wait=1" -> {
                    val pluginsJson = if (installed.get() > 0) {
                        """[{"pid":"grok","name":"Grok","pkg":"@magpie-community/opencode-grok","methods":[{"index":0,"label":"Grok OAuth","type":"oauth"}]}]"""
                    } else {
                        "[]"
                    }
                    MockResponse().setBody("""{"providers":[],"presets":[],"plugins":$pluginsJson}""")
                }
                "/api/plugins" -> MockResponse().setBody("""{"bun":true,"bunVersion":"1.4.2","plugins":[]}""")
                "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                "/api/plugins/add" -> {
                    installed.set(1)
                    MockResponse().setBody("""{"ok":true}""")
                }
                "/api/plugin-signin" -> {
                    signInCalled.incrementAndGet()
                    MockResponse().setBody("""{"id":"ps1","agent":"grok","url":"https://grok.example/auth","state":"waiting"}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        vm.installAndSignInPlugin(
            com.magpie.android.api.PluginListingDto(
                pkg = "@magpie-community/opencode-grok",
                name = "Grok",
                providers = listOf("grok"),
            ),
        )
        advanceUntilIdle()

        assertEquals(1, installed.get())
        assertEquals("Installing a plugin must not force-open sign-in", 0, signInCalled.get())
        assertNull(vm.signInState.value)
        assertNull(vm.pluginWizardState.value)
        assertNull(vm.uiState.value.installingPluginSpec)
        assertEquals(listOf("grok"), vm.uiState.value.pluginSubs.map { it.pid })
    }

    @Test
    fun forgetReorderAndReAuthSingleAccountCallExpectedCoreEndpoints() = runTest(testDispatcher) {
        var forgetBody: String? = null
        var arrangeBody: String? = null
        var signinBody: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody("""{"providers":[],"presets":[]}""")
                "/api/plugins" -> MockResponse().setBody("""{"plugins":[]}""")
                "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                "/api/login/forget" -> {
                    forgetBody = request.body.readUtf8()
                    MockResponse().setBody("""{"ok":true}""")
                }
                "/api/provider/arrange" -> {
                    arrangeBody = request.body.readUtf8()
                    MockResponse().setBody("""{"providers":[]}""")
                }
                "/api/signin" -> {
                    signinBody = request.body.readUtf8()
                    MockResponse().setBody("""{"id":"re1","agent":"codex","state":"done","user":"alice@example.com"}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        vm.forgetLoginAccount("codex", "bob@example.com")
        vm.reorderAccounts("codex", listOf("alice@example.com", "carol@example.com"))
        vm.startOAuth("codex", user = "alice@example.com")
        advanceUntilIdle()

        assertTrue(forgetBody?.contains(""""agent":"codex"""") == true)
        assertTrue(forgetBody?.contains(""""user":"bob@example.com"""") == true)
        assertTrue(arrangeBody?.contains(""""id":"codex"""") == true)
        assertTrue(arrangeBody?.contains(""""accountOrder":["alice@example.com","carol@example.com"]""") == true)
        assertTrue(signinBody?.contains(""""user":"alice@example.com"""") == true)
    }

    @Test
    fun builtInMistralOpenCodeAndCodexDeviceSignInFlowsWork() = runTest(testDispatcher) {
        var codexBody: String? = null
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody("""{"providers":[],"presets":[]}""")
                "/api/plugins" -> MockResponse().setBody("""{"plugins":[]}""")
                "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                "/api/mistral/signin" -> MockResponse().setBody("""{"id":"m1","url":"https://mistral.ai/oauth"}""")
                "/api/mistral/signin/m1" -> MockResponse().setBody("""{"state":"done"}""")
                "/api/opencode/signin" -> if (request.method == "POST") {
                    MockResponse().setBody("""{"url":"https://opencode.ai/device","code":"OPEN-1234"}""")
                } else {
                    MockResponse().setBody("""{"state":"done"}""")
                }
                "/api/signin" -> {
                    codexBody = request.body.readUtf8()
                    MockResponse().setBody("""{"id":"c1","agent":"codex","url":"https://auth.openai.com/device","code":"DEV-99","state":"done"}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        // Mistral flow
        vm.startBuiltInOAuth(ProvidersViewModel.BUILTIN_OAUTH_OPTIONS.first { it.id == "mistral" })
        advanceTimeBy(1_500L)
        advanceUntilIdle()
        assertEquals("done", vm.signInState.value?.state)
        assertEquals(SignInTransport.MISTRAL, vm.signInState.value?.transport)

        // OpenCode device flow
        vm.startBuiltInOAuth(ProvidersViewModel.BUILTIN_OAUTH_OPTIONS.first { it.id == "opencode" })
        advanceTimeBy(1_500L)
        advanceUntilIdle()
        assertEquals("done", vm.signInState.value?.state)
        assertEquals("OPEN-1234", vm.signInState.value?.code)
        assertEquals(SignInTransport.OPENCODE, vm.signInState.value?.transport)

        // Codex device mode flow
        vm.startBuiltInOAuth(ProvidersViewModel.BUILTIN_OAUTH_OPTIONS.first { it.id == "codex" && it.site == "device" })
        advanceUntilIdle()
        assertTrue(codexBody?.contains(""""site":"device"""") == true)
        assertEquals("DEV-99", vm.signInState.value?.code)
    }

    @Test
    fun pluginSmsPromptWizardCollectsPhoneAndSubmitsPasteCode() = runTest(testDispatcher) {
        var pluginSignInBody: String? = null
        var submittedSmsCodeBody: String? = null
        val smsSubmitted = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody("""{"providers":[],"presets":[]}""")
                "/api/plugins" -> MockResponse().setBody("""{"bun":true,"plugins":[]}""")
                "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                "/api/plugin-signin/prompt" -> {
                    val body = request.body.readUtf8()
                    if (!body.contains("13800138000")) {
                        MockResponse().setBody(
                            """{"prompt":{"type":"text","key":"phone","message":"請輸入手機號碼"},"inputs":{}}""",
                        )
                    } else {
                        MockResponse().setBody(
                            """{"prompt":null,"inputs":{"phone":"13800138000"}}""",
                        )
                    }
                }
                "/api/plugin-signin" -> {
                    pluginSignInBody = request.body.readUtf8()
                    MockResponse().setBody(
                        """{"id":"sms1","agent":"qoder-cn","state":"waiting","pasteCode":true,"instructions":"請輸入收到的短信驗證碼"}""",
                    )
                }
                "/api/signin/sms1/callback" -> {
                    submittedSmsCodeBody = request.body.readUtf8()
                    smsSubmitted.set(1)
                    MockResponse().setResponseCode(204)
                }
                "/api/signin/sms1" -> {
                    val st = if (smsSubmitted.get() == 1) "done" else "waiting"
                    MockResponse().setBody("""{"id":"sms1","agent":"qoder-cn","state":"$st","pasteCode":true,"user":"138****8000"}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        val qoderSub = com.magpie.android.api.PluginSubDto(
            id = "qoder-cn",
            pid = "qoder-cn",
            name = "Qoder CN",
            icon = "qoder",
            methods = listOf(
                com.magpie.android.api.PluginMethodDto(type = "oauth", label = "阿里雲登入"),
                com.magpie.android.api.PluginMethodDto(type = "oauth", label = "手機短信驗證碼登入"),
            ),
        )

        // Step 1: opens method picker because there are 2 methods
        vm.beginPluginSignIn(qoderSub)
        assertNull(vm.pluginWizardState.value?.selectedMethodIndex)

        // Step 2: pick SMS method -> receives phone prompt
        vm.selectPluginMethod(qoderSub, 1)
        advanceUntilIdle()
        assertEquals("phone", vm.pluginWizardState.value?.currentPrompt?.key)

        // Step 3: submit phone number -> starts plugin signin with pasteCode=true
        vm.submitPluginPromptAnswer("13800138000")
        advanceTimeBy(500L)
        assertNull(vm.pluginWizardState.value)
        assertTrue(pluginSignInBody?.contains("13800138000") == true)
        assertTrue(vm.signInState.value?.pasteCode == true)

        // Step 4: submit SMS verification code -> polls until done
        vm.submitManualCallback("654321")
        advanceTimeBy(1_500L)
        advanceUntilIdle()
        assertTrue(submittedSmsCodeBody?.contains("654321") == true)
        assertEquals("done", vm.signInState.value?.state)
    }

    @Test
    fun reAuthRoutesMistralToDedicatedTransportSupportsRetryAndResetsWizardMethod() = runTest(testDispatcher) {
        val mistralStarts = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody("""{"providers":[],"presets":[],"plugins":[]}""")
                "/api/plugins" -> MockResponse().setBody("""{"bun":true,"plugins":[]}""")
                "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                "/api/mistral/signin" -> {
                    val attempt = mistralStarts.incrementAndGet()
                    if (attempt == 1) {
                        MockResponse().setBody("""{"id":"m1","url":"https://mistral.ai/auth"}""")
                    } else {
                        MockResponse().setBody("""{"id":"m2","url":"https://mistral.ai/auth2"}""")
                    }
                }
                "/api/mistral/signin/m1" -> MockResponse().setBody("""{"state":"failed","error":"expired"}""")
                "/api/mistral/signin/m2" -> MockResponse().setBody("""{"state":"waiting"}""")
                "/api/mistral/signin/m2/cancel" -> MockResponse().setResponseCode(204)
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        val mistralProvider = com.magpie.android.api.ProviderItemDto(id = "mistral", name = "Mistral")
        vm.startReAuthOrAddAccount(provider = mistralProvider, agent = "mistral", user = "a@b.com", isAddingNew = false)
        advanceTimeBy(1_200L)
        assertEquals(SignInTransport.MISTRAL, vm.signInState.value?.transport)
        assertEquals("failed", vm.signInState.value?.state)
        assertTrue(vm.signInState.value?.canRetry == true)

        vm.retryLastSignIn()
        advanceTimeBy(300L)
        assertEquals(2, mistralStarts.get())
        assertEquals("m2", vm.signInState.value?.id)
        vm.cancelOAuth()
        advanceUntilIdle()

        val multiSub = com.magpie.android.api.PluginSubDto(
            id = "trae-cn",
            pid = "trae-cn",
            name = "Trae CN",
            methods = listOf(
                com.magpie.android.api.PluginMethodDto(type = "oauth", label = "Trae CN account (browser)"),
                com.magpie.android.api.PluginMethodDto(type = "oauth", label = "Trae CN enterprise account (browser)"),
            ),
        )
        vm.beginPluginSignIn(multiSub)
        vm.selectPluginMethod(multiSub, 0)
        vm.resetPluginWizardToMethodSelection()
        assertNull(vm.pluginWizardState.value?.selectedMethodIndex)
    }

    @Test
    fun pollingPreservesLocalCallbackErrorAndFailsGracefullyOn404() = runTest(testDispatcher) {
        val pollCount = AtomicInteger(0)
        val quotasFetched = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody("""{"providers":[],"presets":[],"plugins":[]}""")
                "/api/plugins" -> MockResponse().setBody("""{"bun":true,"plugins":[]}""")
                "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                "/api/usage/quotas" -> {
                    quotasFetched.incrementAndGet()
                    MockResponse().setBody("""{"quotas":[]}""")
                }
                "/api/signin" -> MockResponse().setBody(
                    """{"id":"s404","agent":"codex","url":"https://chatgpt.com/auth","state":"waiting"}""",
                )
                "/api/signin/s404/callback" -> MockResponse().setResponseCode(400).setBody("""{"error":"bad callback"}""")
                "/api/signin/s404" -> {
                    val n = pollCount.incrementAndGet()
                    if (n == 1) {
                        MockResponse().setBody("""{"id":"s404","agent":"codex","url":"https://chatgpt.com/auth","state":"waiting"}""")
                    } else {
                        MockResponse().setResponseCode(404).setBody("""{"error":"not found"}""")
                    }
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        vm.startOAuth("codex")
        advanceTimeBy(200L)
        vm.submitManualCallback("http://127.0.0.1:1/bad")
        advanceTimeBy(100L)
        assertTrue("Local callback error must be recorded", vm.signInState.value?.error?.isNotBlank() == true)

        // First poll returns waiting without error -> must preserve our local callback error
        advanceTimeBy(1_000L)
        assertTrue("Polling must not wipe local callback error", vm.signInState.value?.error?.isNotBlank() == true)

        // Second poll returns 404 -> must fail gracefully instead of spinning forever
        advanceTimeBy(1_100L)
        assertEquals("failed", vm.signInState.value?.state)
    }

    @Test
    fun multiAccountSchedulingControlsPostExactPayloads() = runTest(testDispatcher) {
        val posted = mutableListOf<Pair<String, String>>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (request.method == "POST") {
                    posted += path to request.body.readUtf8()
                }
                return when (path) {
                    "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody(
                        """
                        {
                          "providers": [
                            {
                              "id": "codex",
                              "name": "ChatGPT / Codex",
                              "accountNames": {"alice@example.com": "主力 Plus"},
                              "accountCaps": {"alice@example.com": 80},
                              "accountConcurrency": {"alice@example.com": 3},
                              "accountWeights": {"alice@example.com": 4},
                              "capStop": true,
                              "capCareful": true,
                              "autoSwitch": true,
                              "account": {
                                "agent": "codex",
                                "logins": [
                                  {"agent": "codex", "user": "alice@example.com", "active": true, "on": true}
                                ]
                              }
                            }
                          ],
                          "presets": []
                        }
                        """.trimIndent(),
                    )
                    "/api/plugins" -> MockResponse().setBody("""{"plugins":[]}""")
                    "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                    "/api/provider/accountname",
                    "/api/provider/accountcap",
                    "/api/provider/capstop",
                    "/api/provider/capcareful",
                    "/api/provider/accountconcurrency",
                    "/api/provider/accountweight",
                    "/api/provider/autoswitch",
                    -> MockResponse().setBody("""{"providers":[]}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        val loaded = vm.uiState.value.providers.first()
        assertEquals("主力 Plus", loaded.accountAliasFor("alice@example.com"))
        assertEquals(80, loaded.accountCapFor("alice@example.com"))
        assertEquals(3, loaded.accountConcurrencyFor("alice@example.com"))
        assertEquals(4, loaded.accountWeightFor("alice@example.com"))
        assertTrue(loaded.capStop)
        assertTrue(loaded.capCareful)
        assertTrue(loaded.autoSwitch)

        vm.setAccountAlias("codex", "alice@example.com", "主力 Plus")
        vm.setAccountCap("codex", "alice@example.com", 80)
        vm.setProviderCapStop("codex", true)
        vm.setProviderCapCareful("codex", true)
        vm.setAccountConcurrency("codex", "alice@example.com", 3)
        vm.setAccountConcurrency("codex", "alice@example.com", null)
        vm.setAccountWeight("codex", "alice@example.com", 4)
        vm.setProviderAutoSwitch("codex", true)
        advanceUntilIdle()

        assertTrue(posted.any { it.first == "/api/provider/accountname" && it.second.contains(""""alias":"主力 Plus"""") })
        assertTrue(posted.any { it.first == "/api/provider/accountcap" && it.second.contains(""""cap":80""") })
        assertTrue(posted.any { it.first == "/api/provider/capstop" && it.second.contains(""""capStop":true""") })
        assertTrue(posted.any { it.first == "/api/provider/capcareful" && it.second.contains(""""capCareful":true""") })
        assertTrue(posted.any { it.first == "/api/provider/accountconcurrency" && it.second.contains(""""limit":3""") })
        assertTrue(posted.any { it.first == "/api/provider/accountconcurrency" && it.second.contains(""""limit":null""") })
        assertTrue(posted.any { it.first == "/api/provider/accountweight" && it.second.contains(""""weight":4""") })
        assertTrue(posted.any { it.first == "/api/provider/autoswitch" && it.second.contains(""""autoSwitch":true""") })
    }

    @Test
    fun switchPrimaryMovesAccountToFirstAndSetProviderRoutingUsesAtomicRouteEndpoint() = runTest(testDispatcher) {
        val posted = mutableListOf<Pair<String, String>>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (request.method == "POST") {
                    posted += path to request.body.readUtf8()
                }
                return when (path) {
                    "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody(
                        """
                        {
                          "providers": [
                            {
                              "id": "codex",
                              "name": "ChatGPT / Codex",
                              "routing": "",
                              "fallback": ["openrouter", "anthropic"],
                              "models": [
                                {"id": "gpt-5.4", "name": "GPT-5.4", "on": true},
                                {"id": "gpt-5-mini", "name": "GPT-5 Mini", "on": false}
                              ],
                              "account": {
                                "agent": "codex",
                                "logins": [
                                  {"agent": "codex", "user": "first@example.com", "active": true, "on": true},
                                  {"agent": "codex", "user": "second@example.com", "active": false, "on": true}
                                ]
                              }
                            }
                          ],
                          "presets": []
                        }
                        """.trimIndent(),
                    )
                    "/api/plugins" -> MockResponse().setBody("""{"plugins":[]}""")
                    "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                    "/api/login/switch" -> MockResponse().setBody("""{"ok":true}""")
                    "/api/provider/arrange",
                    "/api/provider/route",
                    -> MockResponse().setBody("""{"providers":[]}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        val provider = vm.uiState.value.providers.first()
        assertEquals(listOf("openrouter", "anthropic"), provider.fallback)
        assertTrue(provider.isQuotaFirstRouting())

        // Switching primary should call /api/login/switch AND move user to index 0 via /api/provider/arrange
        vm.switchPrimaryAccount(agent = "codex", user = "second@example.com", provider = provider)
        advanceUntilIdle()

        assertTrue(posted.any { it.first == "/api/login/switch" && it.second.contains(""""user":"second@example.com"""") })
        assertTrue(
            posted.any {
                it.first == "/api/provider/arrange" &&
                    it.second.contains(""""accountOrder":["second@example.com","first@example.com"]""")
            },
        )

        // Setting provider routing to "order" must use dedicated atomic /api/provider/route (never partial /api/provider/save)
        vm.setProviderRouting(provider, "order")
        advanceUntilIdle()

        val routeBody = posted.lastOrNull { it.first == "/api/provider/route" }?.second.orEmpty()
        assertTrue(routeBody.contains(""""id":"codex""""))
        assertTrue(routeBody.contains(""""routing":"order""""))
        assertTrue(posted.none { it.first == "/api/provider/save" })
    }

    @Test
    fun mistralOAuthSavesReturnedKeyAndKeylessPluginCompletesWithoutKeyPrompt() = runTest(testDispatcher) {
        val posted = mutableListOf<Pair<String, String>>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (request.method == "POST") {
                    posted += path to request.body.readUtf8()
                }
                return when (path) {
                    "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody(
                        """
                        {
                          "providers": [],
                          "presets": [],
                          "plugins": [
                            {
                              "id": "free-plugin",
                              "pid": "free-plugin",
                              "name": "Free Plugin",
                              "methods": [
                                {"type": "api", "label": "免 Key 登入", "keyless": true}
                              ]
                            }
                          ]
                        }
                        """.trimIndent(),
                    )
                    "/api/plugins" -> MockResponse().setBody("""{"plugins":[]}""")
                    "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                    "/api/usage/quotas" -> MockResponse().setBody("""{"quotas":[]}""")
                    "/api/mistral/signin" -> MockResponse().setBody("""{"id":"m-save","url":"https://mistral.ai/oauth"}""")
                    "/api/mistral/signin/m-save" -> MockResponse().setBody("""{"state":"done","key":"mistral-secret-key-123"}""")
                    "/api/provider/save" -> MockResponse().setBody("""{"providers":[]}""")
                    "/api/plugin-signin/prompt" -> MockResponse().setBody("""{"inputs":{"region":"cn"}}""")
                    "/api/plugin-signin" -> MockResponse().setBody("""{"id":"p1","state":"done"}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        // 1. Mistral OAuth done must save the returned key via /api/provider/save
        vm.startBuiltInOAuth(BuiltInOAuthOption("mistral", "Mistral", "Vibe", transport = SignInTransport.MISTRAL))
        advanceTimeBy(1_500L)
        advanceUntilIdle()
        assertTrue(
            "Mistral OAuth must persist returned key via /api/provider/save",
            posted.any { it.first == "/api/provider/save" && it.second.contains(""""key":"mistral-secret-key-123"""") },
        )
        assertEquals("done", vm.signInState.value?.state)

        // 2. Keyless community plugin API method must finish directly without hanging on needsApiKey
        val pluginSub = vm.uiState.value.pluginSubs.first()
        vm.beginPluginSignIn(pluginSub)
        advanceUntilIdle()
        assertEquals(null, vm.pluginWizardState.value)
        assertTrue(
            posted.any { it.first == "/api/plugin-signin" && it.second.contains(""""provider":"free-plugin"""") },
        )
    }

    @Test
    fun optionalBlankPluginPromptAdvancesToSmsSignInFlow() = runTest(testDispatcher) {
        val promptBodies = mutableListOf<String>()
        var signInStarted = false
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when (path) {
                    "/api/providers", "/api/providers?wait=1" -> MockResponse().setBody(
                        """
                        {
                          "providers": [],
                          "presets": [],
                          "plugins": [
                            {
                              "id": "loomy",
                              "pid": "loomy",
                              "name": "Loomy (讯飞)",
                              "methods": [
                                {"type": "oauth", "label": "手机号验证码登录"}
                              ]
                            }
                          ]
                        }
                        """.trimIndent(),
                    )
                    "/api/plugins" -> MockResponse().setBody("""{"plugins":[]}""")
                    "/api/plugins/listings" -> MockResponse().setBody("""{"listings":[]}""")
                    "/api/plugin-signin/prompt" -> {
                        val body = request.body.readUtf8()
                        promptBodies += body
                        when {
                            body.contains(""""key":"loomy_web_session"""") ->
                                MockResponse().setBody("""{"inputs":{"phone":"13800138000","loomy_web_session":""}}""")
                            body.contains(""""key":"phone"""") ->
                                MockResponse().setBody(
                                    """{"inputs":{"phone":"13800138000"},"prompt":{"type":"password","key":"loomy_web_session","message":"网页会话 loomy_web_session（可选）"}}""",
                                )
                            else ->
                                MockResponse().setBody(
                                    """{"inputs":{},"prompt":{"type":"text","key":"phone","message":"请输入手机号"}}""",
                                )
                        }
                    }
                    "/api/plugin-signin" -> {
                        signInStarted = true
                        MockResponse().setBody(
                            """{"id":"loomy-sms-1","agent":"loomy","state":"waiting","pasteCode":true,"instructions":"验证码已发送，请输入短信验证码"}""",
                        )
                    }
                    "/api/signin/loomy-sms-1" -> MockResponse().setBody(
                        """{"id":"loomy-sms-1","agent":"loomy","state":"waiting","pasteCode":true}""",
                    )
                    "/api/signin/loomy-sms-1/cancel" -> MockResponse().setResponseCode(204)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val vm = ProvidersViewModel(
            runtimeState = MutableStateFlow(GatewayRuntimeState(status = GatewayStatus.RUNNING)),
            api = api,
            cleanupScope = this,
        )
        advanceUntilIdle()

        val loomy = vm.uiState.value.pluginSubs.first()
        vm.beginPluginSignIn(loomy)
        advanceUntilIdle()
        assertEquals("phone", vm.pluginWizardState.value?.currentPrompt?.key)

        vm.submitPluginPromptAnswer("13800138000")
        advanceUntilIdle()
        assertEquals("loomy_web_session", vm.pluginWizardState.value?.currentPrompt?.key)

        // Submitting blank answer for optional loomy_web_session must advance straight to /api/plugin-signin (SMS send)
        vm.submitPluginPromptAnswer("")
        advanceTimeBy(200L)

        assertTrue("Blank optional prompt must reach /api/plugin-signin", signInStarted)
        assertTrue(promptBodies.any { it.contains(""""key":"loomy_web_session"""") && it.contains(""""value":"""") })
        assertEquals("waiting", vm.signInState.value?.state)
        assertEquals(true, vm.signInState.value?.pasteCode)

        vm.cancelOAuth()
        advanceUntilIdle()
    }
}
