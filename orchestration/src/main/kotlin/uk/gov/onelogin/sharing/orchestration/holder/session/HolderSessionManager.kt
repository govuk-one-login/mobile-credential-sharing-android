package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory

/**
 * Owns the lifetime of a Holder's [HolderSession] and the thread it's used on.
 *
 * - At most one [HolderSession] exists at a time. There is none until [open] is called, and none
 * after [release].
 * - Everything that touches the session runs on a single-threaded [dispatcher]. Callers enter it
 * with [post] or [run].
 * - Work tied to a session runs in that session's own scope via [launch], which is called when the
 * session is released or replaced.
 * - A session that is released or replaced is wiped first, its [HolderSessionContext] is reset,
 * so the session no longer references any key material.
 */
class HolderSessionManager(
    parentScope: CoroutineScope,
    private val factory: SessionFactory<HolderSession>,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)
) {
    private val scope = CoroutineScope(
        parentScope.coroutineContext +
            SupervisorJob(parentScope.coroutineContext[Job]) +
            dispatcher
    )
    private val sessionSlot = MutableStateFlow<Slot?>(null)
    private var sessionScope: CoroutineScope? = null

    /**
     * The current session state, or null when there is no session
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<HolderSessionState?> = sessionSlot
        .flatMapLatest { it?.session?.currentState ?: flowOf(null) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * The current session, or null when there is none
     */
    val current: HolderSession? get() = sessionSlot.value?.session

    /**
     * Creates a new session if there isn't one
     */
    fun open(): HolderSession? {
        if (sessionSlot.value != null) return null
        return createSession()
    }

    /**
     * Cancels the current session's work, wipes it, and drops it. No-op when session is null
     */
    fun release() {
        val old = current ?: return
        dispose(old)
        sessionSlot.value = null
    }

    /**
     * Swaps the current session for a new one, without passing through "no session". The session's
     * work is cancelled. Opens a new session when there is none.
     */
    fun replace(): HolderSession {
        current?.let(::dispose)
        return createSession()
    }

    /**
     * Runs [block] on the session thread without waiting for it
     */
    fun post(block: suspend CoroutineScope.() -> Unit): Job = scope.launch(block = block)

    /**
     * Runs [block] on the session thread, but only if [session] is still current. Once started,
     * it's not cancelled by release or replace - Use if for work that must complete, e.g.
     * termination.
     */
    fun postFor(session: HolderSession, block: suspend CoroutineScope.() -> Unit): Job =
        scope.launch { if (current === session) block() }

    /**
     * Runs [block] in the current session's scope. The work is cancelled if teh session is
     * released or replaced.
     */
    fun launch(block: suspend CoroutineScope.(HolderSession) -> Unit): Job? {
        val target = current ?: return null
        val targetScope = sessionScope ?: return null
        return targetScope.launch { block(target) }
    }

    private fun createSession(): HolderSession {
        val created = factory.create()
        sessionScope = CoroutineScope(
            scope.coroutineContext + SupervisorJob(scope.coroutineContext.job)
        )
        sessionSlot.value = Slot(created)
        return created
    }

    private fun dispose(old: HolderSession) {
        sessionScope?.cancel()
        sessionScope = null
        old.updateSessionContext(::wiped)
    }

    private fun wiped(ctx: HolderSessionContext) = HolderSessionContext(
        sessionUuid = ctx.sessionUuid,
        keyPair = null,
        engagement = "",
        qrCode = ""
    )

    /**
     * [MutableStateFlow] ignores a new HolderSession that equals the old one, so swapping two
     * equal sessions would be lost.
     */
    private class Slot(val session: HolderSession)
}
