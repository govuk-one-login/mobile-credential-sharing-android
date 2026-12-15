package uk.gov.onelogin.sharing.ui.impl.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Includes
import dev.zacsweers.metro.Provides
import java.security.cert.X509Certificate
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.orchestration.CredentialProvider
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator
import uk.gov.onelogin.sharing.sdk.api.shared.CredentialSharingAppGraph

/**
 * Dependency graph for the Holder UI.
 *
 * This graph is scoped to [HolderUiScope]. It depends on the [CredentialSharingAppGraph] for
 * core application dependencies, and exposes the dependencies needed to build the holder
 * ViewModels via their factories.
 *
 * The [Orchestrator.Holder] is constructed by this graph via constructor injection, so its
 * lifetime is bound to the Holder UI rather than the application.
 */
@DependencyGraph(
    scope = HolderUiScope::class,
    additionalScopes = [AppScope::class]
)
interface HolderUiGraph {

    /**
     * Factory for creating instances of [HolderUiGraph].
     */
    @DependencyGraph.Factory
    fun interface Factory {
        /**
         * Creates a new [HolderUiGraph] instance.
         *
         * @param appGraph The application-level dependency graph to include.
         * @param credentialProvider The [CredentialProvider] used to sign and fetch credentials.
         * @param trustedReaderCertificates The reader certificates trusted by the holder.
         * @return A configured [HolderUiGraph] instance.
         */
        fun create(
            @Includes appGraph: CredentialSharingAppGraph,
            @Provides credentialProvider: CredentialProvider,
            @Provides trustedReaderCertificates: List<X509Certificate>
        ): HolderUiGraph
    }

    fun appGraph(): CredentialSharingAppGraph

    fun holderOrchestrator(): Orchestrator.Holder

    fun resolvePrerequisiteAction(): ResolvePrerequisiteAction<HolderSessionState>

    fun retryPrerequisitesNavigator(): RetryPrerequisitesNavigator<HolderSessionState>
}
