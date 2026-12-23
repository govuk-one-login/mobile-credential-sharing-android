package uk.gov.onelogin.sharing.orchestration

import android.net.Uri
import app.cash.turbine.test
import com.google.testing.junit.testparameterinjector.KotlinTestParameters.namedTestValues
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import io.mockk.mockk
import java.security.GeneralSecurityException
import java.security.cert.X509Certificate
import java.util.UUID
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.instanceOf
import org.hamcrest.CoreMatchers.not
import org.hamcrest.MatcherAssert.assertThat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.FakePeripheralBluetoothTransport
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothState
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothTransport
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothTransportError
import uk.gov.onelogin.sharing.bluetooth.ble.DEVICE_ADDRESS
import uk.gov.onelogin.sharing.bluetooth.internal.core.SessionEndStates
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.core.engagement.EngagementTimingPolicy
import uk.gov.onelogin.sharing.core.sessionTimer.FakeSessionTimer
import uk.gov.onelogin.sharing.core.sessionTimer.SessionTimer
import uk.gov.onelogin.sharing.cryptoService.DeviceRequestStub.deviceRequest
import uk.gov.onelogin.sharing.cryptoService.DeviceRequestStub.deviceRequestStub
import uk.gov.onelogin.sharing.cryptoService.FakeSessionSecurity
import uk.gov.onelogin.sharing.cryptoService.cbor.decoders.DeviceRequestDecodingException
import uk.gov.onelogin.sharing.cryptoService.cbor.decoders.DeviceRequestValidationException
import uk.gov.onelogin.sharing.cryptoService.cbor.decoders.credential.AgeOverNNRequestLimitException
import uk.gov.onelogin.sharing.cryptoService.holder.DeviceSignatureException
import uk.gov.onelogin.sharing.cryptoService.holder.FakeHolderCryptoService
import uk.gov.onelogin.sharing.cryptoService.holder.HolderCryptoService
import uk.gov.onelogin.sharing.cryptoService.holder.HolderCryptoServiceImpl
import uk.gov.onelogin.sharing.cryptoService.usecases.FakeDecryptDeviceRequestUseCase
import uk.gov.onelogin.sharing.models.mdoc.sessionData.SessionDataStatus
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceRequest.DeviceRequest
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceRequest.DocRequest
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceRequest.ItemsRequest
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.Status
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.CANNOT_TRANSITION_TO_STATE
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.TRANSITION_SUCCESSFUL_TO_STATE
import uk.gov.onelogin.sharing.orchestration.OrchestratorStubs.LogMessages.START_ORCHESTRATION_ERROR
import uk.gov.onelogin.sharing.orchestration.OrchestratorStubs.LogMessages.START_ORCHESTRATION_SUCCESS
import uk.gov.onelogin.sharing.orchestration.holder.credential.CredentialRequestException
import uk.gov.onelogin.sharing.orchestration.holder.credential.CredentialRequestHandler
import uk.gov.onelogin.sharing.orchestration.holder.credential.FakeCredentialRequestHandler
import uk.gov.onelogin.sharing.orchestration.holder.credential.NoMatchTerminationCase
import uk.gov.onelogin.sharing.orchestration.holder.credential.ValidatedCredential
import uk.gov.onelogin.sharing.orchestration.holder.session.AuthenticatedReaderRequestFactory
import uk.gov.onelogin.sharing.orchestration.holder.session.ConfirmConsentUseCase
import uk.gov.onelogin.sharing.orchestration.holder.session.FakeAuthenticatedReaderRequestFactory
import uk.gov.onelogin.sharing.orchestration.holder.session.FakeConfirmConsentUseCase
import uk.gov.onelogin.sharing.orchestration.holder.session.FakeHolderSessionTerminator
import uk.gov.onelogin.sharing.orchestration.holder.session.FakeInboundMessageClassifier
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionContext
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionImpl
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionManager
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.consentPresentationStub
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.engagementPresentationStub
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.hiddenEngagementPresentationStub
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionTerminator
import uk.gov.onelogin.sharing.orchestration.holder.session.InboundMessageClassifier
import uk.gov.onelogin.sharing.orchestration.holder.session.InboundMessageType
import uk.gov.onelogin.sharing.orchestration.holder.session.data.CancellableHolderSessionStates
import uk.gov.onelogin.sharing.orchestration.holder.session.data.CompleteHolderSessionStates
import uk.gov.onelogin.sharing.orchestration.holder.session.data.HolderSessionContextStub.holderSessionContextStub
import uk.gov.onelogin.sharing.orchestration.holder.session.data.UncancellableHolderSessionStates
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.hasMissingPreflightPrerequisites
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.inPresentingEngagement
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.isAwaitingUserConsent
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.isAwaitingVerifierResolution
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.isCancelled
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.isFailed
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.isNotStarted
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.isProcessingEstablishment
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.isProcessingResponse
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers.isSuccessful
import uk.gov.onelogin.sharing.orchestration.session.FakeSessionFactory
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory
import uk.gov.onelogin.sharing.orchestration.session.matchers.FakeSessionFactoryMatchers.currentSessionState
import uk.gov.onelogin.sharing.orchestration.session.matchers.SessionErrorMatchers.hasReason
import uk.gov.onelogin.sharing.orchestration.session.matchers.SessionErrorReasonMatchers.isInvalidBluetoothState
import uk.gov.onelogin.sharing.orchestration.session.matchers.SessionErrorReasonMatchers.isUnrecoverablePrerequisite
import uk.gov.onelogin.sharing.orchestration.verificationrequest.MdlAttribute
import uk.gov.onelogin.sharing.prerequisites.StubPrerequisiteGate
import uk.gov.onelogin.sharing.prerequisites.api.MissingPrerequisite
import uk.gov.onelogin.sharing.prerequisites.api.Prerequisite
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteGate
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites
import uk.gov.onelogin.sharing.verification.reader.AuthenticatedReaderRequest
import uk.gov.onelogin.sharing.verification.reader.FakeReaderAuthentication
import uk.gov.onelogin.sharing.verification.reader.ReaderAuthentication
import uk.gov.onelogin.sharing.verification.reader.ReaderAuthenticationFailure
import uk.gov.onelogin.sharing.verification.reader.ReaderAuthenticationReason
import uk.gov.onelogin.sharing.verification.reader.ReaderAuthenticationResult

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(TestParameterInjector::class)
@Suppress("LargeClass")
class HolderOrchestratorTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scope = TestScope(mainDispatcherRule.testDispatcher)
    private val logger = MemorisedLogger()
    private val resetOrchestratorSessionLog = "Cleared Orchestrator holder session"
    private val startSessionAfterCompletionLog =
        "Starting an Orchestrator holder session after completing the previous journey"

    private var initialStates: MutableList<HolderSessionState> = mutableListOf(
        HolderSessionState.NotStarted,
        HolderSessionState.NotStarted
    )

    private var prerequisiteResponses: MutableList<MissingPrerequisite> = mutableListOf()

    private val gate by lazy {
        StubPrerequisiteGate(prerequisiteResponses)
    }

    private val fakeDecryptDeviceRequestUseCase = FakeDecryptDeviceRequestUseCase()

    private val fakeReaderAuthentication = FakeReaderAuthentication(
        resultToReturn = ReaderAuthenticationResult.Success(
            AuthenticatedReaderRequest(
                docRequest = mockk(relaxed = true),
                privacyPolicyUrl = mockk(relaxed = true),
                readerOrganizationName = "GOV.UK OneLogin Test"
            )
        )
    )

    private val sessionTimer = FakeSessionTimer()
    private val fakeCredentialRequestHandler = FakeCredentialRequestHandler().apply {
        resultToReturn = ValidatedCredential(
            credentialId = "test-credential-id",
            nameSpaces = byteArrayOf(0xA0.toByte()),
            issuerAuth = byteArrayOf(0x01)
        )
    }

    private fun createSessionFactory() = FakeSessionFactory(
        initialStates.map { initialState ->
            HolderSessionImpl(
                logger = logger,
                internalState = MutableStateFlow(initialState),
                initialContext = holderSessionContextStub
            )
        }
    )

    private fun createContextFactory() =
        FakeSessionFactory(List(4) { holderSessionContextStub.copy() })

    @SuppressWarnings("LongParameterList")
    private fun createOrchestrator(
        peripheralBluetoothTransport: PeripheralBluetoothTransport =
            FakePeripheralBluetoothTransport(),
        sessionFactory: SessionFactory<HolderSessionImpl> = createSessionFactory(),
        contextFactory: SessionFactory<HolderSessionContext> = createContextFactory(),
        sessionHasContext: Boolean = true,
        holderCryptoService: HolderCryptoService = HolderCryptoServiceImpl(
            sessionSecurity = FakeSessionSecurity(),
            logger = logger
        ),
        credentialRequestHandler: CredentialRequestHandler = fakeCredentialRequestHandler,
        confirmConsentUseCase: ConfirmConsentUseCase = FakeConfirmConsentUseCase(),
        holderSessionTerminator: HolderSessionTerminator = FakeHolderSessionTerminator(),
        inboundMessageClassifier: InboundMessageClassifier = FakeInboundMessageClassifier(),
        trustedReaderCertificates: List<X509Certificate> = emptyList(),
        authenticatedReaderRequestFactory: AuthenticatedReaderRequestFactory =
            FakeAuthenticatedReaderRequestFactory(),
        readerAuthentication: ReaderAuthentication = fakeReaderAuthentication,
        engagementTimer: SessionTimer = FakeSessionTimer(),
        prerequisiteGate: PrerequisiteGate = gate
    ) = HolderOrchestrator(
        logger = logger,
        sessionFactory = sessionFactory,
        contextFactory = contextFactory,
        prerequisiteGate = prerequisiteGate,
        peripheralBluetoothTransport = peripheralBluetoothTransport,
        appCoroutineScope = scope,
        decryptDeviceRequestUseCase = fakeDecryptDeviceRequestUseCase,
        holderCryptoService = holderCryptoService,
        credentialRequestHandler = credentialRequestHandler,
        confirmConsentUseCase = confirmConsentUseCase,
        holderSessionTerminator = holderSessionTerminator,
        inboundMessageClassifier = inboundMessageClassifier,
        sessionTimer = sessionTimer,
        readerAuthentication = readerAuthentication,
        trustedReaderCertificates = trustedReaderCertificates,
        authenticatedReaderRequestFactory = authenticatedReaderRequestFactory,
        engagementTimer = engagementTimer,
        sessionManager = HolderSessionManager(
            parentScope = scope,
            session = sessionFactory.create().apply {
                if (!sessionHasContext) replaceSessionContext(null)
            },
            contextFactory = contextFactory,
            dispatcher = mainDispatcherRule.testDispatcher
        )
    )

    @Test
    fun `Starting the Orchestrator journey navigates to the PresentingEngagement state`() =
        runTest {
            val sessionFactory = createSessionFactory()
            val orchestrator = createOrchestrator(sessionFactory = sessionFactory)
            backgroundScope.launch {
                orchestrator.holderSessionState.collect {}
            }
            orchestrator.start()

            assert(START_ORCHESTRATION_SUCCESS in logger)
            assert(START_ORCHESTRATION_ERROR !in logger)

            assertThat(
                orchestrator.holderSessionState.value,
                inPresentingEngagement()
            )

            assert(
                logger.any {
                    it.message.startsWith("Performed holder prerequisite checks: ")
                }
            )
        }

    @Test
    fun `Starting without meeting prerequisites then navigates to Preflight state`() = runTest {
        prerequisiteResponses.add(
            MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
        )
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(sessionFactory = sessionFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()

        assert(START_ORCHESTRATION_SUCCESS in logger)
        assert(START_ORCHESTRATION_ERROR !in logger)

        assertThat(
            orchestrator.holderSessionState.value,
            hasMissingPreflightPrerequisites(Prerequisite.BLUETOOTH)
        )
    }

    @Test
    fun `Starting with Bluetooth powered off does not mark Bluetooth enabling as denied`() =
        runTest {
            prerequisiteResponses.add(
                MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
            )
            val orchestrator = createOrchestrator()
            backgroundScope.launch {
                orchestrator.holderSessionState.collect {}
            }
            orchestrator.start()

            val state = orchestrator.holderSessionState.value as HolderSessionState.Preflight
            assertEquals(false, state.enableBluetoothDenied)
        }

    @Test
    fun `Rechecking while Bluetooth stays powered off marks Bluetooth enabling as denied`() =
        runTest {
            prerequisiteResponses.add(
                MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
            )
            val orchestrator = createOrchestrator()
            backgroundScope.launch {
                orchestrator.holderSessionState.collect {}
            }
            orchestrator.start()

            (orchestrator.holderSessionState.value as HolderSessionState.Preflight).onComplete()

            val state = orchestrator.holderSessionState.value as HolderSessionState.Preflight
            assertEquals(true, state.requiresBluetoothEnabledAfterDenial())
        }

    @Test
    fun `Rechecking after resolving permissions with Bluetooth off does not mark denial`() =
        runTest {
            prerequisiteResponses.add(
                MissingPrerequisites.Bluetooth(BluetoothState.PermissionNotGranted)
            )
            val orchestrator = createOrchestrator()
            backgroundScope.launch {
                orchestrator.holderSessionState.collect {}
            }
            orchestrator.start()

            prerequisiteResponses[0] = MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
            (orchestrator.holderSessionState.value as HolderSessionState.Preflight).onComplete()

            val state = orchestrator.holderSessionState.value as HolderSessionState.Preflight
            assertEquals(true, state.requiresBluetoothEnabled())
            assertEquals(false, state.enableBluetoothDenied)
        }

    @Test
    fun `Rechecking after Bluetooth is turned on presents engagement`() = runTest {
        prerequisiteResponses.add(
            MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
        )
        val orchestrator = createOrchestrator()
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()
        val preflight = orchestrator.holderSessionState.value as HolderSessionState.Preflight

        preflight.onComplete()
        prerequisiteResponses.clear()
        (orchestrator.holderSessionState.value as HolderSessionState.Preflight).onComplete()

        assertThat(
            orchestrator.holderSessionState.value,
            inPresentingEngagement()
        )
    }

    @Test
    fun `Incapable prerequisite check responses transition to failed`() = runTest {
        prerequisiteResponses.add(
            MissingPrerequisites.Bluetooth(BluetoothState.Unsupported)
        )
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(sessionFactory = sessionFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()

        assert(START_ORCHESTRATION_SUCCESS in logger)
        assert(START_ORCHESTRATION_ERROR !in logger)

        assertThat(
            orchestrator.holderSessionState.value,
            isFailed(
                hasReason(isUnrecoverablePrerequisite())
            )
        )
    }

    @Test
    fun `Starting the Orchestrator journey is possible when the journey is already complete`(
        @TestParameter(valuesProvider = CompleteHolderSessionStates::class)
        state: HolderSessionState
    ) = runTest {
        initialStates[0] = state
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(sessionFactory = sessionFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()

        assert(startSessionAfterCompletionLog in logger)
        assert(START_ORCHESTRATION_SUCCESS in logger)
        assert(START_ORCHESTRATION_ERROR !in logger)

        assertThat(
            orchestrator.holderSessionState.value,
            inPresentingEngagement()
        )
    }

    @Test
    fun `Orchestrator cannot be started when the User journey is already in progress`() = runTest {
        val orchestrator = createOrchestrator()

        orchestrator.start()

        orchestrator.start()

        assert(START_ORCHESTRATION_ERROR in logger)
    }

    @Test
    fun `Orchestrator cannot cancel invalid state transitions`(
        @TestParameter(valuesProvider = UncancellableHolderSessionStates::class)
        state: HolderSessionState
    ) = runTest {
        initialStates[0] = state
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(sessionFactory = sessionFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.cancel()

        if (!state.isComplete()) {
            assert(
                CANNOT_TRANSITION_TO_STATE.format(
                    state,
                    HolderSessionState.Complete.Cancelled
                ) in logger
            )
        }

        assertThat(
            orchestrator.holderSessionState.value,
            equalTo(state)
        )
    }

    @Test
    fun `Cancelling the User journey is based on the internal session state`(
        @TestParameter(valuesProvider = CancellableHolderSessionStates::class)
        state: HolderSessionState
    ) = runTest {
        initialStates[0] = state
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(sessionFactory = sessionFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.cancel()

        assert("$TRANSITION_SUCCESSFUL_TO_STATE ${HolderSessionState.Complete.Cancelled}" in logger)
        assert("$CANNOT_TRANSITION_TO_STATE ${HolderSessionState.Complete.Cancelled}" !in logger)
        assertThat(
            orchestrator.holderSessionState.value,
            isCancelled()
        )
    }

    @Test
    fun `Resetting the Orchestrator clears the HolderSession`() = runTest {
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(sessionFactory = sessionFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.reset()

        assert(resetOrchestratorSessionLog in logger)
        assertThat(
            sessionFactory,
            currentSessionState(isNotStarted())
        )
    }

    @Test
    fun `Constructing the orchestrator creates no key material`() = runTest {
        val sessionFactory = createSessionFactory()
        val contextFactory = createContextFactory()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            contextFactory = contextFactory,
            sessionHasContext = false
        )

        assertEquals(0, contextFactory.createCount)
        assertNull(sessionFactory.getCurrentSession().sessionContext)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)
    }

    @Test
    fun `Starting the orchestrator creates key material exactly once`() = runTest {
        val sessionFactory = createSessionFactory()
        val contextFactory = createContextFactory()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            contextFactory = contextFactory,
            sessionHasContext = false
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }

        orchestrator.start()
        orchestrator.start()
        advanceUntilIdle()

        assertEquals(1, contextFactory.createCount)
        assertNotNull(sessionFactory.getCurrentSession().sessionContext)
        assertThat(orchestrator.holderSessionState.value, inPresentingEngagement())
    }

    @Test
    fun `Entry points before starting do nothing`() = runTest {
        val contextFactory = createContextFactory()
        val holderSessionTerminator = FakeHolderSessionTerminator()
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            contextFactory = contextFactory,
            holderSessionTerminator = holderSessionTerminator,
            sessionHasContext = false
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }

        orchestrator.cancel()
        orchestrator.reset()
        orchestrator.confirmConsent()
        orchestrator.denyConsent()
        transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        advanceUntilIdle()

        assertEquals(0, contextFactory.createCount)
        assertEquals(0, holderSessionTerminator.terminateCalls)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)
    }

    @Test
    fun `Resetting the orchestrator creates no new key material`() = runTest {
        val contextFactory = createContextFactory()
        val orchestrator = createOrchestrator(contextFactory = contextFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect { }
        }

        orchestrator.reset()
        advanceUntilIdle()

        assertEquals(0, contextFactory.createCount)
    }

    @Test
    fun `Resetting the orchestrator drops the key material`() = runTest {
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(sessionFactory = sessionFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect { }
        }

        orchestrator.reset()
        advanceUntilIdle()

        assertNull(sessionFactory.getCurrentSession().sessionContext)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)
    }

    @Test
    fun `Releasing a live session tells the Verifier and drops the key material`() = runTest {
        val sessionFactory = createSessionFactory()
        val holderSessionTerminator = FakeHolderSessionTerminator()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            holderSessionTerminator = holderSessionTerminator
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }

        orchestrator.start()
        advanceUntilIdle()

        orchestrator.release()
        advanceUntilIdle()

        assertEquals(1, holderSessionTerminator.terminateCalls)
        assertNull(sessionFactory.getCurrentSession().sessionContext)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)
    }

    @Test
    fun `Releasing while sending termination tells the Verifier`() = runTest {
        initialStates[0] = HolderSessionState.SendingTermination
        val holderSessionTerminator = FakeHolderSessionTerminator()
        val orchestrator = createOrchestrator(holderSessionTerminator = holderSessionTerminator)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }

        orchestrator.release()
        advanceUntilIdle()

        assertEquals(1, holderSessionTerminator.terminateCalls)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)
    }

    @Test
    fun `Releasing a completed session does not contact the Verifier`() = runTest {
        initialStates[0] = HolderSessionState.Complete.Success()
        val holderSessionTerminator = FakeHolderSessionTerminator()
        val orchestrator = createOrchestrator(holderSessionTerminator = holderSessionTerminator)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }

        orchestrator.release()
        advanceUntilIdle()

        assertEquals(0, holderSessionTerminator.terminateCalls)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)
    }

    @Test
    fun `Releasing a session that never started does not contact the Verifier`() = runTest {
        val holderSessionTerminator = FakeHolderSessionTerminator()
        val orchestrator = createOrchestrator(holderSessionTerminator = holderSessionTerminator)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }

        orchestrator.release()
        advanceUntilIdle()

        assertEquals(0, holderSessionTerminator.terminateCalls)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)
    }

    @Test
    fun `Starting waits for a released session to finish telling the Verifier`() = runTest {
        val contextFactory = createContextFactory()
        val teardownGate = CompletableDeferred<Unit>()
        val orchestrator = createOrchestrator(
            contextFactory = contextFactory,
            holderSessionTerminator = HolderSessionTerminator { teardownGate.await() },
            sessionHasContext = false
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }

        orchestrator.start()
        advanceUntilIdle()

        orchestrator.release()
        orchestrator.start()
        advanceUntilIdle()

        assertEquals(1, contextFactory.createCount)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)

        teardownGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(2, contextFactory.createCount)
        assertTrue(orchestrator.holderSessionState.value is HolderSessionState.PresentingEngagement)
    }

    @Test
    fun `Releasing while a start is waiting for teardown cancels the start`() = runTest {
        val contextFactory = createContextFactory()
        val teardownGate = CompletableDeferred<Unit>()
        val orchestrator = createOrchestrator(
            contextFactory = contextFactory,
            holderSessionTerminator = HolderSessionTerminator { teardownGate.await() },
            sessionHasContext = false
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }

        orchestrator.start()
        advanceUntilIdle()

        orchestrator.release()
        orchestrator.start()
        orchestrator.release()
        advanceUntilIdle()

        teardownGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, contextFactory.createCount)
        assertEquals(HolderSessionState.NotStarted, orchestrator.holderSessionState.value)
    }

    @Test
    fun `Starting after releasing a session that never used Bluetooth does not wait`() = runTest {
        val contextFactory = createContextFactory()
        val orchestrator = createOrchestrator(
            contextFactory = contextFactory,
            holderSessionTerminator = HolderSessionTerminator { awaitCancellation() }
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }

        orchestrator.release()
        orchestrator.start()
        advanceUntilIdle()

        assertEquals(1, contextFactory.createCount)
        assertTrue(orchestrator.holderSessionState.value is HolderSessionState.PresentingEngagement)
    }

    @Test
    fun `Starting after a release creates new key material`() = runTest {
        val contextFactory = createContextFactory()
        val orchestrator = createOrchestrator(
            contextFactory = contextFactory,
            sessionHasContext = false
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }

        orchestrator.start()
        advanceUntilIdle()

        orchestrator.release()
        advanceUntilIdle()

        orchestrator.start()
        advanceUntilIdle()

        assertEquals(2, contextFactory.createCount)
        assertTrue(orchestrator.holderSessionState.value is HolderSessionState.PresentingEngagement)
    }

    @Test
    fun `Starting after a completed journey creates new key material`() = runTest {
        initialStates[0] = HolderSessionState.Complete.Cancelled
        val contextFactory = createContextFactory()
        val orchestrator = createOrchestrator(contextFactory = contextFactory)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect { }
        }

        orchestrator.start()

        assertEquals(1, contextFactory.createCount)
    }

    @Test
    fun `handles device connected state change`() = runTest {
        val peripheralBluetoothTransport = FakePeripheralBluetoothTransport()
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            peripheralBluetoothTransport = peripheralBluetoothTransport
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()

        peripheralBluetoothTransport.emitState(
            state = PeripheralBluetoothState.Connected(DEVICE_ADDRESS)
        )

        assert("Mdoc - Connected: $DEVICE_ADDRESS" in logger)
        assertThat(
            orchestrator.holderSessionState.value,
            isProcessingEstablishment()
        )
    }

    @Test
    fun `stops advertising when a device connects`() = runTest {
        val peripheralBluetoothTransport = FakePeripheralBluetoothTransport()
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            peripheralBluetoothTransport = peripheralBluetoothTransport
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()

        peripheralBluetoothTransport.emitState(
            state = PeripheralBluetoothState.Connected(DEVICE_ADDRESS)
        )
        advanceUntilIdle()

        assertEquals(1, peripheralBluetoothTransport.stopAdvertisingCalls)
        assertThat(
            orchestrator.holderSessionState.value,
            isProcessingEstablishment()
        )
    }

    @Test
    fun `ignores BLE state changes when session is already complete`() = runTest {
        initialStates = mutableListOf(
            HolderSessionState.Complete.Success()
        )

        val peripheralBluetoothTransport = FakePeripheralBluetoothTransport()
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            peripheralBluetoothTransport = peripheralBluetoothTransport
        )

        backgroundScope.launch { orchestrator.holderSessionState.collect {} }

        peripheralBluetoothTransport.emitState(
            PeripheralBluetoothState.Disconnected(DEVICE_ADDRESS, false)
        )

        assert("Session already complete, ignoring BLE state" in logger)
    }

    @Test
    fun `handles device disconnected state change`() = runTest {
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport = transport)

        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        orchestrator.holderSessionState.test {
            advanceUntilIdle()
            assertThat(awaitItem(), inPresentingEngagement())
            transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))

            assertThat(awaitItem(), isProcessingEstablishment())
            transport.emitState(PeripheralBluetoothState.Disconnected(DEVICE_ADDRESS, false))

            assertThat(awaitItem(), isFailed(hasReason(isInvalidBluetoothState())))
        }

        assert("Device $DEVICE_ADDRESS disconnected unexpectedly" in logger)
    }

    @Test
    fun `handles device disconnected state change when session ended`() = runTest {
        val peripheralBluetoothTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()

        peripheralBluetoothTransport.emitState(
            PeripheralBluetoothState.Disconnected(DEVICE_ADDRESS, true)
        )

        assert("BLE session terminated successfully via GATT End command" in logger)
    }

    @Test
    fun `handles error states`(@TestParameter error: PeripheralBluetoothTransportError) = runTest {
        val peripheralBluetoothTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport)
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()

        peripheralBluetoothTransport.emitState(
            PeripheralBluetoothState.Error(error)
        )

        assert("Mdoc - Error: ${error.message}" in logger)
    }

    @Test
    fun `logs end session event when session ends`() = runTest {
        val sessionFactory = createSessionFactory()
        val peripheralBluetoothTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralBluetoothTransport,
            sessionFactory = sessionFactory
        )

        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()
        advanceUntilIdle()

        peripheralBluetoothTransport.emitState(
            PeripheralBluetoothState.Ended(SessionEndStates.SUCCESS)
        )

        assertThat(
            orchestrator.holderSessionState.value,
            isCancelled()
        )

        assert("Mdoc - Ending session" in logger)
    }

    @Test
    fun `transitions to Success when session ends with SUCCESS in AwaitingVerifierResolution`() =
        runTest {
            initialStates[0] = HolderSessionState.AwaitingVerifierResolution()
            val sessionFactory = createSessionFactory()
            val peripheralBluetoothTransport = FakePeripheralBluetoothTransport()
            val orchestrator = createOrchestrator(
                peripheralBluetoothTransport = peripheralBluetoothTransport,
                sessionFactory = sessionFactory
            )

            backgroundScope.launch {
                orchestrator.holderSessionState.collect {}
            }
            orchestrator.start()
            advanceUntilIdle()
            peripheralBluetoothTransport.emitState(
                PeripheralBluetoothState.Ended(SessionEndStates.SUCCESS)
            )
            advanceUntilIdle()
            assertThat(
                orchestrator.holderSessionState.value,
                isSuccessful()
            )

            assert("Mdoc - Ending session" in logger)
        }

    @Test
    fun `shows error when fails to end session`() = runTest {
        val sessionFactory = createSessionFactory()
        val peripheralBluetoothTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralBluetoothTransport,
            sessionFactory = sessionFactory
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()

        peripheralBluetoothTransport.emitState(
            PeripheralBluetoothState.Ended(
                SessionEndStates.NOTIFY_CLIENT_FAILED
            )
        )

        assertThat(
            orchestrator.holderSessionState.value,
            isCancelled()
        )

        assert(
            "Mdoc - Error while ending session: ${SessionEndStates.NOTIFY_CLIENT_FAILED}" in logger
        )
    }

    @Test
    fun `decrypts device request when connected`() = runTest {
        val sessionFactory = createSessionFactory()
        val peripheralTransport = FakePeripheralBluetoothTransport()

        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            peripheralBluetoothTransport = peripheralTransport
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()
        advanceUntilIdle()

        val currentSession = sessionFactory.getCurrentSession()
        assertEquals(1u, currentSession.sessionContext?.decryptCounter)

        orchestrator.holderSessionState.test {
            assertEquals(
                HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(
                        qrPayload = holderSessionContextStub.qrCode
                    )
                ),
                awaitItem()
            )

            peripheralTransport.emitState(
                PeripheralBluetoothState.Connected(DEVICE_ADDRESS)
            )

            assertEquals(
                HolderSessionState.ProcessingEstablishment(),
                awaitItem()
            )

            peripheralTransport.emitState(
                PeripheralBluetoothState.MessageReceived(
                    byteArrayOf(1, 2, 3)
                )
            )

            assertThat(awaitItem(), isAwaitingUserConsent())
        }

        assertEquals(2u, currentSession.sessionContext?.decryptCounter)
    }

    /**
     * To be removed in: https://govukverify.atlassian.net/browse/DCMAW-23451 (EX2)
     */
    @Test
    fun `populates dummy authenticatedReaderRequest when trusted reader cert list is empty`() =
        runTest {
            val sessionFactory = createSessionFactory()
            val peripheralTransport = FakePeripheralBluetoothTransport()

            val orchestrator = createOrchestrator(
                sessionFactory = sessionFactory,
                peripheralBluetoothTransport = peripheralTransport,
                trustedReaderCertificates = emptyList()
            )
            backgroundScope.launch {
                orchestrator.holderSessionState.collect {}
            }
            orchestrator.start()
            advanceUntilIdle()

            peripheralTransport.emitState(
                PeripheralBluetoothState.Connected(DEVICE_ADDRESS)
            )
            peripheralTransport.emitState(
                PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
            )
            advanceUntilIdle()

            val authenticatedReaderRequest =
                sessionFactory.getCurrentSession()
                    .sessionContext
                    ?.authenticatedReaderRequest

            assertEquals(
                FakeAuthenticatedReaderRequestFactory.DEFAULT_PRIVACY_POLICY_URL,
                authenticatedReaderRequest?.privacyPolicyUrl.toString()
            )
            assertEquals(
                FakeAuthenticatedReaderRequestFactory.DEFAULT_ORGANISATION_NAME,
                authenticatedReaderRequest?.readerOrganizationName
            )
        }

    @Test
    fun `CBOR decoding failure builds termination SessionData and transitions to failed`() =
        runTest {
            fakeDecryptDeviceRequestUseCase.exception =
                IllegalArgumentException("CBOR decoding error")
            val peripheralTransport = FakePeripheralBluetoothTransport()
            val sessionFactory = createSessionFactory()
            val orchestrator = createOrchestrator(
                sessionFactory = sessionFactory,
                peripheralBluetoothTransport = peripheralTransport
            )
            backgroundScope.launch {
                orchestrator.holderSessionState.collect {}
            }
            orchestrator.start()
            advanceUntilIdle()

            peripheralTransport.emitState(
                PeripheralBluetoothState.Connected(DEVICE_ADDRESS)
            )
            peripheralTransport.emitState(
                PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
            )
            advanceUntilIdle()

            assertThat(
                orchestrator.holderSessionState.value,
                isFailed()
            )
        }

    @Test
    fun `decryption failure builds termination SessionData and transitions to failed`() = runTest {
        fakeDecryptDeviceRequestUseCase.exception =
            RuntimeException("Decryption failed")
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            peripheralBluetoothTransport = peripheralTransport
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect {}
        }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(
            PeripheralBluetoothState.Connected(DEVICE_ADDRESS)
        )
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        assertThat(
            orchestrator.holderSessionState.value,
            isFailed()
        )
    }

    @Test
    fun `parsing failure builds error SessionData with status 11 and transitions to failed`() =
        runTest {
            fakeDecryptDeviceRequestUseCase.exceptionAfterKeyDerivation =
                DeviceRequestDecodingException("CBOR decoding error")
            val fakeCryptoService = FakeHolderCryptoService()
            val peripheralTransport = FakePeripheralBluetoothTransport()
            val sessionFactory = createSessionFactory()
            val orchestrator = createOrchestrator(
                sessionFactory = sessionFactory,
                peripheralBluetoothTransport = peripheralTransport,
                holderCryptoService = fakeCryptoService
            )
            backgroundScope.launch {
                orchestrator.holderSessionState.collect {}
            }
            orchestrator.start()
            advanceUntilIdle()

            peripheralTransport.emitState(
                PeripheralBluetoothState.Connected(DEVICE_ADDRESS)
            )
            peripheralTransport.emitState(
                PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
            )
            advanceUntilIdle()

            assertEquals(
                Status.CBOR_DECODING_ERROR,
                fakeCryptoService.lastErrorDeviceResponseStatus
            )
            assertEquals(
                SessionDataStatus.SESSION_TERMINATION,
                fakeCryptoService.lastErrorSessionDataStatus
            )
            assertThat(orchestrator.holderSessionState.value, isFailed())
            assertEquals(0, peripheralTransport.stopCalls)
        }

    @Test
    fun `confirm consent builds device response and sends over BLE`() = runTest {
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptedToReturn = byteArrayOf(0x05, 0x06)
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            sessionFactory = sessionFactory
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        orchestrator.confirmConsent()
        advanceUntilIdle()

        assertArrayEquals(
            fakeDecryptDeviceRequestUseCase.skDeviceToReturn,
            fakeCryptoService.lastEncryptSkDevice
        )
        assertEquals(1u, fakeCryptoService.lastEncryptCounter)
        assertEquals(
            2u,
            sessionFactory.getCurrentSession().sessionContext?.encryptCounter
        )
        assertThat(orchestrator.holderSessionState.value, isAwaitingVerifierResolution())
    }

    @Test
    fun `confirm consent fails with CannotSendMessage when BLE send fails`() = runTest {
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptedToReturn = byteArrayOf(0x05, 0x06)
        val peripheralTransport = FakePeripheralBluetoothTransport()
        peripheralTransport.sendMessageResult = false
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            sessionFactory = sessionFactory
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        orchestrator.confirmConsent()
        advanceUntilIdle()

        assertThat(
            orchestrator.holderSessionState.value,
            isFailed(
                hasReason(instanceOf(SessionErrorReason.CannotSendMessage::class.java))
            )
        )
    }

    @Test
    fun `sign failure sends status 20 termination and transitions to failed`() = runTest {
        val fakeConfirmConsentUseCase = FakeConfirmConsentUseCase(
            exception = DeviceSignatureException("Signing failed")
        )
        val fakeCryptoService = FakeHolderCryptoService()
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            confirmConsentUseCase = fakeConfirmConsentUseCase
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(
                byteArrayOf(
                    1,
                    2,
                    3
                )
            )
        )
        advanceUntilIdle()

        orchestrator.confirmConsent()
        advanceUntilIdle()

        assertEquals(Status.OK, fakeCryptoService.lastErrorDeviceResponseStatus)
        assertEquals(
            SessionDataStatus.SESSION_TERMINATION,
            fakeCryptoService.lastErrorSessionDataStatus
        )
        assertEquals(1, peripheralTransport.sendMessageCalls)
        assertThat(orchestrator.holderSessionState.value, isFailed())
    }

    @Test
    fun `unexpected failure while sending device response terminates the session`() = runTest {
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptException = GeneralSecurityException("exception")
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        orchestrator.confirmConsent()
        advanceUntilIdle()

        assertEquals(
            SessionDataStatus.SESSION_TERMINATION,
            fakeCryptoService.lastErrorSessionDataStatus
        )
        assertEquals(1, peripheralTransport.sendMessageCalls)
        assertThat(orchestrator.holderSessionState.value, isFailed())
    }

    @Test
    fun `signing occurs in AwaitingUserConsent then transitions to ProcessingResponse`() = runTest {
        val consentGate = CompletableDeferred<Unit>()
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptedToReturn = byteArrayOf(0x05, 0x06)
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            confirmConsentUseCase = FakeConfirmConsentUseCase(gate = consentGate)
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        orchestrator.confirmConsent()
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

        consentGate.complete(Unit)
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isAwaitingVerifierResolution())
    }

    @Test
    fun `double tap on confirm consent only submits a single device response`() = runTest {
        val consentGate = CompletableDeferred<Unit>()
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptedToReturn = byteArrayOf(0x05, 0x06)
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            sessionFactory = sessionFactory,
            confirmConsentUseCase = FakeConfirmConsentUseCase(gate = consentGate)
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        // First tap: begins signing and suspends on the gate.
        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

        // Second tap while the first submission is still in flight: must be ignored.
        orchestrator.confirmConsent()
        advanceUntilIdle()

        // Release signing and let the (single) submission complete.
        consentGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, peripheralTransport.sendMessageCalls)
        assertEquals(1, fakeCryptoService.lastEncryptCounter?.toInt())
        assertEquals(
            2u,
            sessionFactory.getCurrentSession().sessionContext?.encryptCounter
        )
        assertThat(orchestrator.holderSessionState.value, isAwaitingVerifierResolution())
    }

    @Test
    fun `reset during signing discards the stale device response`() = runTest {
        val consentGate = CompletableDeferred<Unit>()
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptedToReturn = byteArrayOf(0x05, 0x06)
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            confirmConsentUseCase = FakeConfirmConsentUseCase(gate = consentGate)
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        // Begin signing; it suspends on the gate.
        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

        // Reset replaces the session while signing is in flight.
        orchestrator.reset()
        advanceUntilIdle()

        // Releasing the gate must not produce a device response on the new session.
        consentGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(0, peripheralTransport.sendMessageCalls)
        assertEquals(null, fakeCryptoService.lastEncryptCounter)
    }

    @Test
    fun `cancel then restart during signing discards the late device response`() = runTest {
        val consentGate = CompletableDeferred<Unit>()
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptedToReturn = byteArrayOf(0x05, 0x06)
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            sessionFactory = sessionFactory,
            confirmConsentUseCase = FakeConfirmConsentUseCase(gate = consentGate)
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        // Begin signing on the first session; it suspends on the local-auth gate.
        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

        // Cancel the in-flight session (marks the originating session complete) and then
        // restart a fresh journey while the first signing job is still suspended.
        orchestrator.cancel()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isCancelled())

        orchestrator.start()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, inPresentingEngagement())

        // Late completion of the original signing job must not reach the restarted session:
        // no device response is sent and no encryption is performed against the new session.
        consentGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(0, peripheralTransport.sendMessageCalls)
        assertEquals(null, fakeCryptoService.lastEncryptCounter)
        assertThat(orchestrator.holderSessionState.value, inPresentingEngagement())
    }

    @Test
    fun `deny during signing cancels signing and shares no credential`() = runTest {
        val consentGate = CompletableDeferred<Unit>()
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptedToReturn = byteArrayOf(0x05, 0x06)
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            confirmConsentUseCase = FakeConfirmConsentUseCase(gate = consentGate)
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        // Begin signing; it suspends on the gate.
        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

        // Deny while signing is in flight.
        orchestrator.denyConsent()
        advanceUntilIdle()

        // Releasing the gate must not send response.
        consentGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(null, fakeCryptoService.lastEncryptCounter)
        assertEquals(
            SessionDataStatus.SESSION_TERMINATION,
            fakeCryptoService.lastErrorSessionDataStatus
        )
        assertThat(orchestrator.holderSessionState.value, isSuccessful())
    }

    @Test
    fun `recoverable signing failure keeps session in AwaitingUserConsent`() = runTest {
        val fakeCryptoService = FakeHolderCryptoService()
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            confirmConsentUseCase = FakeConfirmConsentUseCase(
                exception = CredentialSigningException.Recoverable()
            )
        )
        orchestrator.holderSessionState.test {
            backgroundScope.launch { orchestrator.holderSessionState.collect {} }
            orchestrator.start()
            advanceUntilIdle()

            peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
            peripheralTransport.emitState(
                PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
            )
            advanceUntilIdle()

            orchestrator.confirmConsent()
            advanceUntilIdle()

            assertEquals(0, peripheralTransport.sendMessageCalls)
            assertEquals(null, fakeCryptoService.lastErrorSessionDataStatus)
            assertThat(expectMostRecentItem(), isAwaitingUserConsent())
        }
    }

    @Test
    fun `signing can be retried after a recoverable failure`() = runTest {
        val fakeCryptoService = FakeHolderCryptoService()
        fakeCryptoService.encryptedToReturn = byteArrayOf(0x05, 0x06)
        val peripheralTransport = FakePeripheralBluetoothTransport()
        // First execute() fails recoverably, the retry succeeds.
        val confirmConsentUseCase = FakeConfirmConsentUseCase(
            exception = CredentialSigningException.Recoverable(),
            failuresBeforeSuccess = 1
        )
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            confirmConsentUseCase = confirmConsentUseCase
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        // First attempt: recoverable failure, stays on consent.
        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

        // Retry from the same active session: succeeds and journey proceeds.
        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isAwaitingVerifierResolution())
    }

    @Test
    fun `deny after a recoverable failure terminates the session`() = runTest {
        val fakeCryptoService = FakeHolderCryptoService()
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            confirmConsentUseCase = FakeConfirmConsentUseCase(
                exception = CredentialSigningException.Recoverable()
            )
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

        // Existing denial behaviour still applies from AwaitingUserConsent.
        orchestrator.denyConsent()
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isSuccessful())
    }

    @Test
    fun `cancel after a recoverable failure tears down the session`() = runTest {
        val fakeCryptoService = FakeHolderCryptoService()
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            confirmConsentUseCase = FakeConfirmConsentUseCase(
                exception = CredentialSigningException.Recoverable()
            )
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

        // Existing cancellation behaviour still applies from AwaitingUserConsent.
        orchestrator.cancel()
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isCancelled())
    }

    @Test
    fun `successful request credential and docType match stores credential`() = runTest {
        val sessionFactory = createSessionFactory()
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            peripheralBluetoothTransport = peripheralTransport
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())
        assert("provided credential matches DeviceRequest docType" in logger)

        val session = sessionFactory.getCurrentSession()
        val validatedCredential = session.sessionContext?.validatedCredential
        assertEquals("test-credential-id", validatedCredential?.credentialId)
    }

    @Test
    fun `credential request failure triggers no match termination`(
        @TestParameter case: NoMatchTerminationCase
    ) = runTest {
        val handler = FakeCredentialRequestHandler().apply {
            exceptionToThrow = CredentialRequestException(case.errorMessage)
        }
        val fakeCryptoService = FakeHolderCryptoService()
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val terminator = FakeHolderSessionTerminator()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            credentialRequestHandler = handler,
            holderSessionTerminator = terminator
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isSuccessful())
        assertEquals(
            HolderSessionState.Complete.SuccessReason.UnfulfillableRequest,
            (orchestrator.holderSessionState.value as HolderSessionState.Complete.Success)
                .successReason
        )
        assert(case.errorMessage in logger)
        assertEquals(Status.OK, fakeCryptoService.lastErrorDeviceResponseStatus)
        assertEquals(
            SessionDataStatus.SESSION_TERMINATION,
            fakeCryptoService.lastErrorSessionDataStatus
        )
        assert(
            "$TRANSITION_SUCCESSFUL_TO_STATE ${HolderSessionState.SendingTermination}" in logger
        )
        assertEquals(1, terminator.terminateCalls)
        assertEquals(0, peripheralTransport.stopCalls)
    }

    @Test
    fun `filter failure triggers no match termination before consent`() = runTest {
        val fakeCryptoService = FakeHolderCryptoService()
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val terminator = FakeHolderSessionTerminator()
        val failingHandler = FakeCredentialRequestHandler().apply {
            exceptionToThrow = CredentialRequestException("no matching attributes")
        }
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = fakeCryptoService,
            credentialRequestHandler = failingHandler,
            holderSessionTerminator = terminator
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isSuccessful())
        assertEquals(
            HolderSessionState.Complete.SuccessReason.UnfulfillableRequest,
            (orchestrator.holderSessionState.value as HolderSessionState.Complete.Success)
                .successReason
        )
        assert("no matching attributes" in logger)
        assertEquals(Status.OK, fakeCryptoService.lastErrorDeviceResponseStatus)
        assertEquals(
            SessionDataStatus.SESSION_TERMINATION,
            fakeCryptoService.lastErrorSessionDataStatus
        )
        assertEquals(1, terminator.terminateCalls)
        assertEquals(0, peripheralTransport.stopCalls)
    }

    @Test
    fun `deny consent sends termination and transitions to Success`() = runTest {
        with(TerminationTestFixture()) {
            startAndDeliver()
            assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

            orchestrator.denyConsent()
            advanceUntilIdle()

            assertThat(orchestrator.holderSessionState.value, isSuccessful())
            assertEquals(Status.OK, cryptoService.lastErrorDeviceResponseStatus)
            assertEquals(
                SessionDataStatus.SESSION_TERMINATION,
                cryptoService.lastErrorSessionDataStatus
            )
            assertEquals(1, terminator.terminateCalls)
            assert(
                "$TRANSITION_SUCCESSFUL_TO_STATE ${HolderSessionState.SendingTermination}" in logger
            )
        }
    }

    @Test
    fun `deny consent never passes through ProcessingResponse`() = runTest {
        with(TerminationTestFixture()) {
            startAndDeliver()
            assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

            orchestrator.holderSessionState.test {
                assertThat(awaitItem(), isAwaitingUserConsent())

                orchestrator.denyConsent()

                while (true) {
                    val item = awaitItem()
                    assertThat(
                        "deny must not show the Sharing your details (ProcessingResponse) screen",
                        item,
                        not(isProcessingResponse())
                    )
                    if (item is HolderSessionState.Complete) break
                }
            }
        }
    }

    @Test
    fun `deny consent without skDevice transitions to failed`() = runTest {
        val initialState =
            HolderSessionState.AwaitingUserConsent(deviceRequestStub, consentPresentationStub)
        initialStates = mutableListOf(initialState, HolderSessionState.NotStarted)
        val sessionFactory = FakeSessionFactory(
            listOf(
                HolderSessionImpl(
                    logger = logger,
                    internalState = MutableStateFlow(initialState),
                    initialContext = holderSessionContextStub.copy(skDevice = null)
                )
            )
        )
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }

        orchestrator.denyConsent()
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isFailed())
    }

    @Test
    fun `sequencing violation in processingEstablishment sends status 20 and terminates`() =
        runTest {
            with(TerminationTestFixture()) {
                startAndDeliver()
                assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

                // Second message is a sequencing violation (now in AwaitingUserConsent)
                transport.emitState(
                    PeripheralBluetoothState.MessageReceived(byteArrayOf(4, 5, 6))
                )
                advanceUntilIdle()

                assertThat(orchestrator.holderSessionState.value, isFailed())
                assertEquals(
                    SessionDataStatus.SESSION_TERMINATION,
                    cryptoService.lastBuildTerminationStatus
                )
                assertEquals(1, terminator.terminateCalls)
                assert(
                    logger.any { it.message.startsWith("Sequencing violation") }
                )
            }
        }

    @Test
    fun `unrecognised message in processingEstablishment sends status 20 and terminates`() =
        runTest {
            val fakeClassifier = FakeInboundMessageClassifier().apply {
                typeToReturn = InboundMessageType.Unknown
            }
            with(TerminationTestFixture(inboundMessageClassifier = fakeClassifier)) {
                startAndDeliver()

                assertThat(orchestrator.holderSessionState.value, isFailed())
                assertEquals(1, terminator.terminateCalls)
                assertEquals(
                    SessionDataStatus.SESSION_TERMINATION,
                    cryptoService.lastBuildTerminationStatus
                )
            }
        }

    @Test
    fun `sequencing violation in awaitingUserConsent sends status 20 and terminates`() = runTest {
        with(TerminationTestFixture()) {
            startAndDeliver()
            assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

            transport.emitState(
                PeripheralBluetoothState.MessageReceived(byteArrayOf(4, 5, 6))
            )
            advanceUntilIdle()

            assertThat(orchestrator.holderSessionState.value, isFailed())
            assertEquals(1, terminator.terminateCalls)
            assertEquals(
                SessionDataStatus.SESSION_TERMINATION,
                cryptoService.lastBuildTerminationStatus
            )
        }
    }

    @Test
    fun `sequencing violation in processingResponse sends status 20 and terminates`() = runTest {
        initialStates[0] = HolderSessionState.ProcessingResponse()
        with(TerminationTestFixture()) {
            backgroundScope.launch { orchestrator.holderSessionState.collect {} }
            advanceUntilIdle()
            assertThat(orchestrator.holderSessionState.value, isProcessingResponse())

            // Message arrives while in ProcessingResponse — sequencing violation
            transport.emitState(
                PeripheralBluetoothState.MessageReceived(byteArrayOf(4, 5, 6))
            )
            advanceUntilIdle()

            assertThat(orchestrator.holderSessionState.value, isFailed())
            assertEquals(1, terminator.terminateCalls)
            assertEquals(
                SessionDataStatus.SESSION_TERMINATION,
                cryptoService.lastBuildTerminationStatus
            )
        }
    }

    @Test
    fun `SessionEstablishment decryption failure sends status 20 and terminates`() = runTest {
        fakeDecryptDeviceRequestUseCase.exception =
            RuntimeException("Decryption failed")
        with(TerminationTestFixture()) {
            startAndDeliver()

            assertThat(orchestrator.holderSessionState.value, isFailed())
            assertEquals(
                SessionDataStatus.SESSION_TERMINATION,
                cryptoService.lastBuildTerminationStatus
            )
            assertEquals(1, terminator.terminateCalls)
        }
    }

    @Test
    fun `DeviceRequest decode failure sends status 11 over BLE and terminates`() = runTest {
        fakeDecryptDeviceRequestUseCase.exceptionAfterKeyDerivation =
            DeviceRequestDecodingException("CBOR decoding error")
        with(TerminationTestFixture()) {
            startAndDeliver()

            assertThat(orchestrator.holderSessionState.value, isFailed())
            assertEquals(Status.CBOR_DECODING_ERROR, cryptoService.lastErrorDeviceResponseStatus)
            assertEquals(
                SessionDataStatus.SESSION_TERMINATION,
                cryptoService.lastErrorSessionDataStatus
            )
            assertEquals(1, terminator.terminateCalls)
        }
    }

    @Test
    fun `DeviceRequest validation failure sends status 12 over BLE and terminates`() = runTest {
        fakeDecryptDeviceRequestUseCase.exceptionAfterKeyDerivation =
            DeviceRequestValidationException("empty DocRequest")
        with(TerminationTestFixture()) {
            startAndDeliver()

            assertThat(orchestrator.holderSessionState.value, isFailed())
            assertEquals(
                Status.CBOR_VALIDATION_ERROR,
                cryptoService.lastErrorDeviceResponseStatus
            )
            assertEquals(
                SessionDataStatus.SESSION_TERMINATION,
                cryptoService.lastErrorSessionDataStatus
            )
            assertEquals(1, terminator.terminateCalls)
        }
    }

    @Test
    fun `missing portrait attribute sends status 10 over BLE and terminates`() = runTest {
        // Return a DeviceRequest without portrait
        fakeDecryptDeviceRequestUseCase.deviceRequestToReturn = deviceRequest(
            mapOf("age_over_18" to false)
        )
        with(TerminationTestFixture()) {
            startAndDeliver()

            assertThat(orchestrator.holderSessionState.value, isFailed())
            assertEquals(Status.GENERAL_ERROR, cryptoService.lastErrorDeviceResponseStatus)
            assertEquals(
                SessionDataStatus.SESSION_TERMINATION,
                cryptoService.lastErrorSessionDataStatus
            )
            assertEquals(1, terminator.terminateCalls)
            assert("Policy violation: DeviceRequest does not request portrait attribute" in logger)
        }
    }

    @Test
    fun `sendTerminationAndFail skips terminate when BLE send fails`() = runTest {
        fakeDecryptDeviceRequestUseCase.exception =
            RuntimeException("Decryption failed")
        with(TerminationTestFixture()) {
            transport.sendMessageResult = false
            startAndDeliver()

            assertThat(orchestrator.holderSessionState.value, isFailed())
            assertEquals(0, terminator.terminateCalls)
        }
    }

    @Test
    fun `status-only SessionData in processingEstablishment is peer termination`() = runTest {
        val fakeClassifier = FakeInboundMessageClassifier().apply {
            typeToReturn =
                InboundMessageType.StatusOnly(SessionDataStatus.SESSION_TERMINATION)
        }
        with(TerminationTestFixture(inboundMessageClassifier = fakeClassifier)) {
            startAndDeliver()

            // Should be treated as peer termination (failed), not sequencing violation
            assertThat(orchestrator.holderSessionState.value, isFailed())
            // No outbound termination should be sent for a peer-initiated termination
            assertEquals(0, terminator.terminateCalls)
            assert(
                logger.any { it.message.contains("Peer termination received") }
            )
        }
    }

    @Test
    fun `status-only SessionData in awaitingUserConsent is peer termination`() = runTest {
        val fakeClassifier = FakeInboundMessageClassifier()
        with(TerminationTestFixture(inboundMessageClassifier = fakeClassifier)) {
            startAndDeliver()
            assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

            fakeClassifier.typeToReturn =
                InboundMessageType.StatusOnly(SessionDataStatus.SESSION_TERMINATION)

            transport.emitState(
                PeripheralBluetoothState.MessageReceived(byteArrayOf(4, 5, 6))
            )
            advanceUntilIdle()

            assertThat(orchestrator.holderSessionState.value, isFailed())
            assert(
                logger.any { it.message.contains("Peer termination received") }
            )
        }
    }

    @Test
    fun `status 20 SessionData in awaitingVerifierResolution transitions to success`() = runTest {
        with(PeerTerminationFixture(SessionDataStatus.SESSION_TERMINATION)) {
            deliverMessage()

            assertThat(orchestrator.holderSessionState.value, isSuccessful())
        }
    }

    @Test
    fun `non-20 status SessionData in awaitingVerifierResolution transitions to failed`() =
        runTest {
            with(PeerTerminationFixture(SessionDataStatus.ERROR_SESSION_ENCRYPTION)) {
                deliverMessage()

                assertThat(orchestrator.holderSessionState.value, isFailed())
                val failedState =
                    orchestrator.holderSessionState.value as HolderSessionState.Complete.Failed
                assertThat(
                    failedState.sessionReason,
                    instanceOf(SessionErrorReason.StatusError::class.java)
                )
                assertEquals(
                    SessionDataStatus.ERROR_SESSION_ENCRYPTION.code,
                    (failedState.sessionReason as SessionErrorReason.StatusError).statusCode
                )
            }
        }

    @Test
    fun `SessionData then GATT End in awaitingVerifierResolution ignores second signal`() =
        runTest {
            with(PeerTerminationFixture(SessionDataStatus.SESSION_TERMINATION)) {
                deliverMessage()
                assertThat(orchestrator.holderSessionState.value, isSuccessful())

                // Second signal: GATT End — should be ignored
                transport.emitState(
                    PeripheralBluetoothState.Ended(SessionEndStates.SUCCESS)
                )
                advanceUntilIdle()

                assertThat(orchestrator.holderSessionState.value, isSuccessful())
            }
        }

    @Test
    fun `no outbound signal sent on peer termination in awaitingVerifierResolution`() = runTest {
        with(PeerTerminationFixture(SessionDataStatus.SESSION_TERMINATION)) {
            deliverMessage()

            assertThat(orchestrator.holderSessionState.value, isSuccessful())
            assertEquals(0, terminator.terminateCalls)
            assertEquals(0, transport.sendMessageCalls)
            assertEquals(false, transport.lastStopSendEndCommand)
        }
    }

    @Test
    fun `connection loss during active processing results in failure`(
        @TestParameter state: HolderSessionState = namedTestValues(
            "Processing establishment" to HolderSessionState.ProcessingEstablishment(),
            "Awaiting user consent" to
                HolderSessionState.AwaitingUserConsent(
                    deviceRequestStub,
                    consentPresentationStub
                ),
            "Processing response" to HolderSessionState.ProcessingResponse()
        )
    ) = runTest {
        initialStates[0] = state
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport = transport)

        backgroundScope.launch { orchestrator.holderSessionState.collect {} }

        transport.emitState(PeripheralBluetoothState.Disconnected(DEVICE_ADDRESS, false))
        advanceUntilIdle()

        orchestrator.holderSessionState.test {
            awaitItem()
            assertThat("Failed for state $state", orchestrator.holderSessionState.value, isFailed())
        }
    }

    @Test
    fun `connection loss in terminal state is ignored`(
        @TestParameter(valuesProvider = CompleteHolderSessionStates::class)
        state: HolderSessionState
    ) = runTest {
        initialStates[0] = state
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport = transport)

        backgroundScope.launch { orchestrator.holderSessionState.collect {} }

        transport.emitState(PeripheralBluetoothState.Disconnected(DEVICE_ADDRESS, false))
        advanceUntilIdle()

        assertEquals("State changed from $state", state, orchestrator.holderSessionState.value)
    }

    @Test
    fun `connection loss in AwaitingVerifierResolution results in success`() = runTest {
        initialStates[0] = HolderSessionState.AwaitingVerifierResolution()
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport = transport)

        backgroundScope.launch { orchestrator.holderSessionState.collect {} }

        transport.emitState(PeripheralBluetoothState.Disconnected(DEVICE_ADDRESS, false))
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isSuccessful())
    }

    @Test
    fun `connection loss during terminatingSession is suppressed`() = runTest {
        initialStates[0] = HolderSessionState.SendingTermination
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport = transport)

        backgroundScope.launch { orchestrator.holderSessionState.collect {} }

        transport.emitState(PeripheralBluetoothState.Disconnected(DEVICE_ADDRESS, false))
        advanceUntilIdle()

        assertThat(
            orchestrator.holderSessionState.value,
            equalTo(HolderSessionState.SendingTermination)
        )
        assert("Session complete or terminating, ignoring BLE state" in logger)
    }

    @Test
    fun `connection loss during outbound message sending is suppressed`() = runTest {
        val initialState =
            HolderSessionState.AwaitingUserConsent(deviceRequestStub, consentPresentationStub)
        initialStates[0] = initialState

        val sessionWithContext = HolderSessionImpl(
            logger = logger,
            internalState = MutableStateFlow(initialState),
            initialContext = holderSessionContextStub.copy(
                skDevice = byteArrayOf(0x01, 0x02)
            )
        )
        val sessionFactory = FakeSessionFactory(listOf(sessionWithContext))

        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            sessionFactory = sessionFactory
        )

        val messageSentDeferred = CompletableDeferred<Boolean>()
        transport.sendMessageResultDeferred = messageSentDeferred

        orchestrator.holderSessionState.test {
            assertEquals(initialState, awaitItem())

            orchestrator.denyConsent()

            var currentState = awaitItem()
            if (currentState is HolderSessionState.ProcessingResponse) {
                currentState = awaitItem()
            }

            assertEquals(HolderSessionState.SendingTermination, currentState)

            transport.emitState(PeripheralBluetoothState.Disconnected(DEVICE_ADDRESS, false))
            messageSentDeferred.complete(true)

            assertThat(awaitItem(), isSuccessful())

            expectNoEvents()
        }

        assert("Session complete or terminating, ignoring BLE state" in logger)
    }

    @Test
    fun `timer starts with 300 seconds when device connects`() = runTest {
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport = transport)
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()

        transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        advanceUntilIdle()

        assertEquals(1, sessionTimer.startCalls)
        kotlin.test.assertEquals(
            300.seconds,
            sessionTimer.lastDuration
        )
    }

    @Test
    fun `cancels when timer fires`() = runTest {
        val transport = FakePeripheralBluetoothTransport()
        val terminator = FakeHolderSessionTerminator()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            holderSessionTerminator = terminator
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        advanceUntilIdle()

        sessionTimer.onTimeout?.invoke()
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isCancelled())
        assertEquals(1, terminator.terminateCalls)
        assertEquals(0, transport.stopCalls)
    }

    @Test
    fun `timer resets when an inbound message is received`() = runTest {
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(peripheralBluetoothTransport = transport)
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        advanceUntilIdle()

        transport.emitState(PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3)))
        advanceUntilIdle()

        assertEquals(1, sessionTimer.resetCalls)
    }

    @Test
    fun `timer resets when DeviceResponse is sent after confirming consent`() =
        runTest(mainDispatcherRule.testDispatcher) {
            val transport = FakePeripheralBluetoothTransport()
            val orchestrator = createOrchestrator(
                peripheralBluetoothTransport = transport,
                holderCryptoService = FakeHolderCryptoService()
            )

            backgroundScope.launch { orchestrator.holderSessionState.collect {} }
            orchestrator.start()
            advanceUntilIdle()

            transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
            advanceUntilIdle()

            transport.emitState(PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3)))
            advanceUntilIdle()
            assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())

            val resetCallsBeforeOutbound = sessionTimer.resetCalls

            orchestrator.confirmConsent()
            advanceUntilIdle()

            assertThat(orchestrator.holderSessionState.value, isAwaitingVerifierResolution())
            assertEquals(
                resetCallsBeforeOutbound + 1,
                sessionTimer.resetCalls
            )
        }

    @Test
    fun `timer resets when termination message is sent after denying consent`() =
        runTest(mainDispatcherRule.testDispatcher) {
            val transport = FakePeripheralBluetoothTransport()
            val orchestrator = createOrchestrator(
                peripheralBluetoothTransport = transport,
                holderCryptoService = FakeHolderCryptoService()
            )

            orchestrator.holderSessionState.test {
                awaitItem()

                orchestrator.start()
                skipItems(1)

                transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
                awaitItem()

                transport.emitState(PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3)))
                awaitItem()

                val resetCallsBeforeOutbound = sessionTimer.resetCalls

                orchestrator.denyConsent()

                var item = awaitItem()
                while (item !is HolderSessionState.Complete) {
                    item = awaitItem()
                }

                assertEquals(
                    resetCallsBeforeOutbound + 1,
                    sessionTimer.resetCalls
                )
            }
        }

    @Test
    fun `Timer stops when the session is cancelled`() = runTest {
        val orchestrator = createOrchestrator()
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()

        orchestrator.cancel()
        advanceUntilIdle()

        assertEquals(1, sessionTimer.stopCalls)
    }

    @Test
    fun `cancel gracefully terminates the session so the central disconnects`() = runTest {
        val transport = FakePeripheralBluetoothTransport()
        val terminator = FakeHolderSessionTerminator()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            holderSessionTerminator = terminator
        )
        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        advanceUntilIdle()

        orchestrator.cancel()
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isCancelled())
        assertEquals(1, terminator.terminateCalls)
        assertEquals(0, transport.stopCalls)
    }

    @Test
    fun `request with more than two age attestations sends status 10 and transitions to failed`() =
        runTest {
            val invalidRequest = deviceRequest(
                elements = mapOf(
                    MdlAttribute.Portrait.value to false,
                    "age_over_18" to false,
                    "age_over_21" to false,
                    "age_over_25" to false
                )
            )
            fakeDecryptDeviceRequestUseCase.deviceRequestToReturn = invalidRequest

            fakeCredentialRequestHandler.exceptionToThrow = CredentialRequestException(
                message = AgeOverNNRequestLimitException.MESSAGE,
                cause = AgeOverNNRequestLimitException()
            )

            with(TerminationTestFixture()) {
                startAndDeliver()
                assertThat(
                    orchestrator.holderSessionState.value,
                    isFailed(
                        hasReason(instanceOf(SessionErrorReason.AgeOverNNRequestLimit::class.java))
                    )
                )

                assertEquals(Status.GENERAL_ERROR, cryptoService.lastErrorDeviceResponseStatus)
                assertEquals(
                    SessionDataStatus.SESSION_TERMINATION,
                    cryptoService.lastErrorSessionDataStatus
                )
            }
        }

    @Test
    fun `Unfulfillable transitions to Success and does not request credentials`() = runTest {
        val fakeReaderAuth = FakeReaderAuthentication(
            resultToReturn = ReaderAuthenticationResult.Unfulfillable
        )
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            readerAuthentication = fakeReaderAuth,
            trustedReaderCertificates = listOf(mockk())
        )

        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        transport.emitState(PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3)))
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isSuccessful())
        assertEquals(1, fakeReaderAuth.authenticateCalls)
    }

    @Test
    fun `Reader Authentication Failure transitions to Failed with error`() = runTest {
        val fakeReaderAuth = FakeReaderAuthentication(
            exceptionToThrow = ReaderAuthenticationFailure(
                ReaderAuthenticationReason.UNTRUSTED_READER_CERTIFICATE
            )
        )
        val transport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            readerAuthentication = fakeReaderAuth,
            trustedReaderCertificates = listOf(mockk())
        )

        backgroundScope.launch { orchestrator.holderSessionState.collect {} }
        orchestrator.start()
        advanceUntilIdle()

        transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        transport.emitState(PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3)))
        advanceUntilIdle()

        assertThat(orchestrator.holderSessionState.value, isFailed())
        assertEquals(1, fakeReaderAuth.authenticateCalls)
    }

    @Test
    fun `Reader Authentication Success populates authenticatedReaderRequest on sessionContext`() =
        runTest {
            val mockUri: Uri = mockk()
            val expectedOrgName = "GOV.UK OneLogin Reader Org"
            val validMdlDocRequest = DocRequest(
                itemsRequest = ItemsRequest(
                    docType = "org.iso.18013.5.1.mDL",
                    nameSpaces = mapOf("org.iso.18013.5.1" to mapOf("portrait" to false))
                )
            )
            val mockAuthReq = AuthenticatedReaderRequest(
                docRequest = validMdlDocRequest,
                privacyPolicyUrl = mockUri,
                readerOrganizationName = expectedOrgName
            )
            val fakeReaderAuth = FakeReaderAuthentication(
                resultToReturn = ReaderAuthenticationResult.Success(mockAuthReq)
            )
            val transport = FakePeripheralBluetoothTransport()
            val sessionFactory = createSessionFactory()
            val orchestrator = createOrchestrator(
                sessionFactory = sessionFactory,
                peripheralBluetoothTransport = transport,
                readerAuthentication = fakeReaderAuth,
                trustedReaderCertificates = listOf(mockk())
            )

            backgroundScope.launch { orchestrator.holderSessionState.collect {} }
            orchestrator.start()
            advanceUntilIdle()

            transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
            transport.emitState(PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3)))
            advanceUntilIdle()

            assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())
            assertEquals(1, fakeReaderAuth.authenticateCalls)

            val storedReq =
                sessionFactory.getCurrentSession().sessionContext?.authenticatedReaderRequest
            assertEquals(mockUri, storedReq?.privacyPolicyUrl)
            assertEquals(expectedOrgName, storedReq?.readerOrganizationName)
        }

    @Test
    fun `evaluates candidates in input order and skips candidate missing portrait attribute`() =
        runTest {
            val mockUri: Uri = mockk()
            val expectedOrgName = "GOV.UK OneLogin Reader Org"
            val docRequestMissingPortrait = DocRequest(
                itemsRequest = ItemsRequest(
                    docType = "org.iso.18013.5.1.mDL",
                    nameSpaces = mapOf("org.iso.18013.5.1" to mapOf("age_over_21" to false))
                )
            )
            val docRequestWithPortrait = DocRequest(
                itemsRequest = ItemsRequest(
                    docType = "org.iso.18013.5.1.mDL",
                    nameSpaces = mapOf("org.iso.18013.5.1" to mapOf("portrait" to false))
                )
            )
            val multiCandidateDeviceRequest = DeviceRequest(
                version = "1.0",
                docRequests = listOf(docRequestMissingPortrait, docRequestWithPortrait)
            )
            fakeDecryptDeviceRequestUseCase.deviceRequestToReturn = multiCandidateDeviceRequest

            val authReqMissingPortrait = AuthenticatedReaderRequest(
                docRequest = docRequestMissingPortrait,
                privacyPolicyUrl = mockUri,
                readerOrganizationName = expectedOrgName
            )
            val authReqWithPortrait = AuthenticatedReaderRequest(
                docRequest = docRequestWithPortrait,
                privacyPolicyUrl = mockUri,
                readerOrganizationName = expectedOrgName
            )

            var callCount = 0
            val fakeReaderAuth = ReaderAuthentication { request, _, _, _ ->
                callCount++
                if (callCount == 1) {
                    ReaderAuthenticationResult.Success(authReqMissingPortrait)
                } else {
                    ReaderAuthenticationResult.Success(authReqWithPortrait)
                }
            }

            val transport = FakePeripheralBluetoothTransport()
            val orchestrator = createOrchestrator(
                peripheralBluetoothTransport = transport,
                readerAuthentication = fakeReaderAuth,
                trustedReaderCertificates = listOf(mockk())
            )

            backgroundScope.launch { orchestrator.holderSessionState.collect {} }
            orchestrator.start()
            advanceUntilIdle()

            transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
            transport.emitState(PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3)))
            advanceUntilIdle()

            assertThat(orchestrator.holderSessionState.value, isAwaitingUserConsent())
            assertEquals(2, callCount)
        }

    private inner class PeerTerminationFixture(
        status: SessionDataStatus,
        initialState: HolderSessionState = HolderSessionState.AwaitingVerifierResolution()
    ) {
        val transport = FakePeripheralBluetoothTransport()
        val terminator = FakeHolderSessionTerminator()
        val orchestrator: HolderOrchestrator

        init {
            initialStates[0] = initialState
            val fakeClassifier = FakeInboundMessageClassifier().apply {
                typeToReturn = InboundMessageType.StatusOnly(status)
            }
            orchestrator = createOrchestrator(
                peripheralBluetoothTransport = transport,
                sessionFactory = createSessionFactory(),
                inboundMessageClassifier = fakeClassifier,
                holderSessionTerminator = terminator
            )
        }

        fun TestScope.deliverMessage(bytes: ByteArray = byteArrayOf(1, 2, 3)) {
            backgroundScope.launch { orchestrator.holderSessionState.collect {} }
            orchestrator.start()
            transport.emitState(PeripheralBluetoothState.MessageReceived(bytes))
            advanceUntilIdle()
        }
    }

    private inner class TerminationTestFixture(
        val cryptoService: FakeHolderCryptoService = FakeHolderCryptoService(),
        val transport: FakePeripheralBluetoothTransport = FakePeripheralBluetoothTransport(),
        val terminator: FakeHolderSessionTerminator = FakeHolderSessionTerminator(),
        confirmConsentUseCase: ConfirmConsentUseCase = FakeConfirmConsentUseCase(),
        inboundMessageClassifier: InboundMessageClassifier = FakeInboundMessageClassifier()
    ) {
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            holderCryptoService = cryptoService,
            holderSessionTerminator = terminator,
            confirmConsentUseCase = confirmConsentUseCase,
            inboundMessageClassifier = inboundMessageClassifier
        )

        fun TestScope.startAndDeliver(bytes: ByteArray = byteArrayOf(1, 2, 3)) {
            backgroundScope.launch { orchestrator.holderSessionState.collect {} }
            orchestrator.start()
            advanceUntilIdle()
            transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
            transport.emitState(PeripheralBluetoothState.MessageReceived(bytes))
            advanceUntilIdle()
        }
    }

    @Test
    fun `presenting engagement arms the display-window timer with a visible QR code`() = runTest {
        val engagementTimer = FakeSessionTimer()
        val transport = FakePeripheralBluetoothTransport()

        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            engagementTimer = engagementTimer
        )

        orchestrator.holderSessionState.test {
            assertEquals(HolderSessionState.NotStarted, awaitItem())

            orchestrator.start()

            assertEquals(
                HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(qrPayload = "qr_code")
                ),
                awaitItem()
            )

            assertEquals(
                EngagementTimingPolicy().qrVisibleDuration as Any?,
                engagementTimer.lastDuration as Any?
            )
            assertEquals(1, engagementTimer.startCalls)
        }
    }

    @Test
    fun `grace window hides the QR in place and keeps advertising`() = runTest {
        val engagementTimer = FakeSessionTimer()
        val transport = FakePeripheralBluetoothTransport()

        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            engagementTimer = engagementTimer
        )

        orchestrator.holderSessionState.test {
            assertEquals(HolderSessionState.NotStarted, awaitItem())

            orchestrator.start()

            assertEquals(
                HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(qrPayload = "qr_code")
                ),
                awaitItem()
            )

            val startCallsBeforeGrace = transport.startCalls
            val stopCallsBeforeGrace = transport.stopCalls

            engagementTimer.onTimeout?.invoke()

            assertEquals(
                HolderSessionState.PresentingEngagement(
                    hiddenEngagementPresentationStub
                ),
                awaitItem()
            )
            assertEquals(1.seconds as Any?, engagementTimer.lastDuration as Any?)
            assertEquals(startCallsBeforeGrace, transport.startCalls)
            assertEquals(stopCallsBeforeGrace, transport.stopCalls)
        }
    }

    @Test
    fun `connect during the grace window cancels refresh and processes establishment`() = runTest {
        val engagementTimer = FakeSessionTimer()
        val transport = FakePeripheralBluetoothTransport()

        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            engagementTimer = engagementTimer
        )

        orchestrator.holderSessionState.test {
            assertEquals(HolderSessionState.NotStarted, awaitItem())

            orchestrator.start()

            assertEquals(
                HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(qrPayload = "qr_code")
                ),
                awaitItem()
            )

            engagementTimer.onTimeout?.invoke()
            assertEquals(
                HolderSessionState.PresentingEngagement(
                    hiddenEngagementPresentationStub
                ),
                awaitItem()
            )

            val stopCallsBeforeConnect = engagementTimer.stopCalls

            transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))

            assertEquals(HolderSessionState.ProcessingEstablishment(), awaitItem())

            assert(engagementTimer.stopCalls > stopCallsBeforeConnect)
            assertEquals(1, transport.startCalls)
        }
    }

    @Test
    fun `at the deadline with no connection the session refreshes in place with a new QR`() =
        runTest {
            val engagementTimer = FakeSessionTimer()
            val transport = FakePeripheralBluetoothTransport()

            val orchestrator = createOrchestrator(
                peripheralBluetoothTransport = transport,
                engagementTimer = engagementTimer
            )

            orchestrator.holderSessionState.test {
                assertEquals(HolderSessionState.NotStarted, awaitItem())

                orchestrator.start()

                assertEquals(
                    HolderSessionState.PresentingEngagement(
                        engagementPresentationStub.copy(qrPayload = "qr_code")
                    ),
                    awaitItem()
                )

                engagementTimer.onTimeout?.invoke()
                assertEquals(
                    HolderSessionState.PresentingEngagement(
                        hiddenEngagementPresentationStub
                    ),
                    awaitItem()
                )

                engagementTimer.onTimeout?.invoke()
                advanceUntilIdle()

                assertEquals(
                    HolderSessionState.PresentingEngagement(
                        engagementPresentationStub.copy(qrPayload = "qr_code")
                    ),
                    awaitItem()
                )
                assert(transport.stopCalls >= 1)
                assertEquals(2, transport.startCalls)
                assertEquals(3, engagementTimer.startCalls)
            }
        }

    @Test
    fun `refresh re-evaluates prerequisites and routes to Preflight when Bluetooth unavailable`() =
        runTest {
            val engagementTimer = FakeSessionTimer()
            val transport = FakePeripheralBluetoothTransport()

            // Prerequisites pass on initial start, then Bluetooth is reported unavailable when the
            // refresh re-evaluates at the deadline.
            val missingBluetooth = MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
            val togglingGate = object : PrerequisiteGate {
                var evaluations = 0
                override fun evaluatePrerequisites(
                    prerequisites: Iterable<Prerequisite>
                ): List<MissingPrerequisite> {
                    evaluations++
                    return if (evaluations == 1) emptyList() else listOf(missingBluetooth)
                }
            }

            val orchestrator = createOrchestrator(
                peripheralBluetoothTransport = transport,
                engagementTimer = engagementTimer,
                prerequisiteGate = togglingGate
            )

            orchestrator.holderSessionState.test {
                assertEquals(HolderSessionState.NotStarted, awaitItem())

                orchestrator.start()

                assertEquals(
                    HolderSessionState.PresentingEngagement(
                        engagementPresentationStub.copy(qrPayload = "qr_code")
                    ),
                    awaitItem()
                )

                // Grace, then refresh at the deadline: prerequisites now fail.
                engagementTimer.onTimeout?.invoke()
                assertEquals(
                    HolderSessionState.PresentingEngagement(
                        hiddenEngagementPresentationStub
                    ),
                    awaitItem()
                )

                engagementTimer.onTimeout?.invoke()
                advanceUntilIdle()

                // S1 expires, then the new session starts NotStarted and routes to Preflight
                // (not re-advertising) because Bluetooth is now unavailable. (Complete.Expired is
                // filtered out of the observed stream.)
                assertThat(
                    awaitItem(),
                    hasMissingPreflightPrerequisites(Prerequisite.BLUETOOTH)
                )
            }
        }

    @Suppress("LongMethod")
    @Test
    fun `refreshing at the deadline replaces the key material`() = runTest {
        val engagementTimer = FakeSessionTimer()
        val transport = FakePeripheralBluetoothTransport()

        val session = HolderSessionImpl(
            logger = logger,
            internalState = MutableStateFlow(HolderSessionState.NotStarted),
            initialContext = holderSessionContextStub.copy(
                sessionUuid = UUID.fromString("00000000-0000-0000-0000-000000000001"),
                qrCode = "qr_code_first"
            )
        )
        val secondContext = holderSessionContextStub.copy(
            sessionUuid = UUID.fromString("00000000-0000-0000-0000-000000000002"),
            qrCode = "qr_code_second"
        )
        val contextFactory = FakeSessionFactory(secondContext)

        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = transport,
            sessionFactory = FakeSessionFactory(session),
            contextFactory = contextFactory,
            engagementTimer = engagementTimer
        )

        orchestrator.holderSessionState.test {
            assertEquals(HolderSessionState.NotStarted, awaitItem())

            orchestrator.start()

            assertEquals(
                HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(qrPayload = "qr_code_first")
                ),
                awaitItem()
            )

            engagementTimer.onTimeout?.invoke()
            assertEquals(
                HolderSessionState.PresentingEngagement(
                    hiddenEngagementPresentationStub
                ),
                awaitItem()
            )
            assertEquals(0, contextFactory.createCount)

            engagementTimer.onTimeout?.invoke()
            advanceUntilIdle()

            assertEquals(1, contextFactory.createCount)
            assertSame(secondContext, session.sessionContext)

            assertEquals(
                HolderSessionState.PresentingEngagement(
                    engagementPresentationStub.copy(qrPayload = "qr_code_second")
                ),
                awaitItem()
            )
        }
    }

    @Test
    fun `refreshing at the deadline drops the replaced key material`() = runTest {
        val engagementTimer = FakeSessionTimer()
        val sessionFactory = createSessionFactory()
        val orchestrator = createOrchestrator(
            sessionFactory = sessionFactory,
            engagementTimer = engagementTimer
        )
        backgroundScope.launch {
            orchestrator.holderSessionState.collect { }
        }
        orchestrator.start()
        val initialSession = sessionFactory.getCurrentSession()
        val replacedContext = initialSession.sessionContext

        engagementTimer.onTimeout?.invoke()
        engagementTimer.onTimeout?.invoke()
        advanceUntilIdle()

        assertNotSame(replacedContext, initialSession.sessionContext)
    }

    @Test
    fun `refresh firing after a connection during grace does not replace the connected session`() =
        runTest {
            val engagementTimer = FakeSessionTimer()
            val transport = FakePeripheralBluetoothTransport()
            val sessionFactory = createSessionFactory()
            val contextFactory = createContextFactory()

            val orchestrator = createOrchestrator(
                peripheralBluetoothTransport = transport,
                sessionFactory = sessionFactory,
                contextFactory = contextFactory,
                engagementTimer = engagementTimer
            )

            orchestrator.holderSessionState.test {
                assertEquals(HolderSessionState.NotStarted, awaitItem())

                orchestrator.start()

                assertEquals(
                    HolderSessionState.PresentingEngagement(
                        engagementPresentationStub.copy(qrPayload = "qr_code")
                    ),
                    awaitItem()
                )

                engagementTimer.onTimeout?.invoke()
                assertEquals(
                    HolderSessionState.PresentingEngagement(
                        hiddenEngagementPresentationStub
                    ),
                    awaitItem()
                )

                transport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
                assertEquals(HolderSessionState.ProcessingEstablishment(), awaitItem())

                val startCallsAfterConnect = transport.startCalls

                engagementTimer.onTimeout?.invoke()
                advanceUntilIdle()

                assertEquals(0, contextFactory.createCount)
                assertEquals(
                    HolderSessionState.ProcessingEstablishment(),
                    orchestrator.holderSessionState.value
                )
                assertEquals(startCallsAfterConnect, transport.startCalls)
                expectNoEvents()
            }
        }

    @Test
    fun `refresh awaits stop of the old session before starting the new session advertising`() =
        runTest {
            val engagementTimer = FakeSessionTimer()
            val stopGate = CompletableDeferred<Unit>()
            val operations = mutableListOf<String>()
            val delegate = FakePeripheralBluetoothTransport()
            val transport = object : PeripheralBluetoothTransport by delegate {
                override suspend fun stop(sendEndCommand: Boolean) {
                    stopGate.await()
                    operations += "stop"
                    delegate.stop(sendEndCommand)
                }

                override suspend fun start(serviceUuid: java.util.UUID) {
                    operations += "start"
                    delegate.start(serviceUuid)
                }
            }

            val orchestrator = createOrchestrator(
                peripheralBluetoothTransport = transport,
                engagementTimer = engagementTimer
            )

            backgroundScope.launch { orchestrator.holderSessionState.collect {} }

            orchestrator.start()
            advanceUntilIdle()

            operations.clear()

            engagementTimer.onTimeout?.invoke()
            val refreshTrigger = backgroundScope.launch { engagementTimer.onTimeout?.invoke() }
            advanceUntilIdle()

            assertEquals(emptyList<String>(), operations)

            stopGate.complete(Unit)
            advanceUntilIdle()
            refreshTrigger.join()

            assertEquals(listOf("stop", "start"), operations)
        }

    @Test
    fun `consent is busy while signing and is re-enabled after a recoverable failure`() = runTest {
        val consentGate = CompletableDeferred<Unit>()
        val peripheralTransport = FakePeripheralBluetoothTransport()
        val orchestrator = createOrchestrator(
            peripheralBluetoothTransport = peripheralTransport,
            holderCryptoService = FakeHolderCryptoService(),
            confirmConsentUseCase = FakeConfirmConsentUseCase(
                exception = CredentialSigningException.Recoverable(),
                gate = consentGate
            )
        )
        fun isBusy(): Boolean {
            val state = orchestrator.holderSessionState.value
            return (state as HolderSessionState.AwaitingUserConsent).presentation.isBusy
        }

        backgroundScope.launch { orchestrator.holderSessionState.collect { } }
        orchestrator.start()
        advanceUntilIdle()

        peripheralTransport.emitState(PeripheralBluetoothState.Connected(DEVICE_ADDRESS))
        peripheralTransport.emitState(
            PeripheralBluetoothState.MessageReceived(byteArrayOf(1, 2, 3))
        )
        advanceUntilIdle()

        orchestrator.confirmConsent()
        advanceUntilIdle()
        assertEquals("Busy while signing", true, isBusy())

        consentGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("Re-enabled after recoverable failure", false, isBusy())

        assert("Cannot complete transition" !in logger)
    }
}
