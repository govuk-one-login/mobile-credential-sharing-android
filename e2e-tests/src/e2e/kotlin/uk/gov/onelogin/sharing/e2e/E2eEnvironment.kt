package uk.gov.onelogin.sharing.e2e

import java.io.File

/**
 * Locations and device names used by the end-to-end test. The Gradle build passes the two
 * directories in as system properties.
 */
internal object E2eEnvironment {
    const val HOLDER_DEVICE = "emulator-5554"
    const val VERIFIER_DEVICE = "emulator-5556"

    val rootDir: File = File(requireNotNull(System.getProperty("e2e.rootDir")))

    /** Where logs, screenshots and the QR poster are written. The CI job uploads this folder. */
    val outputDir: File = File(requireNotNull(System.getProperty("e2e.outputDir"))).apply {
        mkdirs()
    }

    val scriptsDir: File = File(rootDir, "scripts/test/e2e")
    val flowsDir: File = File(scriptsDir, "maestro")

    val adb: String = File(
        System.getenv("ANDROID_HOME")
            ?: "${System.getProperty("user.home")}/Library/Android/sdk",
        "platform-tools/adb"
    ).absolutePath
}
