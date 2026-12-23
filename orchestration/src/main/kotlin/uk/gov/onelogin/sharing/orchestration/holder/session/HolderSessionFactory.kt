package uk.gov.onelogin.sharing.orchestration.holder.session

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory

/**
 * [SessionFactory] implementation that provides new instances of [HolderSession].
 *
 * @see uk.gov.onelogin.sharing.orchestration.HolderOrchestrator
 */
@ContributesBinding(scope = AppScope::class)
class HolderSessionFactory(
    private val logger: Logger,
    private val contextFactory: SessionFactory<HolderSessionContext>
) : SessionFactory<HolderSession> {
    override fun create(): HolderSession = HolderSessionImpl(
        logger = logger,
        initialContext = contextFactory.create()
    )
}
