package uk.gov.onelogin.sharing.e2e

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val STOP_TIMEOUT: Duration = 10.seconds

/**
 * Runs a command and waits for it to finish. The command's output is returned, and printed to the
 * test log unless [echo] is false.
 *
 * @throws IllegalStateException if the command fails or runs longer than [timeout].
 */
internal fun runCommand(
    vararg command: String,
    timeout: Duration = 5.minutes,
    echo: Boolean = true,
    environment: Map<String, String> = emptyMap()
): String {
    val process = ProcessBuilder(*command)
        .directory(E2eEnvironment.rootDir)
        .redirectErrorStream(true)
        .apply { environment().putAll(environment) }
        .start()

    // Read on another thread so a full output buffer can't block the command.
    val output = StringBuilder()
    val reader = Thread { process.inputStream.bufferedReader().forEachLine(output::appendLine) }
        .apply { start() }

    if (!process.waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)) {
        process.destroyForcibly()
        reader.join()
        error("'${command.joinToString(" ")}' did not finish in $timeout:\n$output")
    }
    reader.join()
    if (echo) print(output)

    check(process.exitValue() == 0) {
        "'${command.joinToString(" ")}' failed with exit code ${process.exitValue()}:\n$output"
    }
    return output.toString()
}

/** A command that keeps running while the test does other things. Its output goes to [log]. */
internal class BackgroundProcess(
    private val description: String,
    private val log: File,
    vararg command: String,
    environment: Map<String, String> = emptyMap()
) {
    private val process: Process = ProcessBuilder(*command)
        .directory(E2eEnvironment.rootDir)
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
        if (process.isAlive) {
            process.destroy()
            if (!process.waitFor(STOP_TIMEOUT.inWholeMilliseconds, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
            }
        }
    }
}
