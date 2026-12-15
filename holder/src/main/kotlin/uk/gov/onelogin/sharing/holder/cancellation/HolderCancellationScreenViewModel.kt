package uk.gov.onelogin.sharing.holder.cancellation

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.holder.SharingViewModel

@Inject
@ContributesIntoMap(SharingScope::class, binding = binding<ViewModel>())
@ViewModelKey
class HolderCancellationScreenViewModel(private val sharingViewModel: SharingViewModel) :
    ViewModel(),
    Resettable by sharingViewModel.orchestrator
