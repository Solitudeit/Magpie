package com.magpie.android.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class CoreProcessSupervisorTest {
    private class FakeManagedProcess(
        private val stderrText: String = "",
    ) : ManagedProcess {
        private val exitDeferred = CompletableDeferred<Int>()
        val gracefulStopCalled = AtomicBoolean(false)
        val forceStopCalled = AtomicBoolean(false)

        override val stderr: InputStream = ByteArrayInputStream(stderrText.toByteArray())
        override val isAlive: Boolean
            get() = !exitDeferred.isCompleted

        fun completeWith(code: Int) {
            exitDeferred.complete(code)
        }

        override suspend fun awaitExit(): Int = exitDeferred.await()

        override fun terminateGracefully() {
            gracefulStopCalled.set(true)
            exitDeferred.complete(0)
        }

        override fun terminateForcibly() {
            forceStopCalled.set(true)
            exitDeferred.complete(137)
        }
    }

    private fun sampleConfig(): CoreLaunchConfig = CoreLaunchConfig(
        executablePath = "/data/app/lib/arm64/libmagpie.so",
        args = listOf("web", "--addr", "127.0.0.1:3430", "--no-open", "--gateway"),
        env = mapOf("MAGPIE_WEB_KEY" to "0123456789abcdef0123456789abcdef"),
        managementPort = 3430,
        webKey = "0123456789abcdef0123456789abcdef",
        gatewayPort = 3425,
    )

    @Test
    fun transitionsStoppedToStartingToRunningAfterReadinessProbe() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val process = FakeManagedProcess()
        val probeAttempts = AtomicInteger(0)

        val supervisor = CoreProcessSupervisor(
            scope = scope,
            configFactory = { sampleConfig() },
            processRunner = ProcessRunner { process },
            readinessProbe = {
                probeAttempts.incrementAndGet() >= 2
            },
            onReady = { LanStartupResult(lanActive = false, warning = null) },
            ioDispatcher = dispatcher,
            delayFn = {},
        )

        assertEquals(GatewayStatus.STOPPED, supervisor.state.value.status)

        supervisor.start()
        assertEquals(GatewayStatus.RUNNING, supervisor.state.value.status)
        assertEquals(3430, supervisor.state.value.managementPort)
        assertEquals(2, probeAttempts.get())

        supervisor.stop()
    }

    @Test
    fun drainsWithSigtermAndTransitionsToStopped() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val process = FakeManagedProcess()
        val starts = AtomicInteger(0)

        val supervisor = CoreProcessSupervisor(
            scope = scope,
            configFactory = { sampleConfig() },
            processRunner = ProcessRunner {
                starts.incrementAndGet()
                process
            },
            readinessProbe = { true },
            onReady = { LanStartupResult(lanActive = false, warning = null) },
            ioDispatcher = dispatcher,
            delayFn = {},
        )

        supervisor.start()
        assertEquals(GatewayStatus.RUNNING, supervisor.state.value.status)

        supervisor.stop()
        advanceUntilIdle()

        assertTrue(process.gracefulStopCalled.get())
        assertEquals(GatewayStatus.STOPPED, supervisor.state.value.status)
        assertEquals(1, starts.get())
    }

    @Test
    fun restartsWithBackoffAndEntersErrorAfterThreeConsecutiveCrashes() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val recordedDelays = CopyOnWriteArrayList<Long>()
        val processes = mutableListOf<FakeManagedProcess>()
        var fakeClockMs = 1_000L

        val supervisor = CoreProcessSupervisor(
            scope = scope,
            configFactory = { sampleConfig() },
            processRunner = ProcessRunner {
                val idx = processes.size + 1
                FakeManagedProcess(stderrText = "fatal crash #$idx\n").also { p ->
                    processes += p
                    // Fail immediately after start
                    p.completeWith(1)
                }
            },
            readinessProbe = { true },
            onReady = { LanStartupResult(lanActive = false, warning = null) },
            clockMs = {
                fakeClockMs += 500L
                fakeClockMs
            },
            ioDispatcher = dispatcher,
            delayFn = { ms -> recordedDelays.add(ms) },
        )

        supervisor.start()
        advanceUntilIdle()

        assertEquals(listOf(1_000L, 3_000L, 10_000L), recordedDelays.toList())
        assertEquals(4, processes.size)
        assertEquals(GatewayStatus.ERROR, supervisor.state.value.status)
        assertTrue(supervisor.logs.value.any { it.contains("fatal crash #4") })
    }

    @Test
    fun leavesRunningDuringBackoffAndTerminatesHungReadinessProcess() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val statusDuringDelay = CopyOnWriteArrayList<GatewayStatus>()
        val processes = mutableListOf<FakeManagedProcess>()
        var fakeClockMs = 1_000L

        val supervisor = CoreProcessSupervisor(
            scope = scope,
            configFactory = { sampleConfig() },
            processRunner = ProcessRunner {
                FakeManagedProcess(stderrText = "hung startup\n").also { processes += it }
            },
            readinessProbe = { false },
            onReady = { LanStartupResult(lanActive = false, warning = null) },
            clockMs = {
                fakeClockMs += 500L
                fakeClockMs
            },
            ioDispatcher = dispatcher,
            delayFn = { ms ->
                if (ms >= 1_000L) {
                    statusDuringDelay.add(supervisorStateRef!!.invoke())
                }
            },
            readinessMaxAttempts = 2,
        )
        supervisorStateRef = { supervisor.state.value.status }

        supervisor.start()
        advanceUntilIdle()

        assertTrue("Expected graceful terminate on hung process", processes.first().gracefulStopCalled.get())
        assertTrue("Status must never remain RUNNING during crash backoff", statusDuringDelay.all { it == GatewayStatus.STARTING })
        assertEquals(GatewayStatus.ERROR, supervisor.state.value.status)
    }

    @Test
    fun healthWatchdogRestartsFrozenProcessAfterConsecutiveFailures() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val processes = mutableListOf<FakeManagedProcess>()
        val probeCalls = AtomicInteger(0)
        var fakeClockMs = 1_000L

        val supervisor = CoreProcessSupervisor(
            scope = scope,
            configFactory = { sampleConfig() },
            processRunner = ProcessRunner {
                FakeManagedProcess().also { processes += it }
            },
            readinessProbe = {
                val n = probeCalls.incrementAndGet()
                // Call 1: initial startup ready
                // Calls 2..4: frozen process (3 consecutive watchdog failures)
                // Call 5+: restarted process ready (then test calls stop)
                n == 1 || n >= 5
            },
            onReady = { LanStartupResult(lanActive = false, warning = null) },
            clockMs = {
                fakeClockMs += 60_000L
                fakeClockMs
            },
            ioDispatcher = dispatcher,
            delayFn = { ms ->
                if (ms == 25_000L && processes.size >= 2) {
                    // Stop loop once the second healthy process is running
                    kotlinx.coroutines.awaitCancellation()
                }
            },
            healthCheckIntervalMs = 25_000L,
            healthFailureThreshold = 3,
        )

        supervisor.start()
        advanceUntilIdle()

        assertTrue("Frozen process must be terminated by watchdog", processes.first().gracefulStopCalled.get())
        assertEquals("Watchdog must restart a fresh core process", 2, processes.size)
        assertEquals(GatewayStatus.RUNNING, supervisor.state.value.status)

        supervisor.stop()
    }

    @Test
    fun healthWatchdogUsesCustomHealthProbeAndDynamicInterval() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val process = FakeManagedProcess()
        val readinessCalls = AtomicInteger(0)
        val healthCalls = AtomicInteger(0)
        val recordedIntervals = CopyOnWriteArrayList<Long>()
        var screenOn = true

        val supervisor = CoreProcessSupervisor(
            scope = scope,
            configFactory = { sampleConfig() },
            processRunner = ProcessRunner { process },
            readinessProbe = {
                readinessCalls.incrementAndGet()
                true
            },
            healthProbe = {
                healthCalls.incrementAndGet()
                screenOn = false
                true
            },
            healthCheckIntervalProvider = {
                if (screenOn) 25_000L else 90_000L
            },
            onReady = { LanStartupResult(lanActive = false, warning = null) },
            ioDispatcher = dispatcher,
            delayFn = { ms ->
                recordedIntervals.add(ms)
                if (recordedIntervals.size >= 2) {
                    kotlinx.coroutines.awaitCancellation()
                }
            },
            healthCheckIntervalMs = 25_000L,
            healthFailureThreshold = 3,
        )

        supervisor.start()
        advanceUntilIdle()

        assertEquals(1, readinessCalls.get())
        assertEquals(1, healthCalls.get())
        assertEquals(listOf(25_000L, 90_000L), recordedIntervals.toList())

        supervisor.stop()
    }

    private var supervisorStateRef: (() -> GatewayStatus)? = null
}
