package uk.gov.onelogin.sharing.orchestration

import androidx.annotation.Keep
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import java.security.cert.X509Certificate
import java.security.interfaces.ECPrivateKey
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothState
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothStateException
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothTransport
import uk.gov.onelogin.sharing.bluetooth.internal.core.SessionEndStates
import uk.gov.onelogin.sharing.core.di.ApplicationScope
import uk.gov.onelogin.sharing.core.engagement.EngagementTimingPolicy
import uk.gov.onelogin.sharing.core.logger.LoggerException
import uk.gov.onelogin.sharing.core.logger.logTag
import uk.gov.onelogin.sharing.core.sessionTimer.SessionTimer
import uk.gov.onelogin.sharing.core.sessionTimer.SessionTimerImpl
import uk.gov.onelogin.sharing.cryptoService.cbor.decoders.DeviceRequestDecodingException
import uk.gov.onelogin.sharing.cryptoService.cbor.decoders.DeviceRequestValidationException
import uk.gov.onelogin.sharing.cryptoService.cbor.decoders.credential.AgeOverNNRequestLimitException
import uk.gov.onelogin.sharing.cryptoService.cryptography.usecases.DecryptDeviceRequestUseCase
import uk.gov.onelogin.sharing.cryptoService.holder.DeviceSignatureException
import uk.gov.onelogin.sharing.cryptoService.holder.HolderCryptoService
import uk.gov.onelogin.sharing.models.mdoc.sessionData.SessionDataStatus
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceRequest.DeviceRequest
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceRequest.DocRequest
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.Status
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.CANNOT_TRANSITION_TO_STATE
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.START_ORCHESTRATION_ERROR
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.START_ORCHESTRATION_SUCCESS
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.TRANSITION_SUCCESSFUL_TO_STATE
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.completedPrerequisiteChecks
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.recreateSessionOnStartMessage
import uk.gov.onelogin.sharing.orchestration.exceptions.BluetoothDisconnectedException
import uk.gov.onelogin.sharing.orchestration.exceptions.OrchestratorCannotStartException
import uk.gov.onelogin.sharing.orchestration.holder.credential.CredentialRequestException
import uk.gov.onelogin.sharing.orchestration.holder.credential.CredentialRequestHandler
import uk.gov.onelogin.sharing.orchestration.holder.credential.CredentialRequestHandlerImpl
import uk.gov.onelogin.sharing.orchestration.holder.credential.ValidatedCredential
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderCancellation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.displayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.toHolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.session.AuthenticatedReaderRequestFactory
import uk.gov.onelogin.sharing.orchestration.holder.session.ConfirmConsentUseCase
import uk.gov.onelogin.sharing.orchestration.holder.session.ConsentPresentationFactory
import uk.gov.onelogin.sharing.orchestration.holder.session.EngagementPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSession
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionContext
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionTerminator
import uk.gov.onelogin.sharing.orchestration.holder.session.InboundMessageClassifier
import uk.gov.onelogin.sharing.orchestration.holder.session.InboundMessageType
import uk.gov.onelogin.sharing.orchestration.holder.session.ProgressPresentation
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason
import uk.gov.onelogin.sharing.orchestration.session.SessionFactory
import uk.gov.onelogin.sharing.orchestration.verificationrequest.DocumentType
import uk.gov.onelogin.sharing.orchestration.verificationrequest.MdlAttribute
import uk.gov.onelogin.sharing.prerequisites.api.MissingPrerequisite
import uk.gov.onelogin.sharing.prerequisites.api.Prerequisite
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteGate
import uk.gov.onelogin.sharing.verification.format.document.IssuerSigned
import uk.gov.onelogin.sharing.verification.format.document.VerifiableDocument
import uk.gov.onelogin.sharing.verification.reader.ReaderAuthentication
import uk.gov.onelogin.sharing.verification.reader.ReaderAuthenticationFailure
import uk.gov.onelogin.sharing.verification.reader.ReaderAuthenticationResult

