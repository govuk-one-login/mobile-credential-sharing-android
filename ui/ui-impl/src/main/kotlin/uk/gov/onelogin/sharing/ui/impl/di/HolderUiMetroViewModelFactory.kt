package uk.gov.onelogin.sharing.ui.impl.di

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import kotlin.reflect.KClass
import uk.gov.onelogin.sharing.core.SharingScope

/**
 * A concrete implementation of [MetroViewModelFactory] for the holder journey.
 *
 * Creates every holder [ViewModel] through Metro's dependency injection.
 */
@ContributesBinding(
    SharingScope::class,
    binding = binding<MetroViewModelFactory>()
)
class HolderUiMetroViewModelFactory(
    override val viewModelProviders: Map<KClass<out ViewModel>, () -> ViewModel>,
    override val assistedFactoryProviders: Map<
        KClass<out ViewModel>,
        () -> ViewModelAssistedFactory
        >,
    override val manualAssistedFactoryProviders:
    Map<KClass<out ManualViewModelAssistedFactory>, () -> ManualViewModelAssistedFactory>
) : MetroViewModelFactory()
