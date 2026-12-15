package uk.gov.onelogin.sharing.holder.loading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger

class LoadingViewModel(
    private val analyticsLogger: AnalyticsLogger,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    fun logScreenView(type: LoadingScreenType, screenName: String) =
        viewModelScope.launch(dispatcher) {
            LoadingAnalytics.logScreenView(analyticsLogger, type, screenName)
        }
}