@Keep
@Suppress("LongParameterList", "TooManyFunctions", "LargeClass")
@SingleIn(AppScope::class)
@ContributesBinding(scope = AppScope::class, binding = binding<Orchestrator.Holder>())
class HolderOrchestrator(
    private val logger: Logger,
    private val sessionFactory: SessionFactory<HolderSession>,
    private val peripheralBluetoothTransport: PeripheralBluetoothTransport,
    @param:ApplicationScope private val appCoroutineScope: CoroutineScope,
    private val decryptDeviceRequestUseCase: DecryptDeviceRequestUseCase,
    private val holderCryptoService: HolderCryptoService,
    private val prerequisiteGate: PrerequisiteGate,
    private val confirmConsentUseCase: ConfirmConsentUseCase,
    private val credentialRequestHandler: CredentialRequestHandler,
    private val holderSessionTerminator: HolderSessionTerminator,
    private val inboundMessageClassifier: InboundMessageClassifier,
    private val sessionTimer: SessionTimer,
    private val trustedReaderCertificates: List<X509Certificate>,
    private val authenticatedReaderRequestFactory: AuthenticatedReaderRequestFactory,
    private val readerAuthentication: ReaderAuthentication,
    private val engagementTimer: SessionTimer = SessionTimerImpl(appCoroutineScope, logger),
    private val engagementTimingPolicy: EngagementTimingPolicy = EngagementTimingPolicy()
) : Orchestrator.Holder {
    private val sessionLock = Any()
    private val transportLock = Mutex()
    private var activeSession: HolderSession? = null
    private var discardResult = false

    private val displayState = MutableStateFlow(HolderDisplayState())
    override val holderDisplayState = displayState.asStateFlow()

    override fun start() {
        synchronized(sessionLock) {
            if (activeSession != null) {
                logger.error(
                    logTag,
                    START_ORCHESTRATION_ERROR,
                    OrchestratorCannotStartException(
                        START_ORCHESTRATION_ERROR,
                        IllegalStateException("Journey already in progress")
                    )
                )
                return
            }
            if (holderDisplayState.value.presentation is HolderPresentation.Resolution) {
                logger.debug(
                    logTag,
                    recreateSessionOnStartMessage(Orchestrator.Holder.JOURNEY_NAME)
                )
            }

            discardResult = false
            try {
                startSession()
            } catch (exception: IllegalStateException) {
                handleStartFailure(exception)
            }
        }
    }

    override fun cancel() {
        synchronized(sessionLock) {
            activeSession?.cancel()
        }
    }

    override fun stop() {
        synchronized(sessionLock) {
            val session = activeSession
            if (session == null) {
                publishIdle()
            } else {
                discardResult = true
                session.cancel()
            }
        }
    }

    override fun reset() = stop()

    private fun startSession(renewing: Boolean = false) {
        val session = sessionFactory.create()
        session.attachWork(appCoroutineScope)
        activeSession = session
        val initialState = session.currentState.value
        if (!renewing) displayState.value = initialState.toHolderDisplayState()
        when {
            initialState is HolderSessionState.NotStarted -> session.performPreflightChecks()

            session.isComplete() -> {
                session.work.cancel()
                activeSession = null
            }

            initialState !is HolderSessionState.Preflight -> session.observeTransport()
        }
    }

    private fun handleStartFailure(exception: IllegalStateException) {
        logger.error(
            logTag,
            START_ORCHESTRATION_ERROR,
            OrchestratorCannotStartException(START_ORCHESTRATION_ERROR, exception)
        )
        val failure = HolderSessionState.Complete.Failed(
            SessionError("Unable to start sharing", exception)
        )
        activeSession?.terminateSession(failure) ?: publishResolution(failure)
    }

    private fun resumePreflight(sessionId: UUID) {
        synchronized(sessionLock) {
            val session = activeSession ?: return
            if (session.sessionContext.sessionUuid == sessionId &&
                session.canAct() && session.currentState.value is HolderSessionState.Preflight
            ) {
                session.performPreflightChecks()
            }
        }
    }

    private fun HolderSession.performPreflightChecks() {
        try {
            val missing = prerequisiteGate.evaluatePrerequisites(Prerequisite.BLUETOOTH)
            logger.debug(
                logTag,
                completedPrerequisiteChecks(Orchestrator.Holder.JOURNEY_NAME, missing)
            )
            handleStartPrerequisiteCheck(missing)
            logger.debug(logTag, START_ORCHESTRATION_SUCCESS)
        } catch (exception: IllegalStateException) {
            handleStartFailure(exception)
        }
    }

    private fun HolderSession.handleStartPrerequisiteCheck(
        prerequisiteCheck: List<MissingPrerequisite>
    ) {
        if (prerequisiteCheck.isEmpty()) {
            safeTransitionTo(HolderSessionState.ReadyToPresent)
            observeTransport()
            val serviceUuid = sessionContext.sessionUuid
            work.launch {
                try {
                    transportLock.withLock {
                        coroutineContext.ensureActive()
                        peripheralBluetoothTransport.start(serviceUuid)
                    }
                } catch (exception: IllegalStateException) {
                    synchronized(sessionLock) { if (canAct()) handleStartFailure(exception) }
                }
            }

            val qrCode = sessionContext.qrCode
            if (qrCode.isNotEmpty()) {
                safeTransitionTo(
                    HolderSessionState.PresentingEngagement(),
                    HolderPresentation.Engagement(
                        EngagementPresentation(
                            qrPayload = qrCode,
                            cancelRequiresConfirmation = false
                        )
                    )
                )
            }
            return
        }

        val checkResponse = prerequisiteCheck.first()
        if (!checkResponse.isRecoverable()) {
            terminateSession(
                HolderSessionState.Complete.Failed(
                    SessionError(
                        "Device cannot perform journey",
                        SessionErrorReason.UnrecoverablePrerequisite(checkResponse)
                    )
                )
            )
            return
        }

        val sessionId = sessionContext.sessionUuid
        val bluetoothDenied = (currentState.value as? HolderSessionState.Preflight)
            ?.requiresBluetoothEnabled() == true
        safeTransitionTo(
            HolderSessionState.Preflight(prerequisiteCheck, bluetoothDenied),
            HolderPresentation.Readiness(prerequisiteCheck, bluetoothDenied) {
                resumePreflight(sessionId)
            }
        )
    }

    override suspend fun confirmConsent() {
        synchronized(sessionLock) {
            activeSession?.takeIf { it.canAct() }?.confirmConsentBehaviour()
        }
    }

    override suspend fun denyConsent() {
        synchronized(sessionLock) {
            activeSession?.takeIf { it.canAct() }?.denyConsentBehaviour()
        }
    }

    private fun HolderSession.confirmConsentBehaviour() {
        if (currentState.value !is HolderSessionState.AwaitingUserConsent) return
        if (consentInFlight) {
            logger.debug(logTag, "confirmConsent ignored: a submission is already in flight")
            return
        }
        consentInFlight = true

        val state = currentState.value as? HolderSessionState.AwaitingUserConsent
        val context = sessionContext
        try {
            assert(state is HolderSessionState.AwaitingUserConsent) {
                "confirmConsent called in an invalid state: $state"
            }
            checkNotNull(state)
            setConsentBusy(true)

            val submission = PendingConsent(
                sessionTranscript = checkNotNull(context.sessionTranscriptBytes) {
                    "Missing session transcript"
                },
                deviceRequest = state.request,
                validatedCredential = checkNotNull(context.validatedCredential) {
                    "Missing validated credential"
                },
                filteredIssuerSigned = checkNotNull(context.filteredIssuerSigned) {
                    "Missing filtered issuer signed"
                },
                skDevice = checkNotNull(context.skDevice) { "Missing skDevice" }
            )

            work.launch {
                signAndRespond(submission)
            }
        } catch (e: IllegalStateException) {
            sendTerminationAndFail(e)
        }
    }

    private suspend fun HolderSession.signAndRespond(submission: PendingConsent) {
        try {
            val document = confirmConsentUseCase.execute(
                sessionTranscript = submission.sessionTranscript,
                deviceRequest = submission.deviceRequest,
                validatedCredential = submission.validatedCredential,
                filteredIssuerSigned = submission.filteredIssuerSigned
            )

            synchronized(sessionLock) {
                if (!canAct() || currentState.value !is HolderSessionState.AwaitingUserConsent) {
                    return
                }
                safeTransitionTo(
                    HolderSessionState.ProcessingResponse(),
                    HolderPresentation.Progress(ProgressPresentation.SharingDetails)
                )
            }
            sendDeviceResponse(document = document, skDevice = submission.skDevice)
        } catch (e: CredentialSigningException.Recoverable) {
            synchronized(sessionLock) {
                if (!canAct() || currentState.value !is HolderSessionState.AwaitingUserConsent) {
                    return
                }
                consentInFlight = false
                setConsentBusy(false)
                logger.debug(logTag, "$SIGNING_CANCELLED ${e.message ?: ""}".trimEnd())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            synchronized(sessionLock) {
                if (!canAct()) return
                handleFatalSigningFailure(
                    e as? DeviceSignatureException ?: DeviceSignatureException(
                        e.message ?: "Unexpected error building or sending device response",
                        e
                    )
                )
            }
        }
    }

    private fun HolderSession.setConsentBusy(busy: Boolean) {
        if (currentState.value !is HolderSessionState.AwaitingUserConsent) return
        val consent = holderDisplayState.value.presentation as? HolderPresentation.Consent ?: return
        val updated = consent.copy(presentation = consent.presentation.copy(isBusy = busy))
        publishPresentation(updated)
    }

    private suspend fun HolderSession.sendDeviceResponse(
        document: VerifiableDocument.WithPresentation,
        skDevice: ByteArray
    ) {
        val sessionDataBytes = synchronized(sessionLock) {
            if (!canAct()) return
            holderCryptoService.buildDeviceResponse(
                documents = listOf(document),
                skDevice = skDevice,
                encryptCounter = sessionContext.encryptCounter
            )
        }

        val sent = transportLock.withLock {
            work.coroutineContext.ensureActive()
            peripheralBluetoothTransport.sendMessage(data = sessionDataBytes)
        }

        synchronized(sessionLock) {
            if (!canAct()) return
            sessionTimer.reset()
            updateSessionContext { it.copy(encryptCounter = it.encryptCounter + 1u) }

            if (sent) {
                safeTransitionTo(
                    HolderSessionState.AwaitingVerifierResolution(),
                    HolderPresentation.Progress(ProgressPresentation.SharingDetails)
                )
            } else {
                failWith(
                    message = "Failed to send DeviceResponse",
                    reason = SessionErrorReason.CannotSendMessage
                )
            }
        }
    }

    private fun HolderSession.handleFatalSigningFailure(exception: DeviceSignatureException) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val context = sessionContext
        val skDevice = context.skDevice

        if (skDevice != null) {
            val sessionDataBytes = holderCryptoService.buildErrorSessionData(
                deviceResponseStatus = Status.OK,
                sessionDataStatus = SessionDataStatus.SESSION_TERMINATION,
                skDevice = skDevice,
                encryptCounter = context.encryptCounter
            )

            terminateSession(
                finalState = HolderSessionState.Complete.Failed(
                    SessionError(
                        message = SIGNING_FAILED,
                        exception = exception
                    )
                ),
                sessionDataToSend = sessionDataBytes
            )
        } else {
            sendTerminationAndFail(
                IllegalStateException("Missing skDevice during fatal signing termination")
            )
        }
    }

    private fun HolderSession.denyConsentBehaviour() {
        if (currentState.value !is HolderSessionState.AwaitingUserConsent) return
        try {
            val context = sessionContext
            val skDevice = checkNotNull(context.skDevice) { "Missing skDevice" }
            val sessionDataBytes = holderCryptoService.buildErrorSessionData(
                deviceResponseStatus = Status.OK,
                sessionDataStatus = SessionDataStatus.SESSION_TERMINATION,
                skDevice = skDevice,
                encryptCounter = context.encryptCounter
            )
            terminateSession(
                finalState = HolderSessionState.Complete.Success(
                    HolderSessionState.Complete.SuccessReason.Denied
                ),
                sessionDataToSend = sessionDataBytes
            )
        } catch (e: IllegalStateException) {
            sendTerminationAndFail(e)
        }
    }

    private fun HolderSession.observeTransport() {
        transportRequested = true
        // Subscribe before starting Bluetooth and ignore the last value from the previous session.
        work.launch(start = CoroutineStart.UNDISPATCHED) {
            peripheralBluetoothTransport.state.drop(1).collect { state ->
                synchronized(sessionLock) {
                    if (canAct()) handleMdocState(state)
                }
            }
        }
    }

    @Suppress("LongMethod")
    private fun HolderSession.handleMdocState(state: PeripheralBluetoothState) {
        logger.debug(logTag, "state = $state")

        val stateAtEntry = currentState.value
        when {
            stateAtEntry.isComplete() -> "Session already complete, ignoring BLE state"

            stateAtEntry is HolderSessionState.SendingTermination ->
                "Session complete or terminating, ignoring BLE state"

            stateAtEntry is HolderSessionState.NotStarted ->
                "Session not started, ignoring BLE state"

            else -> null
        }?.let { logMessage ->
            logger.debug(logTag, logMessage)
            return
        }

        when (state) {
            is PeripheralBluetoothState.Connected -> {
                sessionTimer.start(INACTIVITY_TIMEOUT) {
                    synchronized(sessionLock) { if (canAct()) cancel() }
                }

                safeTransitionTo(
                    HolderSessionState.ProcessingEstablishment(),
                    HolderPresentation.Progress(ProgressPresentation.GettingDetails)
                )
                work.launch { stopEngagementAdvertising() }
                logger.debug(logTag, "Mdoc - Connected: ${state.address}")
            }

            is PeripheralBluetoothState.Disconnected -> {
                if (state.isSessionEnd) {
                    logger.debug(logTag, "BLE session terminated successfully via GATT End command")
                }
                handleConnectionLoss(state.address, isGattEnd = state.isSessionEnd)
            }

            is PeripheralBluetoothState.Error -> {
                failWith(
                    "Mdoc - Error: ${state.reason.message}",
                    SessionErrorReason.InvalidBluetoothState(
                        PeripheralBluetoothStateException(state.reason)
                    )
                )
            }

            PeripheralBluetoothState.Idle -> Unit

            is PeripheralBluetoothState.Ended -> handleSessionEnded(state)

            is PeripheralBluetoothState.MessageReceived -> handleMessageReceived(state.message)
        }
    }

    private suspend fun HolderSession.stopEngagementAdvertising() {
        try {
            transportLock.withLock {
                work.coroutineContext.ensureActive()
                peripheralBluetoothTransport.stopAdvertising()
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (@Suppress("TooGenericExceptionCaught") exception: Exception) {
            synchronized(sessionLock) {
                if (canAct()) {
                    failWith(
                        message = "Unable to stop engagement advertising",
                        reason = SessionErrorReason.InvalidBluetoothState(exception)
                    )
                }
            }
        }
    }

    private fun HolderSession.handleMessageReceived(message: ByteArray) {
        sessionTimer.reset()
        when (val type = inboundMessageClassifier.getMessageType(message)) {
            is InboundMessageType.SessionEstablishment ->
                handleSessionEstablishment(message)

            is InboundMessageType.StatusOnly ->
                handlePeerTermination(type.status)

            is InboundMessageType.Unknown -> {
                logger.error(logTag, UNRECOGNISED_MESSAGE, LoggerException(UNRECOGNISED_MESSAGE))
                work.launch {
                    sendTerminationAndFail(
                        IllegalStateException(UNRECOGNISED_MESSAGE)
                    )
                }
            }
        }
    }

    @Suppress("LongMethod", "NestedBlockDepth")
    private fun HolderSession.handleSessionEstablishment(message: ByteArray) {
        val keypair = validateSessionEstablishmentPreconditions() ?: return

        try {
            val deviceRequest = decryptDeviceRequestUseCase.execute(
                sessionEstablishmentBytes = message,
                engagement = sessionContext.engagement,
                holderPrivateKey = keypair,
                decryptCounter = sessionContext.decryptCounter,
                onDeriveSkDevice = { skDevice ->
                    updateSessionContext {
                        it.copy(skDevice = skDevice)
                    }
                },
                onDeriveSessionTranscript = { transcript ->
                    updateSessionContext {
                        it.copy(sessionTranscriptBytes = transcript)
                    }
                }
            )

            updateSessionContext {
                it.copy(decryptCounter = it.decryptCounter + 1u)
            }

            // To be removed in: https://govukverify.atlassian.net/browse/DCMAW-23451 (EX2)
            if (trustedReaderCertificates.isEmpty()) {
                // Empty list: only reachable via the deprecated presentCredentialSdk path,
                // which hardcodes emptyList(). Reader authentication is skipped to preserve
                // the existing behaviour. Temporarily populate authenticatedReaderRequest with
                // dummy privacy-policy and organisation name.
                logger.debug(logTag, "Cert list is empty")
                updateSessionContext {
                    it.copy(
                        authenticatedReaderRequest = authenticatedReaderRequestFactory.create(
                            deviceRequest.docRequests.first()
                        )
                    )
                }

                sessionContext.authenticatedReaderRequest?.let {
                    logger.debug(logTag, "privacy policy = ${it.privacyPolicyUrl}")
                    logger.debug(logTag, "organisation name = ${it.readerOrganizationName}")
                }

                if (!deviceRequestContainsPortrait(deviceRequest)) {
                    logger.error(
                        logTag,
                        PORTRAIT_POLICY_VIOLATION,
                        IllegalArgumentException(PORTRAIT_POLICY_VIOLATION)
                    )
                    work.launch {
                        handlePolicyViolation()
                    }
                    return
                }

                val requestedDocType = deviceRequest.docRequests.first().itemsRequest.docType
                work.launch {
                    requestAndValidateCredential(requestedDocType, deviceRequest)
                }
            } else {
                work.launch {
                    processReaderAuthenticationAndCredentials(deviceRequest)
                }
                return
            }
        } catch (e: ReaderAuthenticationFailure) {
            work.launch {
                handleReaderAuthFailure(e)
            }
        } catch (e: DeviceRequestValidationException) {
            work.launch {
                handleDeviceRequestValidationFailure(e)
            }
        } catch (e: DeviceRequestDecodingException) {
            work.launch {
                handleDeviceRequestFailure(e)
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            work.launch {
                sendTerminationAndFail(e)
            }
        }
    }

    /**
     * Validates that the session is in the correct state and has a valid keypair.
     * Returns the [ECPrivateKey] if preconditions are met, or `null` if termination was triggered.
     */
    private fun HolderSession.validateSessionEstablishmentPreconditions(): ECPrivateKey? {
        val stateAtEntry = currentState.value

        if (stateAtEntry !is HolderSessionState.ProcessingEstablishment) {
            val message = "Sequencing violation: message received in state $stateAtEntry"
            logger.error(
                logTag,
                message,
                IllegalStateException(message)
            )
            work.launch {
                sendTerminationAndFail(
                    IllegalStateException(
                        "Sequencing violation: message received in state $stateAtEntry"
                    )
                )
            }
            return null
        }

        return (sessionContext.keyPair?.private as? ECPrivateKey).also { keypair ->
            if (keypair == null) {
                work.launch {
                    sendTerminationAndFail(
                        IllegalStateException("Invalid or missing keypair")
                    )
                }
            }
        }
    }

    private suspend fun HolderSession.requestAndValidateCredential(
        requestedDocType: String,
        deviceRequest: DeviceRequest
    ) {
        try {
            val result = credentialRequestHandler.requestAndValidate(
                requestedDocType,
                deviceRequest
            )

            synchronized(sessionLock) {
                if (!canAct() ||
                    currentState.value !is HolderSessionState.ProcessingEstablishment
                ) {
                    return
                }
                updateSessionContext {
                    it.copy(
                        validatedCredential = result.validatedCredential,
                        filteredIssuerSigned = result.filteredIssuerSigned
                    )
                }

                val authenticatedReaderRequest =
                    checkNotNull(sessionContext.authenticatedReaderRequest)
                val presentation = ConsentPresentationFactory.create(
                    matchedAttributes = result.matchedAttributes,
                    authenticatedReaderRequest = authenticatedReaderRequest
                )
                logger.debug(logTag, CredentialRequestHandlerImpl.LOG_DOCTYPE_MATCH)
                safeTransitionTo(
                    HolderSessionState.AwaitingUserConsent(request = deviceRequest),
                    HolderPresentation.Consent(presentation)
                )
            }
        } catch (e: CredentialRequestException) {
            handleNoMatchTermination(e)
        }
    }

    private suspend fun HolderSession.handleNoMatchTermination(exception: Exception) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val context = sessionContext
        val skDevice = context.skDevice

        if (skDevice != null) {
            val isAgeOverLimit = exception.cause is AgeOverNNRequestLimitException

            val deviceResponseStatus = if (isAgeOverLimit) Status.GENERAL_ERROR else Status.OK

            val sessionDataBytes = holderCryptoService.buildErrorSessionData(
                deviceResponseStatus = deviceResponseStatus,
                sessionDataStatus = SessionDataStatus.SESSION_TERMINATION,
                skDevice = skDevice,
                encryptCounter = context.encryptCounter
            )

            val finalState = if (isAgeOverLimit) {
                HolderSessionState.Complete.Failed(
                    SessionError(
                        message = AgeOverNNRequestLimitException.MESSAGE,
                        reason = SessionErrorReason.AgeOverNNRequestLimit
                    )
                )
            } else {
                HolderSessionState.Complete.Success(
                    HolderSessionState.Complete.SuccessReason.UnfulfillableRequest
                )
            }

            terminateSession(
                finalState = finalState,
                sessionDataToSend = sessionDataBytes
            )
        } else {
            sendTerminationAndFail(
                IllegalStateException("Missing skDevice during no-match termination")
            )
        }
    }

    private suspend fun HolderSession.handleDeviceRequestFailure(
        exception: DeviceRequestDecodingException
    ) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val context = sessionContext
        val skDevice = checkNotNull(context.skDevice) {
            "skDevice must be derived before handling DeviceRequest failure"
        }

        val sessionDataBytes = holderCryptoService.buildErrorSessionData(
            deviceResponseStatus = Status.CBOR_DECODING_ERROR,
            sessionDataStatus = SessionDataStatus.SESSION_TERMINATION,
            skDevice = skDevice,
            encryptCounter = context.encryptCounter
        )

        terminateSession(
            finalState = HolderSessionState.Complete.Failed(
                SessionError(message = exception.message ?: UNKNOWN_ERROR, exception = exception)
            ),
            sessionDataToSend = sessionDataBytes
        )
    }

    private suspend fun HolderSession.handleDeviceRequestValidationFailure(
        exception: DeviceRequestValidationException
    ) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val context = sessionContext
        val skDevice = checkNotNull(context.skDevice) {
            "skDevice must be derived before handling DeviceRequest validation failure"
        }

        val sessionDataBytes = holderCryptoService.buildErrorSessionData(
            deviceResponseStatus = Status.CBOR_VALIDATION_ERROR,
            sessionDataStatus = SessionDataStatus.SESSION_TERMINATION,
            skDevice = skDevice,
            encryptCounter = context.encryptCounter
        )

        terminateSession(
            finalState = HolderSessionState.Complete.Failed(
                SessionError(message = exception.message ?: UNKNOWN_ERROR, exception = exception)
            ),
            sessionDataToSend = sessionDataBytes
        )
    }

    private suspend fun HolderSession.handlePolicyViolation() {
        val context = sessionContext
        val skDevice = checkNotNull(context.skDevice) {
            "skDevice must be derived before handling policy violation"
        }

        val sessionDataBytes = holderCryptoService.buildErrorSessionData(
            deviceResponseStatus = Status.GENERAL_ERROR,
            sessionDataStatus = SessionDataStatus.SESSION_TERMINATION,
            skDevice = skDevice,
            encryptCounter = context.encryptCounter
        )

        terminateSession(
            finalState = HolderSessionState.Complete.Failed(
                SessionError(
                    message = PORTRAIT_POLICY_VIOLATION,
                    exception = IllegalStateException(PORTRAIT_POLICY_VIOLATION)
                )
            ),
            sessionDataToSend = sessionDataBytes
        )
    }

    private suspend fun HolderSession.handleReaderAuthFailure(
        failure: ReaderAuthenticationFailure
    ) {
        logger.error(logTag, "Reader Authentication Failed: ${failure.reason}", failure)
        val context = sessionContext
        val skDevice = checkNotNull(context.skDevice) {
            "skDevice must be derived before handling reader authentication failure"
        }

        val sessionDataBytes = holderCryptoService.buildErrorSessionData(
            deviceResponseStatus = Status.GENERAL_ERROR,
            sessionDataStatus = SessionDataStatus.SESSION_TERMINATION,
            skDevice = skDevice,
            encryptCounter = context.encryptCounter
        )

        terminateSession(
            finalState = HolderSessionState.Complete.Failed(
                SessionError(
                    message = "Reader Authentication Failed: ${failure.reason}",
                    exception = failure
                )
            ),
            sessionDataToSend = sessionDataBytes
        )
    }

    private suspend fun HolderSession.processReaderAuthenticationAndCredentials(
        deviceRequest: DeviceRequest
    ) {
        val transcript = checkNotNull(sessionContext.sessionTranscriptBytes) {
            "Missing session transcript"
        }

        val supportedCandidates = deviceRequest.docRequests.filter {
            it.itemsRequest.docType in listOf(DocumentType.Mdl.value)
        }

        if (supportedCandidates.isEmpty()) {
            handleNoMatchTermination(CredentialRequestException("Unfulfillable request"))
            return
        }

        var lastAuthFailure: ReaderAuthenticationFailure? = null

        for (candidate in supportedCandidates) {
            val failure = evaluateCandidate(candidate, deviceRequest.version, transcript)
                ?: return
            (failure as? ReaderAuthenticationFailure)?.let {
                lastAuthFailure = it
            }
        }

        if (lastAuthFailure != null) {
            handleReaderAuthFailure(lastAuthFailure)
        } else {
            handleNoMatchTermination(CredentialRequestException("Unfulfillable request"))
        }
    }

    private suspend fun HolderSession.evaluateCandidate(
        candidate: DocRequest,
        version: String,
        transcript: ByteArray
    ): Throwable? {
        val candidateDeviceRequest = DeviceRequest(
            version = version,
            docRequests = listOf(candidate)
        )

        return try {
            val outcome = readerAuthentication.authenticateDeviceRequest(
                deviceRequest = candidateDeviceRequest,
                sessionTranscriptBytes = transcript,
                supportedDocumentTypes = listOf(DocumentType.Mdl.value),
                trustedReaderCertificates = sessionContext.trustedReaderCertificates
            )

            when (outcome) {
                is ReaderAuthenticationResult.Success -> {
                    val authReq = outcome.authenticatedReaderRequest
                    logger.debug(
                        logTag,
                        "Reader Authenticated: Org = ${authReq.readerOrganizationName}," +
                            " Privacy Policy URL = ${authReq.privacyPolicyUrl}"
                    )
                    if (!docRequestContainsPortrait(authReq.docRequest)) {
                        val exception = IllegalStateException(PORTRAIT_POLICY_VIOLATION)

                        logger.error(
                            logTag,
                            PORTRAIT_POLICY_VIOLATION,
                            exception
                        )
                        return exception
                    }

                    synchronized(sessionLock) {
                        if (!canAct()) return null
                        updateSessionContext {
                            it.copy(authenticatedReaderRequest = authReq)
                        }
                    }

                    val requestedDocType = authReq.docRequest.itemsRequest.docType
                    try {
                        requestAndValidateCredential(requestedDocType, candidateDeviceRequest)
                        null
                    } catch (e: CredentialRequestException) {
                        logger.error(
                            logTag,
                            "Candidate failed attribute matching: ${e.message}",
                            e
                        )
                        e
                    }
                }

                is ReaderAuthenticationResult.Unfulfillable -> {
                    CredentialRequestException("Unfulfillable candidate")
                }
            }
        } catch (e: ReaderAuthenticationFailure) {
            e
        }
    }

    private fun deviceRequestContainsPortrait(deviceRequest: DeviceRequest): Boolean =
        deviceRequest.docRequests.any { docRequest ->
            docRequestContainsPortrait(docRequest)
        }

    private fun docRequestContainsPortrait(docRequest: DocRequest): Boolean =
        docRequest.itemsRequest.nameSpaces.any { (namespace, elements) ->
            namespace == DocumentType.Mdl.NAMESPACE &&
                elements.containsKey(MdlAttribute.Portrait.value)
        }

    private fun HolderSession.sendTerminationAndFail(exception: Exception) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val sessionDataBytes = holderCryptoService.buildTerminationSessionData(
            SessionDataStatus.SESSION_TERMINATION
        )

        terminateSession(
            finalState = HolderSessionState.Complete.Failed(
                SessionError(message = exception.message ?: UNKNOWN_ERROR, exception = exception)
            ),
            sessionDataToSend = sessionDataBytes
        )
    }

    private fun HolderSession.failWith(
        message: String,
        reason: SessionErrorReason,
        sendEndCommand: Boolean = true
    ) {
        logger.warning(logTag, message)
        terminateSession(
            finalState = HolderSessionState.Complete.Failed(
                SessionError(message = message, reason = reason)
            ),
            sendEndCommand = sendEndCommand
        )
    }

    private fun HolderSession.safeTransitionTo(
        state: HolderSessionState,
        presentation: HolderPresentation? = null
    ) {
        if (currentState.value == state) {
            if (presentation != null) publishPresentation(presentation)
            return
        }
        try {
            transitionTo(state)
            if (ending == null) {
                if (state is HolderSessionState.PresentingEngagement) {
                    engagementTimer.start(engagementTimingPolicy.qrVisibleDuration) {
                        enterGraceWindow()
                    }
                } else {
                    engagementTimer.stop()
                }
            }
            if (presentation != null) {
                publishPresentation(presentation)
            }
            logger.debug(logTag, "$TRANSITION_SUCCESSFUL_TO_STATE $state")
        } catch (exception: IllegalStateException) {
            logger.error(
                logTag,
                CANNOT_TRANSITION_TO_STATE.format(currentState.value, state),
                exception
            )
        }
    }

    private fun HolderSession.enterGraceWindow() {
        synchronized(sessionLock) {
            if (!canAct() || currentState.value !is HolderSessionState.PresentingEngagement) return
            val engagement = holderDisplayState.value.presentation as? HolderPresentation.Engagement
                ?: return
            publishPresentation(
                engagement.copy(presentation = engagement.presentation.withoutQr())
            )
            engagementTimer.start(engagementTimingPolicy.graceDelay) {
                refreshEngagementSession()
            }
        }
    }

    private fun HolderSession.refreshEngagementSession() {
        synchronized(sessionLock) {
            if (!canAct() || currentState.value !is HolderSessionState.PresentingEngagement) return
            terminateSession(HolderSessionState.Complete.Expired)
        }
    }

    private fun HolderSession.handlePeerTermination(status: SessionDataStatus) {
        logger.debug(
            logTag,
            "Peer termination received (status: $status) in state ${currentState.value}"
        )
        if (currentState.value is HolderSessionState.AwaitingVerifierResolution) {
            val outcome = if (status == SessionDataStatus.SESSION_TERMINATION) {
                HolderSessionState.Complete.Success()
            } else {
                HolderSessionState.Complete.Failed(
                    SessionError(
                        message = "Status error: unexpected status ${status.code}",
                        reason = SessionErrorReason.StatusError(status.code)
                    )
                )
            }
            terminateSession(outcome)
        } else {
            terminateSession(
                HolderSessionState.Complete.Failed(
                    SessionError(
                        message = "Peer terminated session (status: $status)",
                        reason = SessionErrorReason.PeerTermination
                    )
                )
            )
        }
    }

    private fun HolderSession.handleSessionEnded(state: PeripheralBluetoothState.Ended) {
        if (state.status == SessionEndStates.SUCCESS) {
            logger.debug(logTag, "Mdoc - Ending session")
        } else {
            val message = "Mdoc - Error while ending session: ${state.status}"
            logger.error(logTag, message, LoggerException(message))
        }

        handleConnectionLoss(isGattEnd = true)
    }

    private fun HolderSession.handleConnectionLoss(
        address: String? = null,
        isGattEnd: Boolean = false
    ) {
        val stateAtEntry = currentState.value

        if (stateAtEntry.isComplete() || stateAtEntry is HolderSessionState.SendingTermination) {
            return
        }

        when (stateAtEntry) {
            is HolderSessionState.ReadyToPresent,
            is HolderSessionState.PresentingEngagement -> {
                val finalState = if (isGattEnd) {
                    HolderSessionState.Complete.Cancelled
                } else {
                    val message = address?.let { "Device $it disconnected unexpectedly" }
                        ?: "Connection lost unexpectedly"
                    HolderSessionState.Complete.Failed(
                        SessionError(
                            message = message,
                            reason = SessionErrorReason.InvalidBluetoothState(
                                BluetoothDisconnectedException(
                                    "Bluetooth disconnected unexpectedly",
                                    IllegalStateException(message)
                                )
                            )
                        )
                    )
                }
                terminateSession(finalState)
            }

            is HolderSessionState.ProcessingEstablishment,
            is HolderSessionState.AwaitingUserConsent,
            is HolderSessionState.ProcessingResponse -> {
                val message = address?.let { "Device $it disconnected unexpectedly" }
                    ?: "Connection lost unexpectedly"
                failWith(
                    message = message,
                    reason = SessionErrorReason.InvalidBluetoothState(
                        BluetoothDisconnectedException(
                            "Bluetooth disconnected unexpectedly",
                            IllegalStateException(message)
                        )
                    ),
                    sendEndCommand = false
                )
            }

            is HolderSessionState.AwaitingVerifierResolution -> {
                terminateSession(HolderSessionState.Complete.Success())
            }

            else -> {
                terminateSession(HolderSessionState.Complete.Cancelled)
            }
        }
    }

    private fun HolderSession.cancel() {
        if (ending == HolderSessionState.Complete.Expired) {
            ending = HolderSessionState.Complete.Cancelled
            blockDisplayActions()
        } else {
            terminateSession(HolderSessionState.Complete.Cancelled, sendEndCommand = true)
        }
    }

    private fun HolderSession.terminateSession(
        finalState: HolderSessionState.Complete,
        sessionDataToSend: ByteArray? = null,
        sendEndCommand: Boolean = false
    ) {
        synchronized(sessionLock) {
            if (!canAct()) return
            ending = finalState
            if (finalState != HolderSessionState.Complete.Expired) blockDisplayActions()
            if (transportRequested && (sessionDataToSend != null || sendEndCommand)) {
                safeTransitionTo(HolderSessionState.SendingTermination)
            }
            engagementTimer.stop()
            sessionTimer.stop()
            work.cancel()

            // The caller can be a Session job, which has just been cancelled.
            appCoroutineScope.launch {
                val cleanupFailure = if (transportRequested) {
                    closeTransport(sessionDataToSend, sendEndCommand)
                } else {
                    null
                }
                finishSession(this@terminateSession, cleanupFailure)
            }
        }
    }

    private suspend fun closeTransport(
        sessionDataToSend: ByteArray?,
        sendEndCommand: Boolean
    ): HolderSessionState.Complete.Failed? = transportLock.withLock {
        try {
            val sent = sessionDataToSend != null && sendTerminationData(sessionDataToSend)
            if (sent || sendEndCommand) {
                holderSessionTerminator.terminate()
            } else {
                peripheralBluetoothTransport.stop(sendEndCommand = false)
            }
            null
        } catch (exception: CancellationException) {
            throw exception
        } catch (@Suppress("TooGenericExceptionCaught") exception: Exception) {
            logger.error(logTag, "Unable to stop Holder Bluetooth transport", exception)
            HolderSessionState.Complete.Failed(
                SessionError(
                    "Unable to stop sharing",
                    SessionErrorReason.InvalidBluetoothState(exception)
                )
            )
        }
    }

    private suspend fun sendTerminationData(data: ByteArray): Boolean = try {
        peripheralBluetoothTransport.sendMessage(data = data)
    } catch (exception: CancellationException) {
        throw exception
    } catch (@Suppress("TooGenericExceptionCaught") exception: Exception) {
        logger.error(logTag, "Unable to send Holder termination data", exception)
        peripheralBluetoothTransport.stop(sendEndCommand = false)
        throw exception
    }

    private fun finishSession(
        session: HolderSession,
        cleanupFailure: HolderSessionState.Complete.Failed?
    ) {
        synchronized(sessionLock) {
            if (activeSession !== session) return
            val finalState = cleanupFailure ?: checkNotNull(session.ending)
            session.safeTransitionTo(finalState)
            session.updateSessionContext {
                HolderSessionContext(it.sessionUuid, keyPair = null, engagement = "", qrCode = "")
            }
            activeSession = null

            when {
                discardResult -> publishIdle()

                finalState is HolderSessionState.Complete.Expired -> {
                    try {
                        startSession(renewing = true)
                    } catch (exception: IllegalStateException) {
                        handleStartFailure(exception)
                    }
                }

                else -> publishResolution(finalState)
            }
        }
    }

    private fun publishPresentation(presentation: HolderPresentation) {
        displayState.value = presentation.displayState()
    }

    private fun publishResolution(outcome: HolderSessionState.Complete) {
        displayState.value = outcome.toHolderDisplayState()
    }

    private fun blockDisplayActions() {
        displayState.value = displayState.value.copy(cancellation = HolderCancellation.Blocked)
    }

    private fun publishIdle() {
        displayState.value = HolderDisplayState()
    }

    private fun HolderSession.canAct(): Boolean =
        activeSession === this && ending == null && !isComplete()

    /**
     * The validated inputs required to sign and build a device response, captured up front from
     * the session context so the signing coroutine does not re-read mutable session state.
     * Not a `data class`: it holds [ByteArray]s and needs no structural equality.
     */
    private class PendingConsent(
        val sessionTranscript: ByteArray,
        val deviceRequest: DeviceRequest,
        val validatedCredential: ValidatedCredential,
        val filteredIssuerSigned: IssuerSigned,
        val skDevice: ByteArray
    )

    private companion object {
        val INACTIVITY_TIMEOUT = 300.seconds
        const val UNKNOWN_ERROR = "Unknown error"
        const val PORTRAIT_POLICY_VIOLATION =
            "Policy violation: DeviceRequest does not request portrait attribute"
        const val UNRECOGNISED_MESSAGE =
            "Sequencing violation: inbound message is not a recognised type"
        const val SIGNING_CANCELLED =
            "Local authentication cancelled during signing; remaining on consent screen."
        const val SIGNING_FAILED = "Unable to sign the credential"
    }
}
