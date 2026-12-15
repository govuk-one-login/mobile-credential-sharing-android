package uk.gov.onelogin.sharing.holder.cancellation

import androidx.lifecycle.ViewModel
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.holder.SharingViewModel

class HolderCancellationScreenViewModel(private val sharingViewModel: SharingViewModel) :
    ViewModel(),
    Resettable by sharingViewModel.orchestrator
