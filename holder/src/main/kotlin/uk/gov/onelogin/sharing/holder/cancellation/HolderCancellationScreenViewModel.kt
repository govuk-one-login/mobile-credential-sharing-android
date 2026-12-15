package uk.gov.onelogin.sharing.holder.cancellation

import androidx.lifecycle.ViewModel
import uk.gov.onelogin.sharing.core.Resettable
import uk.gov.onelogin.sharing.orchestration.Orchestrator

class HolderCancellationScreenViewModel(private val orchestrator: Orchestrator.Holder) :
    ViewModel(),
    Resettable by orchestrator
