package uk.gov.onelogin.sharing.e2e

import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

internal const val HOLDER_DEVICE = "emulator-5554"
internal const val VERIFIER_DEVICE = "emulator-5556"

/** Folders the end-to-end test reads from and writes to. */
internal object Paths {
    /** The repository root. The Gradle build passes it in as a system property. */
    val rootDir: File = File(requireNotNull(System.getProperty("e2e.rootDir")))

    /** Where logs, screenshots and Maestro results are written. The CI job uploads this folder. */
    val outputDir: File = File(rootDir, "build/e2e").apply { mkdirs() }

    val scriptsDir: File = File(rootDir, "scripts/test/e2e")
}

/** The two emulators. The commands for starting them are in `scripts/test/e2e/emulators`. */
internal object Emulators {
    private val script = File(Paths.scriptsDir, "emulators").path

    // Booting a fresh emulator can take several minutes on a CI runner.
    private val bootTimeout: Duration = 15.minutes
    private val quickTimeout: Duration = 2.minutes

    fun startHolder() = runCommand(script, "start-holder", timeout = bootTimeout)

    /** Starts the verifier with [poster] in its camera view, and points the camera at it. */
    fun startVerifierWithPoster(poster: File) =
        runCommand(script, "start-verifier", poster.path, timeout = bootTimeout)

    fun collectArtifacts() = runCommand(script, "collect-artifacts", timeout = quickTimeout)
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
        val results = File(Paths.outputDir, "maestro-$flow").apply { deleteRecursively() }
        return BackgroundProcess(
            "Maestro flow '$flow'",
            File(Paths.outputDir, "maestro-$flow.log"),
            "maestro",
            "--device",
            device,
            "test",
            "--test-output-dir",
            results.path,
            File(Paths.scriptsDir, "maestro/$flow.yaml").path,
            environment = environment
        )
    }

    /** Where the holder flow saves its screenshot of the QR code. */
    fun holderQrScreenshot(): File? = File(Paths.outputDir, "maestro-holder")
        .walkTopDown()
        .firstOrNull { it.name == "holder-qr.png" }
}
