package com.magpie.android.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

interface ManagedProcess {
    val stderr: InputStream
    val isAlive: Boolean
    suspend fun awaitExit(): Int
    fun terminateGracefully()
    fun terminateForcibly()
}

fun interface ProcessRunner {
    fun launch(config: CoreLaunchConfig): ManagedProcess
}

class SystemProcessRunner : ProcessRunner {
    override fun launch(config: CoreLaunchConfig): ManagedProcess {
        val pb = ProcessBuilder(listOf(config.executablePath) + config.args)
        pb.redirectErrorStream(true)
        pb.environment().putAll(config.env)
        val process = pb.start()
        return object : ManagedProcess {
            override val stderr: InputStream = process.inputStream
            override val isAlive: Boolean
                get() = process.isAlive

            override suspend fun awaitExit(): Int = withContext(Dispatchers.IO) {
                process.waitFor()
            }

            override fun terminateGracefully() {
                process.destroy()
            }

            override fun terminateForcibly() {
                process.destroyForcibly()
            }
        }
    }
}
