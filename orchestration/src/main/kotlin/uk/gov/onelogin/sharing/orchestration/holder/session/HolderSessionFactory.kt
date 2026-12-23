package uk.gov.onelogin.sharing.orchestration.holder.session

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory

/**
 * [SessionFactory] implementation that provides new instances of [HolderSession].
 *
 * The session starts without key material. [HolderSessionManager] provides a
 * [HolderSessionContext] from [HolderSessionContextFactory] when the user starts sharing.
 *
 * @see uk.gov.onelogin.sharing.orchestration.HolderOrchestrator
 */
@ContributesBinding(scope = AppScope::class)
class HolderSessionFactory(private val logger: Logger) : SessionFactory<HolderSession> {
    override fun create(): HolderSession = HolderSessionImpl(
        logger = logger,
        initialContext = null
    )
}
