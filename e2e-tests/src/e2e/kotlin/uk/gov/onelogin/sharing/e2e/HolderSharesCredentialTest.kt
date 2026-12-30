package uk.gov.onelogin.sharing.e2e

import java.io.File
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import uk.gov.onelogin.sharing.e2e.E2eEnvironment.HOLDER_DEVICE
import uk.gov.onelogin.sharing.e2e.E2eEnvironment.VERIFIER_DEVICE
import uk.gov.onelogin.sharing.e2e.E2eEnvironment.outputDir

/**
 * The holder shows a QR code, the verifier scans it with its camera and connects over Bluetooth,
 * the holder agrees to share, and the verifier verifies the credential. Both apps run on separate
 * emulators with real Bluetooth between them.
 *
 * The holder flow keeps running while the verifier is set up. It waits on screen text until the
 * verifier has connected.
 */
class HolderSharesCredentialTest {
    @get:Rule
    val timeout: Timeout = Timeout.seconds(TEST_TIMEOUT_SECONDS)

    private var holderFlow: BackgroundProcess? = null

    @After
    fun tearDown() {
        holderFlow?.stop()
        Emulators.collectArtifacts()
    }

    @Test
    fun `holder shares a credential with the verifier over Bluetooth`() {
        Emulators.checkTools()
        Emulators.startHolder()

        val holder = Maestro.start(flow = "holder", device = HOLDER_DEVICE)
        holderFlow = holder

        val qrCode = readHolderQrCode(holder)
        assertEquals(
            Emulators.holderAdvertisedUuid(),
            QrCodes.serviceUuid(qrCode),
            "The QR code isn't for the session the holder is advertising"
        )

        val poster = File(outputDir, "qr-poster.png")
        QrCodes.render(qrCode, poster)
        Emulators.startVerifierWithPoster(poster)
        Emulators.aimVerifierCamera()

        Maestro.start(flow = "verifier", device = VERIFIER_DEVICE).awaitSuccess(FLOW_TIMEOUT)
        holder.awaitSuccess(FLOW_TIMEOUT)

        Emulators.report()
    }

    /** Waits for the holder flow to screenshot its QR code, then reads it. */
    private fun readHolderQrCode(holder: BackgroundProcess): String {
        val deadline = System.nanoTime() + QR_TIMEOUT.inWholeNanoseconds
        while (System.nanoTime() < deadline) {
            Maestro.holderQrScreenshot()?.let {
                Thread.sleep(SCREENSHOT_SETTLE.inWholeMilliseconds)
                return QrCodes.decode(it)
            }
            check(holder.isRunning) { "The holder flow stopped before showing the QR code" }
            Thread.sleep(POLL_INTERVAL.inWholeMilliseconds)
        }
        error("The holder didn't show a QR code within $QR_TIMEOUT")
    }

    private companion object {
        const val TEST_TIMEOUT_SECONDS = 20 * 60L
        val FLOW_TIMEOUT: Duration = 5.minutes
        val QR_TIMEOUT: Duration = 90.seconds
        val SCREENSHOT_SETTLE: Duration = 1.seconds
        val POLL_INTERVAL: Duration = 1.seconds
    }
}
