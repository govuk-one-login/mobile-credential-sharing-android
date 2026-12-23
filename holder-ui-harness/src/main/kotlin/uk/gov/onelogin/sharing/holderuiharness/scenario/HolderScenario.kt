package uk.gov.onelogin.sharing.holderuiharness.scenario

import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

/**
 * A scripted Holder journey for the harness.
 *
 * Each list is played in order. The first state is emitted immediately and each following state is
 * emitted after the configured step delay. The last state stays until the User acts.
 *
 * Lambdas receive `emit`, which lets a state carry behaviour that moves the journey on, such as
 * [HolderSessionState.Preflight.onComplete].
 *
 * @param id Stable identifier used in the deep link and by automation. Never rename once a flow
 * depends on it.
 * @param title Short label shown on the scenario picker.
 * @param description What the tester should see and which actions move the journey on.
 * @param onStart States played when the UI starts the journey.
 * @param onConfirmConsent States played when the User agrees to share. Empty means no change.
 * @param onDenyConsent States played when the User declines to share.
 * @param onCancel States played when the User cancels the journey.
 */
internal data class HolderScenario(
    val id: String,
    val title: String,
    val description: String,
    val onStart: (emit: (HolderSessionState) -> Unit) -> List<HolderSessionState>,
    val onConfirmConsent: List<HolderSessionState> = emptyList(),
    val onDenyConsent: List<HolderSessionState> = listOf(
        HolderSessionState.Complete.Success(HolderSessionState.Complete.SuccessReason.Denied)
    ),
    val onCancel: List<HolderSessionState> = listOf(HolderSessionState.Complete.Cancelled)
)
