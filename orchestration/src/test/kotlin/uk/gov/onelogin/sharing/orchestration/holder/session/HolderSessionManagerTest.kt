package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.orchestration.holder.session.data.HolderSessionContextStub.holderSessionContextStub
import uk.gov.onelogin.sharing.orchestration.session.FakeSessionFactory

@OptIn(ExperimentalCoroutinesApi::class)
class HolderSessionManagerTest {
    private val logger = MemorisedLogger()
    private val session = HolderSessionImpl(logger = logger, initialContext = null)
    private val firstContext = holderSessionContextStub.copy(qrCode = "first")
    private val secondContext = holderSessionContextStub.copy(qrCode = "second")
    private val sessionFactory = FakeSessionFactory(firstContext, secondContext)

    private fun TestScope.createManager(target: HolderSession = session) = HolderSessionManager(
        parentScope = backgroundScope,
        session = target,
        contextFactory = sessionFactory,
        dispatcher = StandardTestDispatcher(testScheduler)
    )

    @Test
    fun `a session built with a context is treated as a running journey`() = runTest {
        val manager = createManager(
            target = HolderSessionImpl(logger, holderSessionContextStub)
        )
        assertNotNull(manager.current)
    }

    @Test
    fun `state follows the current session`() = runTest {
        val manager = createManager()
        manager.start()

        session.update(HolderSessionState.ReadyToPresent)

        assertEquals(HolderSessionState.ReadyToPresent, manager.state.value)
    }

    @Test
    fun `starts with no journey or key material`() = runTest {
        val manager = createManager()

        assertNull(manager.current)
        assertNull(session.sessionContext)
        assertEquals(HolderSessionState.NotStarted, manager.state.value)
        assertEquals(0, sessionFactory.createCount)
    }

    @Test
    fun `start creates a new context`() = runTest {
        val manager = createManager()
        val started = manager.start()

        assertSame(session, started)
        assertSame(session, manager.current)
        assertSame(firstContext, session.sessionContext)
        assertEquals(1, sessionFactory.createCount)
    }

    @Test
    fun `start does nothing when a journey is already running`() = runTest {
        val manager = createManager()
        manager.start()

        assertNull(manager.start())
        assertSame(firstContext, session.sessionContext)
        assertEquals(1, sessionFactory.createCount)
    }

    @Test
    fun `refresh swaps in a new context`() = runTest {
        val manager = createManager()
        manager.start()
        assertSame(firstContext, session.sessionContext)

        val refreshed = manager.refresh()

        assertSame(session, refreshed)
        assertSame(session, manager.current)
        assertSame(secondContext, session.sessionContext)
        assertEquals(2, sessionFactory.createCount)
    }

    @Test
    fun `refresh resets the state to NotStarted`() = runTest {
        val manager = createManager()
        manager.start()
        session.update(HolderSessionState.ReadyToPresent)

        manager.refresh()

        assertEquals(HolderSessionState.NotStarted, manager.state.value)
    }

    @Test
    fun `refresh cancels work launched for an old journey`() = runTest {
        val manager = createManager()
        manager.start()
        var canceled = false
        manager.launch {
            try {
                awaitCancellation()
            } finally {
                canceled = true
            }
        }
        runCurrent()

        manager.refresh()
        runCurrent()

        assertTrue(canceled)
    }

    @Test
    fun `refresh starts a new journey when none is running`() = runTest {
        val manager = createManager()

        val refreshed = manager.refresh()

        assertSame(session, refreshed)
        assertSame(session, manager.current)
        assertSame(firstContext, session.sessionContext)
        assertEquals(1, sessionFactory.createCount)
    }

    @Test
    fun `end drops the current context`() = runTest {
        val manager = createManager()
        manager.start()

        manager.end()

        assertNull(manager.current)
        assertNull(session.sessionContext)
    }

    @Test
    fun `end resets the state to NotStarted`() = runTest {
        val manager = createManager()
        manager.start()
        session.update(HolderSessionState.Complete.Cancelled)

        manager.end()

        assertEquals(HolderSessionState.NotStarted, manager.state.value)
    }

    @Test
    fun `end does nothing where there is no running journey`() = runTest {
        val manager = createManager()

        manager.end()

        assertNull(manager.current)
        assertEquals(0, sessionFactory.createCount)
    }

    @Test
    fun `end cancels work launched for the journey`() = runTest {
        val manager = createManager()
        manager.start()
        var canceled = false
        manager.launch {
            try {
                awaitCancellation()
            } finally {
                canceled = true
            }
        }
        runCurrent()

        manager.end()
        runCurrent()

        assertTrue(canceled)
    }

    @Test
    fun `launch does nothing where there is no journey`() = runTest {
        val manager = createManager()
        assertNull(manager.launch { })
    }

    @Test
    fun `launch passes the session the work was started for`() = runTest {
        val manager = createManager()
        manager.start()
        var received: HolderSession? = null

        manager.launch { received = it }
        runCurrent()

        assertSame(session, received)
    }

    @Test
    fun `a lazily launched job runs when started`() = runTest {
        val manager = createManager()
        manager.start()
        var ran = false

        val job = checkNotNull(
            manager.launch(CoroutineStart.LAZY) {
                ran = true
            }
        )
        runCurrent()
        assertTrue(!ran)

        job.start()
        runCurrent()

        assertTrue(ran)
    }

    @Test
    fun `a lazily launched job never runs once its journey has ended`() = runTest {
        val manager = createManager()
        manager.start()
        var ran = false
        val job = manager.launch(CoroutineStart.LAZY) {
            ran = true
        }

        manager.end()
        job?.start()
        runCurrent()

        assertTrue(!ran)
    }

    @Test
    fun `a lazily launched job never runs its journey is refreshed`() = runTest {
        val manager = createManager()
        manager.start()
        var ran = false
        val job = manager.launch(CoroutineStart.LAZY) {
            ran = true
        }

        manager.refresh()
        job?.start()
        runCurrent()

        assertTrue(!ran)
    }

    @Test
    fun `post runs blocks in the order they were posted with or without a journey`() = runTest {
        val manager = createManager()
        val order = mutableListOf<Int>()

        manager.post { order += 1 }
        manager.post { order += 2 }
        manager.post { order += 3 }
        runCurrent()

        assertEquals(listOf(1, 2, 3), order)
    }
}
