package uk.gov.onelogin.sharing.orchestration.holder.presentation

import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.EngagementPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.ProgressPresentation
import uk.gov.onelogin.sharing.prerequisites.api.MissingPrerequisite
import uk.gov.onelogin.sharing.prerequisites.api.Prerequisite
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites

/** The content and available controls of the current Holder view. */
data class HolderDisplayState(
    val presentation: HolderPresentation = HolderPresentation.Idle,
    val cancellation: HolderCancellation = HolderCancellation.Unavailable
) {
    fun userCanCancel(): Boolean = cancellation != HolderCancellation.Unavailable &&
        cancellation != HolderCancellation.Blocked

    fun hideCloseButton(): Boolean = when (cancellation) {
        HolderCancellation.Cancel, HolderCancellation.ConfirmCancel -> false
        else -> true
    }

    fun shouldConfirmCancellation(): Boolean = when (cancellation) {
        HolderCancellation.ConfirmCancel,
        HolderCancellation.ConfirmCancelWithoutClose,
        HolderCancellation.ConfirmDenial -> true

        else -> false
    }

    fun blocksSystemBack(): Boolean = cancellation == HolderCancellation.Blocked
}

enum class HolderCancellation {
    Unavailable,
    Cancel,
    ConfirmCancel,
    ConfirmCancelWithoutClose,
    ConfirmDenial,
    CancelWithoutClose,
    Blocked
}

sealed interface HolderPresentation {
    data object Idle : HolderPresentation

    data class Readiness(
        val missingPrerequisites: List<MissingPrerequisite>,
        val enableBluetoothDenied: Boolean = false,
        val onComplete: () -> Unit = {}
    ) : HolderPresentation {
        fun requiresBluetoothEnabled(): Boolean = missingPrerequisites.any {
            it.prerequisite == Prerequisite.BLUETOOTH &&
                it.getAction() == PrerequisiteAction.EnableBluetooth
        }

        fun requiresBluetoothPermission(): Boolean = missingPrerequisites.any {
            (it as? MissingPrerequisites.Bluetooth)?.state == BluetoothState.PermissionNotGranted
        }

        fun requiresBluetoothEnabledAfterDenial(): Boolean =
            enableBluetoothDenied && requiresBluetoothEnabled()
    }

    data class Engagement(val presentation: EngagementPresentation) : HolderPresentation
    data class Progress(val presentation: ProgressPresentation) : HolderPresentation
    data class Consent(val presentation: ConsentPresentation) : HolderPresentation
    data class Resolution(val outcome: HolderResolution) : HolderPresentation
}

sealed interface HolderResolution {
    data object Approved : HolderResolution
    data object Denied : HolderResolution
    data object UnfulfillableRequest : HolderResolution
    data object Cancelled : HolderResolution
    data class Failure(val kind: HolderFailureKind, val reason: String) : HolderResolution
}

enum class HolderFailureKind {
    Generic,
    BluetoothRestricted,
    BluetoothDisconnected
}

internal fun HolderPresentation.displayState(): HolderDisplayState = HolderDisplayState(
    presentation = this,
    cancellation = when (this) {
        is HolderPresentation.Readiness -> if (requiresBluetoothEnabledAfterDenial()) {
            HolderCancellation.CancelWithoutClose
        } else {
            HolderCancellation.Cancel
        }

        is HolderPresentation.Engagement -> when (presentation.cancelRequiresConfirmation) {
            true -> HolderCancellation.ConfirmCancel
            false -> HolderCancellation.Cancel
            null -> HolderCancellation.Unavailable
        }

        is HolderPresentation.Progress -> when {
            !presentation.isCancellable -> HolderCancellation.Blocked
            presentation.showCloseButton -> HolderCancellation.ConfirmCancel
            else -> HolderCancellation.ConfirmCancelWithoutClose
        }

        is HolderPresentation.Consent -> HolderCancellation.ConfirmDenial

        is HolderPresentation.Resolution, HolderPresentation.Idle -> HolderCancellation.Unavailable
    }
)
