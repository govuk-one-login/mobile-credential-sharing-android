package uk.gov.onelogin.sharing.holder.success

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.holder.SharingViewModel

@Inject
@ContributesIntoMap(SharingScope::class, binding = binding<ViewModel>())
@ViewModelKey
class HolderSuccessViewModel(
    private val sharingViewModel: SharingViewModel,
    val dispatcher: CoroutineContext = Dispatchers.IO
) : ViewModel(),
    Resettable {
    override fun reset() {
        viewModelScope.launch { sharingViewModel.orchestrator.reset() }
    }
}
