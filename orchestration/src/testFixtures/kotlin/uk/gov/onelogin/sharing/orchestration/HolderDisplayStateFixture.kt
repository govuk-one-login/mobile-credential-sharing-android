package uk.gov.onelogin.sharing.orchestration

import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.StateFlow
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.toHolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState

/** Lets shared fixtures seed screens with the existing Holder phase test data. */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
internal fun StateFlow<HolderSessionState>.asFixtureDisplayState(): StateFlow<HolderDisplayState> {
    val source = this
    return object : StateFlow<HolderDisplayState> {
        override val value: HolderDisplayState get() = source.value.toHolderDisplayState()
        override val replayCache: List<HolderDisplayState> get() = listOf(value)

        override suspend fun collect(collector: FlowCollector<HolderDisplayState>): Nothing {
            var last: HolderDisplayState? = null
            return source.collect(
                FlowCollector { state ->
                    val next = state.toHolderDisplayState()
                    if (next != last) {
                        last = next
                        collector.emit(next)
                    }
                }
            )
        }
    }
}
