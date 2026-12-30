package uk.gov.onelogin.sharing.e2e

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Runs a command, printing its output to the test log, and fails if it fails or times out. */
internal fun runCommand(vararg command: String, timeout: Duration) {
    val process = ProcessBuilder(*command)
        .directory(Paths.rootDir)
        .inheritIO()
        .start()
    if (!process.waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)) {
        process.destroyForcibly()
        error("'${command.joinToString(" ")}' did not finish in $timeout")
    }
    check(process.exitValue() == 0) {
        "'${command.joinToString(" ")}' failed with exit code ${process.exitValue()}"
    }
}

/** A command that keeps running while the test does other things. Its output goes to [log]. */
internal class BackgroundProcess(
    private val description: String,
    private val log: File,
    vararg command: String,
    environment: Map<String, String> = emptyMap()
) {
    private val process: Process = ProcessBuilder(*command)
        .directory(Paths.rootDir)
        .redirectErrorStream(true)
        .redirectOutput(log)
        .apply { environment().putAll(environment) }
        .start()

    val isRunning: Boolean get() = process.isAlive

    /** Waits for the command to finish and fails the test if it didn't succeed. */
    fun awaitSuccess(timeout: Duration) {
        check(process.waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)) {
            "$description did not finish in $timeout. See ${log.path}"
        }
        check(process.exitValue() == 0) {
            "$description failed with exit code ${process.exitValue()}. See ${log.path}"
        }
    }

    /** Stops the command if it's still running. Safe to call more than once. */
    fun stop() {
        process.destroy()
        if (!process.waitFor(STOP_TIMEOUT.inWholeMilliseconds, TimeUnit.MILLISECONDS)) {
            process.destroyForcibly()
        }
    }

    private companion object {
        val STOP_TIMEOUT: Duration = 10.seconds
    }
}
