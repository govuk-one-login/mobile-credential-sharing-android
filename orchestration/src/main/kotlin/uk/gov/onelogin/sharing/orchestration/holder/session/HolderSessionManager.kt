package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory

class HolderSessionManager(
    parentScope: CoroutineScope,
    private val session: HolderSession,
    private val contextFactory: SessionFactory<HolderSessionContext>,
    dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)
) {
    private val scope = CoroutineScope(
        parentScope.coroutineContext +
            SupervisorJob(parentScope.coroutineContext[Job]) +
            dispatcher
    )

    /**
     * A session built with a context is treated as a running journey
     */
    private var journeyScope: CoroutineScope? =
        if (session.sessionContext != null) newJourneyScope() else null

    /**
     * The session's state. [HolderSessionState.NotStarted] when no journey is running
     */
    val state: StateFlow<HolderSessionState> = session.currentState

    /**
     * The session while a journey is running, or `null` when there is none
     */
    val current: HolderSession? get() = session.takeIf { journeyScope != null }

    /**
     * Starts a journey by creating a new context. Returns `null` and does nothing if already
     * running.
     */
    fun start(): HolderSession? {
        if (journeyScope != null) return null
        return activate()
    }

    /**
     * Ends the current journey, if any, and starts a new one with a new context.
     */
    fun refresh(): HolderSession {
        if (journeyScope != null) deactivate()
        return activate()
    }

    /**
     * Ends the current journey: cancels its work, drops its context, and resets the state to
     * [HolderSessionState.NotStarted]. No-op when no journey is running.
     */
    fun end() {
        if (journeyScope == null) return
        deactivate()
    }

    /**
     * Runs [block] on the session thread without waiting for it.
     *
     * The work is not tied to a journey: it runs even when there is no journey running, and it
     * isn't canceled when a journey ends or is refreshed. Only use this for work that must
     * outlive a journey. For anything that belongs to a journey, use [launch].
     */
    fun post(block: suspend CoroutineScope.() -> Unit): Job = scope.launch(block = block)

    /**
     * Runs [block] in the current journey's scope, on the session thread. The block receives the
     * session.
     *
     * The work is canceled if that journey ends or is refreshed, so it never acts on a newer one.
     * Returns `null`, and runs nothing, when no journey is running.
     *
     * The journey is captured when this is called, not when the work runs. To set up work that
     * should only run later, e.g. a timer callback, pass [CoroutineStart.LAZY] and start the
     * returned job when it's due. If the journey has ended by then, the job will have been
     * canceled with it and starting it will do nothing.
     */
    fun launch(
        start: CoroutineStart = CoroutineStart.DEFAULT,
        block: suspend CoroutineScope.(HolderSession) -> Unit
    ): Job? {
        val target = journeyScope ?: return null
        return target.launch(start = start) { block(session) }
    }

    private fun deactivate() {
        journeyScope?.cancel()
        journeyScope = null
        session.replaceSessionContext(null)
        session.update(HolderSessionState.NotStarted)
    }

    private fun activate(): HolderSession {
        session.replaceSessionContext(contextFactory.create())
        journeyScope = newJourneyScope()
        return session
    }

    private fun newJourneyScope(): CoroutineScope = CoroutineScope(
        scope.coroutineContext + SupervisorJob(scope.coroutineContext.job)
    )
}
