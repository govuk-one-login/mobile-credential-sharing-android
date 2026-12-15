package uk.gov.onelogin.sharing.holder.success

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.holder.SharingViewModel

class HolderSuccessViewModel(
    private val sharingViewModel: SharingViewModel,
    val dispatcher: CoroutineContext = Dispatchers.IO
) : ViewModel(),
    Resettable {
    override fun reset() {
        viewModelScope.launch { sharingViewModel.orchestrator.reset() }
    }
}
