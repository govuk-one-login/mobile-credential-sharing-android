package uk.gov.onelogin.sharing.orchestration.holder.session

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.util.UUID
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.cryptoService.cose.CoseKey
import uk.gov.onelogin.sharing.cryptoService.cryptography.Constants.ELLIPTIC_CURVE_ALGORITHM
import uk.gov.onelogin.sharing.cryptoService.cryptography.Constants.ELLIPTIC_CURVE_PARAMETER_SPEC
import uk.gov.onelogin.sharing.cryptoService.engagement.Engagement
import uk.gov.onelogin.sharing.cryptoService.secureArea.SessionSecurity
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory

@Inject
@ContributesBinding(
    scope = AppScope::class,
    binding = binding<SessionFactory<HolderSessionContext>>()
)
class HolderSessionContextFactory(
    private val logger: Logger,
    private val sessionSecurity: SessionSecurity,
    private val engagementGenerator: Engagement,
    private val trustedReaderCertificates: List<X509Certificate> = emptyList()
) : SessionFactory<HolderSessionContext> {
    override fun create(): HolderSessionContext {
        val uuid = UUID.randomUUID()

        val keyPair = sessionSecurity.generateEcKeyPair(
            algorithm = ELLIPTIC_CURVE_ALGORITHM,
            parameterSpec = ELLIPTIC_CURVE_PARAMETER_SPEC
        )

        val cosePublicKey = CoseKey.generateCoseKey(
            publicKey = keyPair?.public as ECPublicKey,
            logger = logger
        )

        val engagement = cosePublicKey.let { coseKey ->
            engagementGenerator.qrCodeEngagement(
                coseKey,
                uuid
            )
        }

        val qrCode = "${Engagement.QR_CODE_SCHEME}$engagement"

        return HolderSessionContext(
            sessionUuid = uuid,
            keyPair = keyPair,
            engagement = engagement,
            qrCode = qrCode,
            trustedReaderCertificates = trustedReaderCertificates
        )
    }
}
