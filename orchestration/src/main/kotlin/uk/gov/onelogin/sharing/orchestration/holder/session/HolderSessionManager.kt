package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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
 * - A session that is released or replaced is wiped first - its [HolderSessionContext] is reset so
 * the session no longer references any key material.
 *
 * ## Threading
 *
 * Everything that touches the session runs on a single-threaded [dispatcher], so that accessing
 * and mutating it can't interleave with a release or replace.
 *
 * | Use | For | Lives |
 * |-----|-----|-------|
 * | [post] | Work that outlives a journey | As long as the manager |
 * | [launch] | Everything else | Until the session is released or replaced |
 *
 * Use [post] only when the work must run regardless if there's a session, or must finish after
 * the session has gone. In the orchestrator that encompasses three things:
 * - `start()`, which runs before there is a session to launch into
 * - The Bluetooth state collector, whichs live as long as the orchestrator
 * - The Bluetooth teardown queued by `release()`, which must finished after the session is gone.
 *
 * Everything else uses [launch]. Work launched for a session is canceled when that session is
 * released or replaced, so it can never act on a new session.
 *
 * Both run on the same thread, so neither needs locks/synchronisation. Code that suspends must
 * still check that the session it started with is current when it resumes.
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
     * Runs [block] on the session thread without waiting for it.
     *
     * The work is not tied to a session: it runs even if there is no current session, and it isn't
     * canceled by [release] or [replace]. Only use this for work that must outlive a journey (see
     * class documentation). For anything that belongs to a session, use [launch].
     */
    fun post(block: suspend CoroutineScope.() -> Unit): Job = scope.launch(block = block)

    /**
     * Runs [block] in the current session's scope. The work is canceled if the session is
     * released or replaced.
     *
     * The session is captured when this is called, not when the work runs. To set up work that
     * should only run later (e.g. a timer callback), pass [CoroutineStart.LAZY] and start the
     * returned job when it's due. A job whose session has gone is already canceled, and so does
     * nothing.
     */
    fun launch(
        start: CoroutineStart = CoroutineStart.DEFAULT,
        block: suspend CoroutineScope.(HolderSession) -> Unit
    ): Job? {
        val target = current ?: return null
        val targetScope = sessionScope ?: return null
        return targetScope.launch(start = start) { block(target) }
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
