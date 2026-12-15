package uk.gov.onelogin.sharing.ui.impl.di

import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ViewModelGraph
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.holder.SharingViewModel

/**
 * Dependency graph for the holder screen ViewModels.
 *
 * This graph is scoped to [SharingScope] and its only input is the [SharingViewModel]. It is
 * deliberately a standalone graph rather than a graph extension of [HolderUiGraph], so the
 * ViewModels contributed to [SharingScope] cannot inject anything from the holder UI graph
 * directly (for example the orchestrator). They can only reach those dependencies through
 * [SharingViewModel].
 */
@DependencyGraph(scope = SharingScope::class)
interface SharingGraph : ViewModelGraph {

    /**
     * Factory for creating instances of [SharingGraph].
     */
    @DependencyGraph.Factory
    fun interface Factory {
        /**
         * Creates a new [SharingGraph] instance.
         *
         * @param sharingViewModel The shared ViewModel for the share credential journey.
         * @return A configured [SharingGraph] instance.
         */
        fun create(@Provides sharingViewModel: SharingViewModel): SharingGraph
    }
}
