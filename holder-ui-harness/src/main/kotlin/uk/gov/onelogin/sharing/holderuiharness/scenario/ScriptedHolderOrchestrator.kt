package uk.gov.onelogin.sharing.holderuiharness.scenario

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

/**
 * An [Orchestrator.Holder] that plays a [HolderScenario] instead of running the real journey.
 *
 * No Bluetooth, crypto or credential code is involved. The UI observes [holderSessionState] exactly
 * as it does with the real orchestrator.
 *
 * @param scenario The script to play.
 * @param stepDelayMs How long to wait between states in a multi-state script.
 */
internal class ScriptedHolderOrchestrator(
    private val scenario: HolderScenario,
    private val stepDelayMs: Long = DEFAULT_STEP_DELAY_MS
) : Orchestrator.Holder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playback: Job? = null

    private val _holderSessionState = MutableStateFlow<HolderSessionState>(
        HolderSessionState.NotStarted
    )
    override val holderSessionState: StateFlow<HolderSessionState> = _holderSessionState

    override fun start() {
        play(scenario.onStart(::emit))
    }

    override fun cancel() {
        play(scenario.onCancel)
    }

    override suspend fun confirmConsent() {
        play(scenario.onConfirmConsent)
    }

    override suspend fun denyConsent() {
        play(scenario.onDenyConsent)
    }

    override fun reset() {
        playback?.cancel()
        _holderSessionState.value = HolderSessionState.NotStarted
    }

    private fun emit(state: HolderSessionState) {
        _holderSessionState.value = state
    }

    @Synchronized
    private fun play(states: List<HolderSessionState>) {
        if (states.isEmpty()) return
        playback?.cancel()
        playback = scope.launch {
            states.forEachIndexed { index, state ->
                if (index > 0) delay(stepDelayMs)
                emit(state)
            }
        }
    }

    companion object {
        const val DEFAULT_STEP_DELAY_MS: Long = 1_500L
    }
}
