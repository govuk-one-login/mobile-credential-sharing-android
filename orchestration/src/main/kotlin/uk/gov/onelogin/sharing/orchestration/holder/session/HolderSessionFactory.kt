package uk.gov.onelogin.sharing.orchestration.holder.session

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.cryptoService.engagement.Engagement
import uk.gov.onelogin.sharing.cryptoService.secureArea.SessionSecurity
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory
import java.security.cert.X509Certificate

/**
 * [SessionFactory] implementation that provides new instances of [HolderSession].
 *
 * @see uk.gov.onelogin.sharing.orchestration.HolderOrchestrator
 */
@ContributesBinding(scope = AppScope::class)
class HolderSessionFactory(
    private val logger: Logger,
    private val sessionSecurity: SessionSecurity,
    private val engagementGenerator: Engagement,
    private val trustedReaderCertificates: List<X509Certificate> = emptyList(),
    private val contextFactory: SessionFactory<HolderSessionContext> = HolderSessionContextFactory(
        logger = logger,
        sessionSecurity = sessionSecurity,
        engagementGenerator = engagementGenerator,
        trustedReaderCertificates = trustedReaderCertificates
    )
) : SessionFactory<HolderSession> {
    override fun create(): HolderSession {
        return HolderSessionImpl(
            logger = logger,
            initialContext = contextFactory.create()
        )
    }
}
