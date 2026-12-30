package com.magpie.android.api

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.Proxy

class MagpieApiClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun buildClient(webKey: String = "0123456789abcdef0123456789abcdef"): MagpieApiClient {
        val port = server.port
        val baseUrl = server.url("").toString().trimEnd('/')
        return MagpieApiClient(
            baseUrlProvider = { baseUrl },
            cookieHeaderProvider = { "magpie_web_$port=$webKey" },
            gatewayBaseUrlProvider = { baseUrl },
        )
    }

    @Test
    fun sendsDynamicPortCookieHeaderAndBypassesSystemProxy() = runTest {
        server.enqueue(MockResponse().setBody("""{"version":"v0.1.6068","gatewayMode":true}"""))
        val client = buildClient(webKey = "deadbeef01234567deadbeef01234567")

        assertEquals(Proxy.NO_PROXY, client.httpClient.proxy)

        val state = client.getState()
        assertEquals("v0.1.6068", state.version)

        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("/api/state", recorded.path)
        assertEquals(
            "magpie_web_${server.port}=deadbeef01234567deadbeef01234567",
            recorded.getHeader("Cookie"),
        )
    }

    @Test
    fun startSignInAlwaysSetsLinkOnlyTrue() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "id": "signin-42",
                  "agent": "claude",
                  "url": "https://claude.ai/oauth/authorize?state=abc",
                  "code": "ABCD-1234",
                  "state": "waiting",
                  "pasteCallback": true
                }
                """.trimIndent(),
            ),
        )
        val client = buildClient()

        val result = client.startSignIn(agent = "claude")
        assertEquals("signin-42", result.id)
        assertEquals("claude", result.agent)
        assertEquals("https://claude.ai/oauth/authorize?state=abc", result.url)
        assertEquals("ABCD-1234", result.code)
        assertEquals("waiting", result.state)
        assertTrue(result.pasteCallback)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/api/signin", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue("Expected agent=claude in body: $body", body.contains(""""agent":"claude""""))
        assertTrue("Expected linkOnly=true in body: $body", body.contains(""""linkOnly":true"""))
    }

    @Test
    fun toleratesUnknownJsonFieldsAndNullCollectionsOnUpstreamUpgrade() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "providers": null,
                  "presets": null,
                  "onPlugins": null,
                  "movable": null,
                  "futureUpstreamField": {"nested": [1, 2, 3]},
                  "gateway": {
                    "url": "http://127.0.0.1:3425",
                    "lan": false,
                    "brandNewFlag": true
                  }
                }
                """.trimIndent(),
            ),
        )
        val client = buildClient()

        val providers = client.getProviders()
        assertTrue(providers.providers.isEmpty())
        assertTrue(providers.presets.isEmpty())
        assertEquals("http://127.0.0.1:3425", providers.gateway?.url)
        assertFalse(providers.gateway?.lan ?: true)
    }

    @Test
    fun surfacesHttpErrorBodyAsMagpieApiException() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("invalid web key"))
        val client = buildClient()

        var thrown: MagpieApiException? = null
        try {
            client.getSettings()
        } catch (e: MagpieApiException) {
            thrown = e
        }

        assertEquals(401, thrown?.statusCode)
        assertTrue(thrown?.message?.contains("invalid web key") == true)
    }

    @Test
    fun quickTestModelPostsOpenAiChatCompletionsWithBearerKey() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "id": "chatcmpl-1",
                  "choices": [
                    {
                      "index": 0,
                      "message": {"role": "assistant", "content": "OK"}
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )
        val client = buildClient()

        val result = client.quickTestModel(modelId = "group/daily", apiKey = "mgp_test_secret")
        assertTrue(result.ok)
        assertEquals("OK", result.replyText)
        assertTrue(result.latencyMs >= 0L)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/v1/chat/completions", recorded.path)
        assertEquals("Bearer mgp_test_secret", recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue("Expected model in body: $body", body.contains(""""model":"group/daily""""))
    }

    @Test
    fun parsesRealUpstreamProvidersPayloadWithObjectModelsAndKeyAndAccount() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "providers": [
                    {
                      "id": "codex",
                      "name": "ChatGPT",
                      "key": {"set": false, "masked": "", "optional": true},
                      "models": [{"id": "gpt-5.2-codex", "name": "GPT-5.2 Codex", "on": true}],
                      "account": {
                        "agent": "codex",
                        "user": "dev@example.com",
                        "plan": "pro",
                        "logins": [{"agent": "codex", "user": "dev@example.com", "plan": "pro", "active": true, "on": true}]
                      }
                    },
                    {
                      "id": "deepseek",
                      "name": "DeepSeek",
                      "key": {"set": true, "masked": "sk-****1234", "optional": false},
                      "models": [{"id": "deepseek-chat", "name": "DeepSeek Chat", "on": true}],
                      "keyList": [{"id": "fp1", "masked": "sk-****1234"}]
                    }
                  ],
                  "presets": [
                    {"id": "deepseek", "name": "DeepSeek", "kind": "vendor", "added": true}
                  ],
                  "gateway": {"url": "http://127.0.0.1:3425", "lan": false}
                }
                """.trimIndent(),
            ),
        )
        val client = buildClient()

        val resp = client.getProviders()
        assertEquals(2, resp.providers.size)
        val codex = resp.providers[0]
        assertTrue(codex.isOAuthAccount())
        assertEquals(1, codex.effectiveAccounts().size)
        assertEquals("dev@example.com", codex.effectiveAccounts().first().user)
        assertEquals(listOf("gpt-5.2-codex"), codex.models.map { it.id })

        val deepseek = resp.providers[1]
        assertFalse(deepseek.isOAuthAccount())
        assertTrue(deepseek.hasConfiguredKey())
    }

    @Test
    fun parsesRealUpstreamStatePayloadWithStringGateway() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "agents": [],
                  "profiles": [],
                  "gatewayMode": true,
                  "served": 0,
                  "gateway": "http://127.0.0.1:3425"
                }
                """.trimIndent(),
            ),
        )
        val client = buildClient()

        val state = client.getState()
        assertTrue(state.gatewayMode)
        assertEquals("http://127.0.0.1:3425", state.gateway)
    }

    @Test
    fun disableCoreAutoUpdateMergesFlagsWithoutClobberingExistingSettings() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "port": 3425,
                  "proxy": "@jp-1",
                  "checkinAt": "08:30",
                  "noAutoUpdate": false,
                  "noAutoDownload": false,
                  "autoRestart": true
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "port": 3425,
                  "proxy": "@jp-1",
                  "checkinAt": "08:30",
                  "noAutoUpdate": true,
                  "noAutoDownload": true,
                  "autoRestart": false
                }
                """.trimIndent(),
            ),
        )
        val client = buildClient()

        val updated = client.disableCoreAutoUpdate()
        assertEquals("@jp-1", updated.proxy)
        assertEquals("08:30", updated.checkinAt)

        val getReq = server.takeRequest()
        assertEquals("GET", getReq.method)
        assertEquals("/api/settings", getReq.path)

        val postReq = server.takeRequest()
        assertEquals("POST", postReq.method)
        assertEquals("/api/settings", postReq.path)
        val body = postReq.body.readUtf8()
        assertTrue("Expected existing proxy preserved: $body", body.contains(""""proxy":"@jp-1""""))
        assertTrue("Expected existing checkinAt preserved: $body", body.contains(""""checkinAt":"08:30""""))
        assertTrue("Expected noAutoUpdate=true: $body", body.contains(""""noAutoUpdate":true"""))
        assertTrue("Expected noAutoDownload=true: $body", body.contains(""""noAutoDownload":true"""))
        assertTrue("Expected autoRestart=false: $body", body.contains(""""autoRestart":false"""))
    }

    @Test
    fun setCorsOriginsPostsListAndParsesUpdatedSettings() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "port": 3425,
                  "corsOrigins": ["https://web.chatboxai.app", "http://127.0.0.1:*"]
                }
                """.trimIndent(),
            ),
        )
        val client = buildClient()

        val updated = client.setCorsOrigins(listOf("https://web.chatboxai.app", "http://127.0.0.1:*"))
        assertEquals(listOf("https://web.chatboxai.app", "http://127.0.0.1:*"), updated.corsOrigins)

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/settings/cors", req.path)
        val body = req.body.readUtf8()
        assertTrue("Expected origins payload: $body", body.contains("https://web.chatboxai.app"))
        assertTrue("Expected loopback wildcard payload: $body", body.contains("http://127.0.0.1:*"))
    }

    @Test
    fun unrestAccountPostsToManagementGatewayUnrestEndpoint() = runTest {
        server.enqueue(MockResponse().setBody("""{"lifted":true}"""))
        val client = buildClient()

        val result = client.unrestAccount(restKey = "claude:dev@example.com")
        assertTrue(result.toString().contains("true"))

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/gateway/unrest", req.path)
        assertTrue(req.getHeader("Cookie")?.startsWith("magpie_web_") == true)
        val body = req.body.readUtf8()
        assertTrue("Expected rest key in body: $body", body.contains(""""key":"claude:dev@example.com""""))
    }

    @Test
    fun checkGatewayHealthCallsLightweightGatewayV1Endpoint() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true,"models":12}"""))
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"ok":false}"""))
        val client = buildClient()

        assertTrue(client.checkGatewayHealth())
        val first = server.takeRequest()
        assertEquals("GET", first.method)
        assertEquals("/v1", first.path)

        assertFalse(client.checkGatewayHealth())
        val second = server.takeRequest()
        assertEquals("GET", second.method)
        assertEquals("/v1", second.path)
    }

    @Test
    fun modelReasoningEndpointsPostEffortsReasonlessSameAsAndFetchCatalog() = runTest {
        server.enqueue(MockResponse().setBody("""{}"""))
        server.enqueue(MockResponse().setBody("""{}"""))
        server.enqueue(MockResponse().setBody("""{}"""))
        server.enqueue(MockResponse().setBody("""[{"id":"claude-opus-5-5","name":"Claude Opus 5.5","maker":"Anthropic"}]"""))
        val client = buildClient()

        client.setProviderModelEfforts("relay", "my-opus", listOf("low", "high", "max"))
        val r1 = server.takeRequest()
        assertEquals("/api/provider/efforts", r1.path)
        assertTrue(r1.body.readUtf8().contains(""""efforts":["low","high","max"]"""))

        client.setProviderModelReasonless("relay", "my-opus", true)
        val r2 = server.takeRequest()
        assertEquals("/api/provider/reasonless", r2.path)
        assertTrue(r2.body.readUtf8().contains(""""reasonless":true"""))

        client.setProviderModelSameAs("relay", "my-opus", "claude-opus-5-5")
        val r3 = server.takeRequest()
        assertEquals("/api/provider/same", r3.path)
        assertTrue(r3.body.readUtf8().contains(""""same":"claude-opus-5-5""""))

        val catalog = client.getCatalogModels()
        assertEquals(1, catalog.size)
        assertEquals("claude-opus-5-5", catalog.first().id)
        val r4 = server.takeRequest()
        assertEquals("/api/catalog/models", r4.path)
    }

    @Test
    fun usageAndRequestsNormalize24hToLast24hWithTimezoneAndFailedFilter() = runTest {
        server.enqueue(MockResponse().setBody("""{"period":"last:24h","calls":12,"input":100,"output":200,"reasoning":50}"""))
        server.enqueue(MockResponse().setBody("""{"rows":[{"id":"r1","model":"openai/o3","status":500,"effort":"high","reasoning":40}],"total":1}"""))
        val client = buildClient()

        val usage = client.getUsage(period = "24h", timeZoneId = "Asia/Shanghai")
        assertEquals(12L, usage.effectiveCalls())
        assertEquals(50L, usage.reasoning)
        val uReq = server.takeRequest()
        assertTrue(uReq.path!!.contains("period=last%3A24h"))
        assertTrue(uReq.path!!.contains("tz=Asia%2FShanghai"))

        val page = client.getRequests(period = "24h", failedOnly = true, timeZoneId = "Asia/Shanghai")
        assertEquals(1, page.effectiveRows().size)
        assertEquals("high", page.effectiveRows().first().effort)
        assertEquals(40L, page.effectiveRows().first().reasoningTokens)
        val rReq = server.takeRequest()
        assertTrue(rReq.path!!.contains("period=last%3A24h"))
        assertTrue(rReq.path!!.contains("failed=1"))
        assertTrue(rReq.path!!.contains("tz=Asia%2FShanghai"))
    }

    @Test
    fun quickTestModelSendsReasoningEffortAndParsesReasoningTokens() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"choices":[{"message":{"role":"assistant","content":"133","reasoning_content":"19 * 7 = 133"}}],"usage":{"completion_tokens_details":{"reasoning_tokens":28}}}""",
            ),
        )
        val client = buildClient()

        val res = client.quickTestModel(
            modelId = "openai/o3",
            apiKey = "sk-test",
            prompt = "19*7?",
            reasoningEffort = "high",
        )
        assertTrue(res.ok)
        assertEquals("133", res.replyText)
        assertEquals("19 * 7 = 133", res.reasoningText)
        assertEquals(28L, res.reasoningTokens)
        assertTrue(res.producedReasoning)

        val req = server.takeRequest()
        val body = req.body.readUtf8()
        assertTrue(body.contains(""""reasoning_effort":"high""""))
    }

    @Test
    fun unpacksJsonErrorBodiesInsteadOfExposingRawJson() = runTest {
        assertEquals(
            "需要本机 Chrome 或 Edge",
            MagpieApiClient.extractApiErrorMessage("""{"error":"需要本机 Chrome 或 Edge"}""", 500),
        )
        assertEquals(
            "Invalid token",
            MagpieApiClient.extractApiErrorMessage("""{"error":{"message":"Invalid token"}}""", 401),
        )
        assertEquals(
            "Rate limited",
            MagpieApiClient.extractApiErrorMessage("""{"message":"Rate limited"}""", 429),
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"error":"网页登录需要本机 Chrome 或 Edge。"}"""),
        )
        val client = buildClient()
        var thrownMessage: String? = null
        try {
            client.startPluginSignIn(providerPid = "example", methodIndex = 0)
        } catch (e: MagpieApiException) {
            thrownMessage = e.message
        }
        assertEquals("网页登录需要本机 Chrome 或 Edge。", thrownMessage)
    }
}
