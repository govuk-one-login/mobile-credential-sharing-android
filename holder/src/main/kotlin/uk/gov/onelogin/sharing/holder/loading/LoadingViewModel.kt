package uk.gov.onelogin.sharing.holder.loading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.holder.SharingViewModel

class LoadingViewModel(
    private val sharingViewModel: SharingViewModel,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    fun logScreenView(type: LoadingScreenType, screenName: String) =
        viewModelScope.launch(dispatcher) {
            LoadingAnalytics.logScreenView(sharingViewModel.analyticsLogger, type, screenName)
        }
}
