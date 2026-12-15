package uk.gov.onelogin.sharing.holder.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import uk.gov.onelogin.sharing.analytics.AnalyticsLoggerHelper.buttonEvent
import uk.gov.onelogin.sharing.core.SharingScope
import uk.gov.onelogin.sharing.holder.SharingViewModel
import uk.gov.onelogin.sharing.holder.consent.HolderConsentAnalyticsEvents.agreeAndShareButton
import uk.gov.onelogin.sharing.holder.consent.HolderConsentAnalyticsEvents.cancelAndGoBackButton
import uk.gov.onelogin.sharing.holder.consent.HolderConsentAnalyticsEvents.moreAboutDvsScreen
import uk.gov.onelogin.sharing.holder.consent.HolderConsentAnalyticsEvents.readPrivacyNoticeButton
import uk.gov.onelogin.sharing.holder.consent.HolderConsentAnalyticsEvents.reviewWhatYouWillShareScreen
import uk.gov.onelogin.sharing.holder.consent.reviewwhatyouwillshare.consentcard.ConsentAttributeResolver
import uk.gov.onelogin.sharing.holder.consent.reviewwhatyouwillshare.consentcard.ConsentCard
import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentDocument
import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

@Inject
@ContributesIntoMap(SharingScope::class, binding = binding<ViewModel>())
@ViewModelKey
class HolderConsentViewModel(
    private val sharingViewModel: SharingViewModel,
    private val showMoreAboutDvs: MutableStateFlow<Boolean> = MutableStateFlow(false),
    dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val presentation: Flow<ConsentPresentation> = sharingViewModel.orchestrator
        .holderSessionState
        .filterIsInstance<HolderSessionState.AwaitingUserConsent>()
        .map { it.presentation }

    val uiState: StateFlow<HolderConsentUiState> = combine(
        presentation,
        showMoreAboutDvs
    ) { presentation, showMoreAboutDvs ->
        presentation.firstDocumentAttributes
            ?.let(ConsentAttributeResolver::toDisplayAttributes)
            ?.let(ConsentCard::from)
        HolderConsentUiState.Loaded(
            privacyPolicyUrl = presentation.privacyPolicyUrl,
            card = presentation.documents.firstOrNull()
                ?.let(ConsentDocument::namespaceAttributes)
                ?.let(ConsentAttributeResolver::toDisplayAttributes)
                ?.let(ConsentCard::from),
            normalisedOrganizationName = presentation.normalisedOrganizationName,
            organizationName = presentation.organizationName,
            shouldShowMoreAboutDvs = showMoreAboutDvs,
            isBusy = presentation.isBusy
        )
    }.stateIn(
        viewModelScope.plus(dispatcher),
        SharingStarted.Eagerly,
        HolderConsentUiState.Loading
    )

    fun sendReviewWhatYouWillShareScreenEvent(screenName: String) = viewModelScope.launch {
        sharingViewModel.analyticsLogger.reviewWhatYouWillShareScreen(screenName)
    }

    fun sendMoreAboutDvsScreenEvent(name: String) = viewModelScope.launch {
        sharingViewModel.analyticsLogger.moreAboutDvsScreen(name)
    }

    fun onReadPrivacyNotice() = viewModelScope.launch {
        sharingViewModel.analyticsLogger.readPrivacyNoticeButton()
        showMoreAboutDvs.update { true }
    }

    fun onAccept() = viewModelScope.launch {
        sharingViewModel.analyticsLogger.agreeAndShareButton()
        sharingViewModel.orchestrator.confirmConsent()
    }

    fun onCancelAndGoBack() = viewModelScope.launch {
        sharingViewModel.analyticsLogger.cancelAndGoBackButton()
    }

    fun onOpenDvsPrivacyPolicy(buttonText: String) = viewModelScope.launch {
        sharingViewModel.analyticsLogger.buttonEvent(buttonText)
    }

    fun onDeny() = viewModelScope.launch {
        sharingViewModel.orchestrator.denyConsent()
    }

    fun dismissMoreAboutDvsScreen() = viewModelScope.launch {
        sharingViewModel.analyticsLogger.buttonEvent("Close")
        showMoreAboutDvs.update { false }
    }
}
