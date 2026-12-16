package uk.gov.onelogin.sharing.orchestration

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.cryptoService.scanner.FakeQrParser
import uk.gov.onelogin.sharing.cryptoService.scanner.QrScanResult
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.verifier.session.VerifierSessionState

class FakeOrchestrator(
    val initialHolderState: MutableStateFlow<HolderSessionState> = MutableStateFlow(
        HolderSessionState.NotStarted
    ),
    val initialVerifierState: MutableStateFlow<VerifierSessionState> = MutableStateFlow(
        VerifierSessionState.NotStarted
    ),
    val parser: FakeQrParser = FakeQrParser(),
    var confirmConsentCount: Int = 0,
    var startCount: Int = 0,
    var cancelCount: Int = 0,
    var resetCount: Int = 0,
    var denyConsentCount: Int = 0,
    displayState: StateFlow<HolderDisplayState>? = null,
    private val onConfirmConsent: () -> Unit = {}
) : Orchestrator.Holder,
    Orchestrator.Verifier,
    Resettable {

    override val holderDisplayState: StateFlow<HolderDisplayState> =
        displayState ?: initialHolderState.asFixtureDisplayState()
    override val verifierSessionState: StateFlow<VerifierSessionState> = initialVerifierState
    var holderStopCount: Int = 0
        private set

    override suspend fun processQrCode(qrCode: String?) {
        when (val result = parser.parse(qrCode)) {
            is QrScanResult.Success -> {
                initialVerifierState.value =
                    VerifierSessionState.Connecting
            }

            is QrScanResult.Invalid -> {
                initialVerifierState.value =
                    VerifierSessionState.Complete.Failed(
                        error = SessionError(
                            message = result.rawValue,
                            exception = IllegalArgumentException("Qr Code is an unsupported format")
                        )
                    )
            }

            QrScanResult.NotFound -> Unit
        }
    }

    override fun start() {
        startCount++
    }

    override fun cancel() {
        cancelCount++
    }

    override fun stop() {
        holderStopCount++
        initialHolderState.value = HolderSessionState.NotStarted
    }

    override suspend fun confirmConsent() {
        confirmConsentCount++
        onConfirmConsent()
    }

    override suspend fun denyConsent() {
        cancelCount++
        denyConsentCount++
    }

    override fun reset() {
        startCount = 0
        cancelCount = 0
        resetCount++
    }
}
