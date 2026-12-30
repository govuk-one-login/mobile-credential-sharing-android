package uk.gov.onelogin.sharing.e2e

import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import uk.gov.onelogin.sharing.e2e.E2eEnvironment.HOLDER_DEVICE
import uk.gov.onelogin.sharing.e2e.E2eEnvironment.flowsDir
import uk.gov.onelogin.sharing.e2e.E2eEnvironment.outputDir
import uk.gov.onelogin.sharing.e2e.E2eEnvironment.scriptsDir

/** The two emulators. The grouped steps for starting them are in `scripts/test/e2e/emulators`. */
internal object Emulators {
    private val script = File(scriptsDir, "emulators").path

    // Booting a fresh emulator can take several minutes on a CI runner.
    private val bootTimeout = 15.minutes

    fun checkTools() {
        runCommand(script, "check-tools")
    }

    fun startHolder() {
        runCommand(script, "start-holder", timeout = bootTimeout)
    }

    fun startVerifierWithPoster(poster: File) {
        runCommand(script, "start-verifier", poster.path, timeout = bootTimeout)
    }

    fun aimVerifierCamera() {
        runCommand(script, "aim-camera")
    }

    fun report() {
        runCommand(script, "report")
    }

    fun collectArtifacts() {
        runCommand(script, "collect-artifacts")
    }

    /** The Bluetooth service UUID the holder is advertising, from its log. */
    fun holderAdvertisedUuid(): UUID {
        val log = runCommand(
            E2eEnvironment.adb,
            "-s",
            HOLDER_DEVICE,
            "logcat",
            "-d",
            echo = false
        )
        val line = log.lines().last { "BluetoothGattServer: addService" in it }
        return UUID.fromString(line.substringAfter("service: ").trim())
    }
}

/** Runs the Maestro flows that drive each emulator's screens. */
internal object Maestro {
    private val environment = mapOf(
        "MAESTRO_CLI_NO_ANALYTICS" to "1",
        "MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED" to "true"
    )

    /**
     * Starts [flow] on [device]. Its results go to a folder named after the flow, which is
     * cleared first so results from an earlier run can't be mistaken for this one.
     */
    fun start(flow: String, device: String): BackgroundProcess {
        File(outputDir, "maestro-$flow").deleteRecursively()
        return process(flow, device)
    }

    private fun process(flow: String, device: String) = BackgroundProcess(
        "Maestro flow '$flow'",
        File(outputDir, "maestro-$flow.log"),
        "maestro",
        "--device",
        device,
        "test",
        "--test-output-dir",
        File(outputDir, "maestro-$flow").path,
        File(flowsDir, "$flow.yaml").path,
        environment = environment
    )

    /** Where the holder flow saves its screenshot of the QR code. */
    fun holderQrScreenshot(): File? = File(outputDir, "maestro-holder")
        .walkTopDown()
        .firstOrNull { it.name == "holder-qr.png" }
}
