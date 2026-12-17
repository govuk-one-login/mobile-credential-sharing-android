package uk.gov.onelogin.sharing.orchestration.holder.session

import junit.framework.TestCase.assertFalse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.orchestration.holder.session.data.HolderSessionContextStub.holderSessionContextStub
import uk.gov.onelogin.sharing.orchestration.session.FakeSessionFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HolderSessionManagerTest {
    private val logger = MemorisedLogger()

    private val firstState = MutableStateFlow<HolderSessionState>(HolderSessionState.NotStarted)
    private val secondState = MutableStateFlow<HolderSessionState>(HolderSessionState.NotStarted)

    private val firstSession = HolderSessionImpl(logger, holderSessionContextStub, firstState)
    private val secondSession = HolderSessionImpl(logger, holderSessionContextStub, secondState)

    private val sessionFactory = FakeSessionFactory(firstSession, secondSession)

    private val wipedContext = HolderSessionContext(
        sessionUuid = holderSessionContextStub.sessionUuid,
        keyPair = null,
        engagement = "",
        qrCode = ""
    )

    private fun TestScope.createManager() = HolderSessionManager(
        parentScope = backgroundScope,
        factory = sessionFactory,
        dispatcher = StandardTestDispatcher(testScheduler)
    )

    @Test
    fun `starts with no session`() = runTest {
        val manager = createManager()
        runCurrent()

        assertNull(manager.current)
        assertNull(manager.state.value)
        assertEquals(0, sessionFactory.createCount)
    }

    @Test
    fun `open creates a session and exposes its state`() = runTest {
        val manager = createManager()
        val opened = manager.open()
        runCurrent()

        assertSame(firstSession, opened)
        assertSame(firstSession, manager.current)
        assertEquals(HolderSessionState.NotStarted, manager.state.value)
        assertEquals(1, sessionFactory.createCount)
    }

    @Test
    fun `open does nothing when a session already exists`() = runTest {
        val manager = createManager()
        manager.open()

        val second = manager.open()

        assertNull(second)
        assertSame(firstSession, manager.current)
        assertEquals(1, sessionFactory.createCount)
    }

    @Test
    fun `state follows the current session`() = runTest {
        val manager = createManager()
        manager.open()
        runCurrent()

        firstState.value = HolderSessionState.ReadyToPresent
        runCurrent()

        assertEquals(HolderSessionState.ReadyToPresent, manager.state.value)
    }

    @Test
    fun `release drops the current session`() = runTest {
        val manager = createManager()
        manager.open()
        runCurrent()

        manager.release()
        runCurrent()

        assertNull(manager.current)
        assertNull(manager.state.value)
    }

    @Test
    fun `release wipes the session context`() = runTest {
        val manager = createManager()
        manager.open()
        firstSession.updateSessionContext {
            it.copy(skDevice = byteArrayOf(1), sessionTranscriptBytes = byteArrayOf(2))
        }

        manager.release()

        assertEquals(wipedContext, firstSession.sessionContext)
    }

    @Test
    fun `release does nothing where there is no session`() = runTest {
        val manager = createManager()

        manager.release()

        assertNull(manager.current)
    }

    @Test
    fun `release cancels work launched for the session`() = runTest {
        val manager = createManager()
        manager.open()
        val job = manager.launch { awaitCancellation() }
        runCurrent()

        manager.release()
        runCurrent()

        assertTrue(checkNotNull(job).isCancelled)
    }

    @Test
    fun `launch does nothing where there is no session`() = runTest {
        val manager = createManager()

        val job = manager.launch {  }

        assertNull(job)
    }

    @Test
    fun `launch passes the session the work was started for`() = runTest {
        val manager = createManager()
        manager.open()
        val received = CompletableDeferred<HolderSession>()

        manager.launch { received.complete(it) }
        runCurrent()

        assertSame(firstSession, received.await())
    }

    @Test
    fun `replace opens a new session`() = runTest {
        val manager = createManager()
        manager.open()
        runCurrent()

        val replaced = manager.replace()
        runCurrent()

        assertSame(secondSession, replaced)
        assertSame(secondSession, manager.current)
        assertEquals(2, sessionFactory.createCount)
    }

    @Test
    fun `replace wipes the old session context and leaves the new one untouched`() = runTest {
        val manager = createManager()
        manager.open()

        manager.replace()

        assertEquals(wipedContext, firstSession.sessionContext)
        assertEquals(holderSessionContextStub, secondSession.sessionContext)
    }

    @Test
    fun `replace swaps to a new session that is equal to the old one`() = runTest {
        val manager = createManager()
        manager.open()
        assertEquals(firstSession, secondSession)

        manager.replace()

        assertSame(secondSession, manager.current)
    }

    @Test
    fun `replace moves straight to the new session state`() = runTest {
        val manager = createManager()
        manager.open()
        firstState.value = HolderSessionState.ReadyToPresent
        secondState.value = HolderSessionState.PresentingEngagement(
            EngagementPresentation(
                qrPayload = null,
                cancelRequiresConfirmation = null
            )
        )
        runCurrent()

        manager.replace()
        runCurrent()

        assertEquals(secondState.value, manager.state.value)
        assertTrue(manager.state.value is HolderSessionState.PresentingEngagement)
    }

    @Test
    fun `replace cancels work launched for the old session`() = runTest {
        val manager = createManager()
        manager.open()
        val job = manager.launch { awaitCancellation() }
        runCurrent()

        manager.replace()
        runCurrent()

        assertTrue(checkNotNull(job).isCancelled)
    }

    @Test
    fun `replace opens a session when there is none`() = runTest {
        val manager = createManager()

        val replaced = manager.replace()
        runCurrent()

        assertSame(firstSession, replaced)
        assertSame(firstSession, manager.current)
        assertEquals(1, sessionFactory.createCount)
    }

    @Test
    fun `post runs blocks in the order they were posted`() = runTest {
        val manager = createManager()
        val order = mutableListOf<Int>()

        manager.post { order += 1 }
        manager.post { order += 2 }
        manager.post { order += 3 }
        runCurrent()

        assertEquals(listOf(1, 2, 3), order)
    }

    @Test
    fun `postFor runs when the session is still current`() = runTest {
        val manager = createManager()
        val session = checkNotNull(manager.open())
        var ran = false

        manager.postFor(session) { ran = true }
        runCurrent()

        assertTrue(ran)
    }

    @Test
    fun `postFor skips work for a session released before it starts`() = runTest {
        val manager = createManager()
        val session = checkNotNull(manager.open())
        var ran = false

        manager.postFor(session) { ran = true }
        manager.release()
        runCurrent()

        assertFalse(ran)
    }

    @Test
    fun `postFor skips work for a session replaced before it starts`() = runTest {
        val manager = createManager()
        val session = checkNotNull(manager.open())
        var ran = false

        manager.postFor(session) { ran = true }
        manager.replace()
        runCurrent()

        assertFalse(ran)
    }

    @Test
    fun `postFor is not cancelled by a release once started`() = runTest {
        val manager = createManager()
        val session = checkNotNull(manager.open())
        val gate = CompletableDeferred<Unit>()
        var finished = false

        manager.postFor(session) {
            gate.await()
            finished = true
        }
        runCurrent()
        manager.release()
        gate.complete(Unit)
        runCurrent()

        assertTrue(finished)
    }
}
