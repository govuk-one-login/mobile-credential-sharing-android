package uk.gov.onelogin.sharing.orchestration

import app.cash.turbine.test
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.FakePeripheralBluetoothTransport
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothState
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothTransport
import uk.gov.onelogin.sharing.core.sessionTimer.FakeSessionTimer
import uk.gov.onelogin.sharing.cryptoService.holder.FakeHolderCryptoService
import uk.gov.onelogin.sharing.cryptoService.usecases.FakeDecryptDeviceRequestUseCase
import uk.gov.onelogin.sharing.models.mdoc.sessionData.SessionDataStatus
import uk.gov.onelogin.sharing.orchestration.holder.credential.FakeCredentialRequestHandler
import uk.gov.onelogin.sharing.orchestration.holder.session.FakeAuthenticatedReaderRequestFactory
import uk.gov.onelogin.sharing.orchestration.holder.session.FakeConfirmConsentUseCase
import uk.gov.onelogin.sharing.orchestration.holder.session.FakeInboundMessageClassifier
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionContext
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionImpl
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionTerminator
import uk.gov.onelogin.sharing.orchestration.holder.session.InboundMessageType
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory
import uk.gov.onelogin.sharing.prerequisites.StubPrerequisiteGate
import uk.gov.onelogin.sharing.verification.reader.FakeReaderAuthentication

@OptIn(ExperimentalCoroutinesApi::class)
class HolderSessionLifecycleTest {
    @Test
    fun `an idle Holder allocates no Session and repeated start allocates once`() = runTest {
        val fixture = Fixture(backgroundScope)
        runCurrent()

        assertEquals("Sessions allocated before Share", 0, fixture.sessions.size)
        assertEquals(HolderSessionState.NotStarted, fixture.orchestrator.holderSessionState.value)

        fixture.orchestrator.start()
        fixture.orchestrator.start()
        runCurrent()

        assertEquals(1, fixture.sessions.size)
        assertEquals(1, fixture.transport.startCalls)
        assertTrue(
            fixture.orchestrator.holderSessionState.value is HolderSessionState.PresentingEngagement
        )
    }

    @Test
    fun `peer success remains available to a late collector after Bluetooth stops`() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.orchestrator.start()
        runCurrent()
        // Drive this fixture to the phase reached after the response has been sent.
        fixture.sessions.single().update(HolderSessionState.AwaitingVerifierResolution())
        runCurrent()

        fixture.transport.receivePeerTermination()
        runCurrent()

        assertEquals(listOf(false), fixture.transport.stopRequests)
        assertFalse(
            "Success published with Bluetooth shutdown pending",
            fixture.orchestrator.holderSessionState.value.isComplete()
        )

        fixture.transport.allowStop.complete(Unit)
        runCurrent()

        fixture.orchestrator.holderSessionState.test {
            assertEquals(HolderSessionState.Complete.Success(), awaitItem())
        }
        assertEquals(1, fixture.sessions.size)
        assertEquals(1, fixture.transport.completedStops)
    }

    @Suppress("DEPRECATION")
    @Test
    fun `reset after a completed share allocates nothing until the next Share`() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.transport.allowStop.complete(Unit)
        fixture.orchestrator.start()
        runCurrent()
        fixture.orchestrator.cancel()
        runCurrent()
        assertEquals(
            HolderSessionState.Complete.Cancelled,
            fixture.orchestrator.holderSessionState.value
        )

        fixture.orchestrator.reset()
        runCurrent()

        assertEquals("Sessions allocated after dismissal", 1, fixture.sessions.size)
        assertEquals(1, fixture.transport.startCalls)

        fixture.orchestrator.start()
        runCurrent()

        assertEquals(2, fixture.sessions.size)
        assertEquals(2, fixture.transport.startCalls)
    }

    @Test
    fun `cancelling during QR shutdown prevents a replacement Session`() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.orchestrator.start()
        runCurrent()
        fixture.fireEngagementTimer()

        backgroundScope.launch { fixture.fireEngagementTimer() }
        runCurrent()
        assertEquals(listOf(false), fixture.transport.stopRequests)

        fixture.orchestrator.cancel()
        runCurrent()
        assertEquals("Shutdown started twice", listOf(false), fixture.transport.stopRequests)

        fixture.transport.allowStop.complete(Unit)
        runCurrent()

        assertEquals(
            HolderSessionState.Complete.Cancelled,
            fixture.orchestrator.holderSessionState.value
        )
        assertEquals(1, fixture.sessions.size)
        assertEquals(1, fixture.transport.startCalls)
        assertEquals(1, fixture.transport.completedStops)
    }

    private class Fixture(scope: CoroutineScope) {
        private val logger = MemorisedLogger()
        private val engagementTimer = FakeSessionTimer()
        private val classifier = FakeInboundMessageClassifier().apply {
            typeToReturn = InboundMessageType.StatusOnly(SessionDataStatus.SESSION_TERMINATION)
        }

        val sessions = mutableListOf<HolderSessionImpl>()
        val transport = GatedTransport()
        val orchestrator = HolderOrchestrator(
            logger = logger,
            sessionFactory = SessionFactory {
                val id = sessions.size + 1
                HolderSessionImpl(
                    logger = logger,
                    initialContext = HolderSessionContext(
                        sessionUuid = UUID(0L, id.toLong()),
                        keyPair = null,
                        engagement = "engagement-$id",
                        qrCode = "qr-$id"
                    )
                ).also { sessions.add(it) }
            },
            prerequisiteGate = StubPrerequisiteGate(emptyList()),
            peripheralBluetoothTransport = transport,
            appCoroutineScope = scope,
            decryptDeviceRequestUseCase = FakeDecryptDeviceRequestUseCase(),
            holderCryptoService = FakeHolderCryptoService(),
            credentialRequestHandler = FakeCredentialRequestHandler(),
            confirmConsentUseCase = FakeConfirmConsentUseCase(),
            holderSessionTerminator = HolderSessionTerminator {
                transport.stop(sendEndCommand = true)
            },
            inboundMessageClassifier = classifier,
            sessionTimer = FakeSessionTimer(),
            authenticatedReaderRequestFactory = FakeAuthenticatedReaderRequestFactory(),
            readerAuthentication = FakeReaderAuthentication(),
            trustedReaderCertificates = emptyList(),
            engagementTimer = engagementTimer
        )

        suspend fun fireEngagementTimer() = checkNotNull(engagementTimer.onTimeout).invoke()
    }

    private class GatedTransport(
        private val delegate: FakePeripheralBluetoothTransport = FakePeripheralBluetoothTransport()
    ) : PeripheralBluetoothTransport by delegate {
        val allowStop = CompletableDeferred<Unit>()
        val stopRequests = mutableListOf<Boolean>()
        val completedStops get() = delegate.stopCalls
        val startCalls get() = delegate.startCalls

        override suspend fun stop(sendEndCommand: Boolean) {
            stopRequests += sendEndCommand
            allowStop.await()
            delegate.stop(sendEndCommand)
        }

        fun receivePeerTermination() {
            delegate.emitState(PeripheralBluetoothState.MessageReceived(byteArrayOf(20)))
        }
    }
}
