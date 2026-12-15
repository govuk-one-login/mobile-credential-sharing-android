package uk.gov.onelogin.sharing.holder.loading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.holder.SharingViewModel

@Inject
@ContributesIntoMap(SharingScope::class, binding = binding<ViewModel>())
@ViewModelKey
class LoadingViewModel(
    private val sharingViewModel: SharingViewModel,
    private val analyticsLogger: AnalyticsLogger,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    fun logScreenView(type: LoadingScreenType, screenName: String) =
        viewModelScope.launch(dispatcher) {
            LoadingAnalytics.logScreenView(analyticsLogger, type, screenName)
        }
}
