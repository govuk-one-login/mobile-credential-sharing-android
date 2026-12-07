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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    private var activeSession: RunningSession? = null
    private val displayState = MutableStateFlow<HolderSessionState>(HolderSessionState.NotStarted)
    override val holderSessionState: StateFlow<HolderSessionState> = displayState.asStateFlow()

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
            if (displayState.value.isComplete()) {
                logger.debug(
                    logTag,
                    recreateSessionOnStartMessage(Orchestrator.Holder.JOURNEY_NAME)
                )
            }

            try {
                startSession()
            } catch (exception: IllegalStateException) {
                handleStartFailure(exception)
            }
        }
    }

    private fun startSession() {
        val run = RunningSession(sessionFactory.create())
        activeSession = run
        displayState.value = run.currentState
        when {
            run.currentState is HolderSessionState.NotStarted -> run.performPreflightChecks()

            run.currentState.isComplete() -> {
                run.work.cancel()
                activeSession = null
            }

            run.currentState !is HolderSessionState.Preflight -> run.observeTransport()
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
        activeSession?.terminateSession(failure) ?: run { displayState.value = failure }
    }

    private fun resumePreflight(sessionId: UUID) {
        synchronized(sessionLock) {
            val run = activeSession ?: return
            if (run.currentContext.sessionUuid == sessionId &&
                run.canAct() && run.currentState is HolderSessionState.Preflight
            ) {
                run.performPreflightChecks()
            }
        }
    }

    private fun RunningSession.performPreflightChecks() {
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

    private fun RunningSession.handleStartPrerequisiteCheck(
        prerequisiteCheck: List<MissingPrerequisite>
    ) {
        if (prerequisiteCheck.isEmpty()) {
            safeTransitionTo(HolderSessionState.ReadyToPresent)
            observeTransport()
            val serviceUuid = currentContext.sessionUuid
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

            val qrCode = currentContext.qrCode
            if (qrCode.isNotEmpty()) {
                safeTransitionTo(
                    HolderSessionState.PresentingEngagement(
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

        val sessionId = currentContext.sessionUuid
        safeTransitionTo(
            HolderSessionState.Preflight(
                missingPrerequisites = prerequisiteCheck,
                enableBluetoothDenied = (currentState as? HolderSessionState.Preflight)
                    ?.requiresBluetoothEnabled() == true,
                onComplete = { resumePreflight(sessionId) }
            )
        )
    }

    override suspend fun confirmConsent() {
        synchronized(sessionLock) {
            activeSession?.takeIf { it.canAct() }?.confirmConsentBehaviour()
        }
    }

    private fun RunningSession.confirmConsentBehaviour() {
        if (currentState !is HolderSessionState.AwaitingUserConsent) return
        if (consentInFlight) {
            logger.debug(logTag, "confirmConsent ignored: a submission is already in flight")
            return
        }
        consentInFlight = true

        val state = currentState as? HolderSessionState.AwaitingUserConsent
        val context = currentContext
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

    private suspend fun RunningSession.signAndRespond(submission: PendingConsent) {
        try {
            val document = confirmConsentUseCase.execute(
                sessionTranscript = submission.sessionTranscript,
                deviceRequest = submission.deviceRequest,
                validatedCredential = submission.validatedCredential,
                filteredIssuerSigned = submission.filteredIssuerSigned
            )

            synchronized(sessionLock) {
                if (!canAct() || currentState !is HolderSessionState.AwaitingUserConsent) return
                safeTransitionTo(HolderSessionState.ProcessingResponse())
            }
            sendDeviceResponse(document = document, skDevice = submission.skDevice)
        } catch (e: CredentialSigningException.Recoverable) {
            synchronized(sessionLock) {
                if (!canAct() || currentState !is HolderSessionState.AwaitingUserConsent) return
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

    private fun RunningSession.setConsentBusy(busy: Boolean) {
        val state = currentState as? HolderSessionState.AwaitingUserConsent ?: return
        val updated = state.copy(presentation = state.presentation.copy(isBusy = busy))
        session.update(updated)
        displayState.value = updated
    }

    private suspend fun RunningSession.sendDeviceResponse(
        document: VerifiableDocument.WithPresentation,
        skDevice: ByteArray
    ) {
        val sessionDataBytes = synchronized(sessionLock) {
            if (!canAct()) return
            holderCryptoService.buildDeviceResponse(
                documents = listOf(document),
                skDevice = skDevice,
                encryptCounter = currentContext.encryptCounter
            )
        }

        val sent = transportLock.withLock {
            work.coroutineContext.ensureActive()
            peripheralBluetoothTransport.sendMessage(data = sessionDataBytes)
        }

        synchronized(sessionLock) {
            if (!canAct()) return
            sessionTimer.reset()
            session.updateSessionContext { it.copy(encryptCounter = it.encryptCounter + 1u) }

            if (sent) {
                safeTransitionTo(HolderSessionState.AwaitingVerifierResolution())
            } else {
                failWith(
                    message = "Failed to send DeviceResponse",
                    reason = SessionErrorReason.CannotSendMessage
                )
            }
        }
    }

    private fun RunningSession.handleFatalSigningFailure(exception: DeviceSignatureException) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val context = currentContext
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

    override suspend fun denyConsent() {
        synchronized(sessionLock) {
            activeSession?.takeIf { it.canAct() }?.denyConsentBehaviour()
        }
    }

    private fun RunningSession.denyConsentBehaviour() {
        if (currentState !is HolderSessionState.AwaitingUserConsent) return
        try {
            val context = currentContext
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

    override fun cancel() {
        synchronized(sessionLock) {
            activeSession?.cancel()
        }
    }

    override fun dismiss() {
        synchronized(sessionLock) {
            val run = activeSession
            if (run == null) {
                displayState.value = HolderSessionState.NotStarted
            } else {
                run.discardResult = true
                run.cancel()
            }
        }
    }

    override fun reset() = dismiss()

    private fun RunningSession.cancel() {
        if (ending == HolderSessionState.Complete.Expired) {
            ending = HolderSessionState.Complete.Cancelled
        } else {
            terminateSession(HolderSessionState.Complete.Cancelled, sendEndCommand = true)
        }
    }

    private fun RunningSession.enterGraceWindow() {
        synchronized(sessionLock) {
            if (!canAct() || currentState !is HolderSessionState.PresentingEngagement) return
            session.updateEngagementPresentation { it.withoutQr() }
            displayState.value = currentState
            engagementTimer.start(engagementTimingPolicy.graceDelay) {
                refreshEngagementSession()
            }
        }
    }

    private fun RunningSession.refreshEngagementSession() {
        synchronized(sessionLock) {
            if (!canAct() || currentState !is HolderSessionState.PresentingEngagement) return
            terminateSession(HolderSessionState.Complete.Expired)
        }
    }

    private fun RunningSession.observeTransport() {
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
    private fun RunningSession.handleMdocState(state: PeripheralBluetoothState) {
        logger.debug(logTag, "state = $state")

        val currentState = currentState
        when {
            currentState.isComplete() -> "Session already complete, ignoring BLE state"

            currentState is HolderSessionState.SendingTermination ->
                "Session complete or terminating, ignoring BLE state"

            currentState is HolderSessionState.NotStarted ->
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

                safeTransitionTo(HolderSessionState.ProcessingEstablishment())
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

    private suspend fun RunningSession.stopEngagementAdvertising() {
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

    private fun RunningSession.handleMessageReceived(message: ByteArray) {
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

    private fun RunningSession.handleSessionEnded(state: PeripheralBluetoothState.Ended) {
        if (state.status == SessionEndStates.SUCCESS) {
            logger.debug(logTag, "Mdoc - Ending session")
        } else {
            val message = "Mdoc - Error while ending session: ${state.status}"
            logger.error(logTag, message, LoggerException(message))
        }

        handleConnectionLoss(isGattEnd = true)
    }

    @Suppress("LongMethod", "NestedBlockDepth")
    private fun RunningSession.handleSessionEstablishment(message: ByteArray) {
        val keypair = validateSessionEstablishmentPreconditions() ?: return

        try {
            val deviceRequest = decryptDeviceRequestUseCase.execute(
                sessionEstablishmentBytes = message,
                engagement = currentContext.engagement,
                holderPrivateKey = keypair,
                decryptCounter = currentContext.decryptCounter,
                onDeriveSkDevice = { skDevice ->
                    session.updateSessionContext {
                        it.copy(skDevice = skDevice)
                    }
                },
                onDeriveSessionTranscript = { transcript ->
                    session.updateSessionContext {
                        it.copy(sessionTranscriptBytes = transcript)
                    }
                }
            )

            session.updateSessionContext {
                it.copy(decryptCounter = it.decryptCounter + 1u)
            }

            // To be removed in: https://govukverify.atlassian.net/browse/DCMAW-23451 (EX2)
            if (trustedReaderCertificates.isEmpty()) {
                // Empty list: only reachable via the deprecated presentCredentialSdk path,
                // which hardcodes emptyList(). Reader authentication is skipped to preserve
                // the existing behaviour. Temporarily populate authenticatedReaderRequest with
                // dummy privacy-policy and organisation name.
                logger.debug(logTag, "Cert list is empty")
                session.updateSessionContext {
                    it.copy(
                        authenticatedReaderRequest = authenticatedReaderRequestFactory.create(
                            deviceRequest.docRequests.first()
                        )
                    )
                }

                currentContext.authenticatedReaderRequest?.let {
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
    private fun RunningSession.validateSessionEstablishmentPreconditions(): ECPrivateKey? {
        val currentState = currentState

        if (currentState !is HolderSessionState.ProcessingEstablishment) {
            val message = "Sequencing violation: message received in state $currentState"
            logger.error(
                logTag,
                message,
                IllegalStateException(message)
            )
            work.launch {
                sendTerminationAndFail(
                    IllegalStateException(
                        "Sequencing violation: message received in state $currentState"
                    )
                )
            }
            return null
        }

        return (currentContext.keyPair?.private as? ECPrivateKey).also { keypair ->
            if (keypair == null) {
                work.launch {
                    sendTerminationAndFail(
                        IllegalStateException("Invalid or missing keypair")
                    )
                }
            }
        }
    }

    private suspend fun RunningSession.requestAndValidateCredential(
        requestedDocType: String,
        deviceRequest: DeviceRequest
    ) {
        try {
            val result = credentialRequestHandler.requestAndValidate(
                requestedDocType,
                deviceRequest
            )

            synchronized(sessionLock) {
                if (!canAct() || currentState !is HolderSessionState.ProcessingEstablishment) return
                session.updateSessionContext {
                    it.copy(
                        validatedCredential = result.validatedCredential,
                        filteredIssuerSigned = result.filteredIssuerSigned
                    )
                }

                val authenticatedReaderRequest =
                    checkNotNull(currentContext.authenticatedReaderRequest)
                val presentation = ConsentPresentationFactory.create(
                    matchedAttributes = result.matchedAttributes,
                    authenticatedReaderRequest = authenticatedReaderRequest
                )
                logger.debug(logTag, CredentialRequestHandlerImpl.LOG_DOCTYPE_MATCH)
                safeTransitionTo(
                    HolderSessionState.AwaitingUserConsent(
                        request = deviceRequest,
                        presentation = presentation
                    )
                )
            }
        } catch (e: CredentialRequestException) {
            handleNoMatchTermination(e)
        }
    }

    private suspend fun RunningSession.handleNoMatchTermination(exception: Exception) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val context = currentContext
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

    private suspend fun RunningSession.handleDeviceRequestFailure(
        exception: DeviceRequestDecodingException
    ) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val context = currentContext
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

    private suspend fun RunningSession.handleDeviceRequestValidationFailure(
        exception: DeviceRequestValidationException
    ) {
        logger.error(logTag, exception.message ?: UNKNOWN_ERROR, exception)
        val context = currentContext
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

    private suspend fun RunningSession.handlePolicyViolation() {
        val context = currentContext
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

    private suspend fun RunningSession.handleReaderAuthFailure(
        failure: ReaderAuthenticationFailure
    ) {
        logger.error(logTag, "Reader Authentication Failed: ${failure.reason}", failure)
        val context = currentContext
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

    private suspend fun RunningSession.processReaderAuthenticationAndCredentials(
        deviceRequest: DeviceRequest
    ) {
        val transcript = checkNotNull(currentContext.sessionTranscriptBytes) {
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

    private suspend fun RunningSession.evaluateCandidate(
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
                trustedReaderCertificates = currentContext.trustedReaderCertificates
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
                        session.updateSessionContext {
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

    private fun RunningSession.sendTerminationAndFail(exception: Exception) {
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

    private fun RunningSession.failWith(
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

    private fun RunningSession.safeTransitionTo(state: HolderSessionState) {
        if (currentState == state) return
        try {
            session.transitionTo(state)
            if (ending == null) {
                if (state is HolderSessionState.PresentingEngagement) {
                    engagementTimer.start(engagementTimingPolicy.qrVisibleDuration) {
                        enterGraceWindow()
                    }
                } else {
                    engagementTimer.stop()
                }
            }
            if (state !is HolderSessionState.Complete) displayState.value = state
            logger.debug(logTag, "$TRANSITION_SUCCESSFUL_TO_STATE $state")
        } catch (exception: IllegalStateException) {
            logger.error(
                logTag,
                CANNOT_TRANSITION_TO_STATE.format(currentState, state),
                exception
            )
        }
    }

    private fun RunningSession.handlePeerTermination(status: SessionDataStatus) {
        logger.debug(logTag, "Peer termination received (status: $status) in state $currentState")
        if (currentState is HolderSessionState.AwaitingVerifierResolution) {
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

    private fun deviceRequestContainsPortrait(deviceRequest: DeviceRequest): Boolean =
        deviceRequest.docRequests.any { docRequest ->
            docRequestContainsPortrait(docRequest)
        }

    private fun docRequestContainsPortrait(docRequest: DocRequest): Boolean =
        docRequest.itemsRequest.nameSpaces.any { (namespace, elements) ->
            namespace == DocumentType.Mdl.NAMESPACE &&
                elements.containsKey(MdlAttribute.Portrait.value)
        }

    private fun RunningSession.handleConnectionLoss(
        address: String? = null,
        isGattEnd: Boolean = false
    ) {
        val currentState = currentState

        if (currentState.isComplete() || currentState is HolderSessionState.SendingTermination) {
            return
        }

        when (currentState) {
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

    private fun RunningSession.terminateSession(
        finalState: HolderSessionState.Complete,
        sessionDataToSend: ByteArray? = null,
        sendEndCommand: Boolean = false
    ) {
        synchronized(sessionLock) {
            if (!canAct()) return
            ending = finalState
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
        run: RunningSession,
        cleanupFailure: HolderSessionState.Complete.Failed?
    ) {
        synchronized(sessionLock) {
            val finalState = cleanupFailure ?: checkNotNull(run.ending)
            run.safeTransitionTo(finalState)
            run.session.updateSessionContext {
                HolderSessionContext(it.sessionUuid, keyPair = null, engagement = "", qrCode = "")
            }
            activeSession = null

            when {
                run.discardResult -> displayState.value = HolderSessionState.NotStarted

                finalState is HolderSessionState.Complete.Expired -> {
                    try {
                        startSession()
                    } catch (exception: IllegalStateException) {
                        handleStartFailure(exception)
                    }
                }

                else -> displayState.value = finalState
            }
        }
    }

    private inner class RunningSession(val session: HolderSession) {
        val work = CoroutineScope(
            appCoroutineScope.coroutineContext +
                SupervisorJob(appCoroutineScope.coroutineContext[Job])
        )
        var ending: HolderSessionState.Complete? = null
        var discardResult: Boolean = false
        var transportRequested: Boolean = false
        var consentInFlight: Boolean = false
        val currentContext: HolderSessionContext get() = session.sessionContext
        val currentState: HolderSessionState get() = session.currentState.value

        fun canAct(): Boolean = activeSession === this && ending == null && !session.isComplete()
    }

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
