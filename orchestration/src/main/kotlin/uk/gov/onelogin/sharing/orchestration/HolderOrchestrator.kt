package uk.gov.onelogin.sharing.orchestration

import androidx.annotation.Keep
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import java.security.cert.X509Certificate
import java.security.interfaces.ECPrivateKey
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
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
import uk.gov.onelogin.sharing.orchestration.Orchestrator.LogMessages.createSessionResetMessage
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
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionManager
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
    sessionFactory: SessionFactory<HolderSession>,
    contextFactory: SessionFactory<HolderSessionContext>,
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
    private val engagementTimingPolicy: EngagementTimingPolicy = EngagementTimingPolicy(),
    private val sessionManager: HolderSessionManager = HolderSessionManager(
        parentScope = appCoroutineScope,
        session = sessionFactory.create(),
        contextFactory = contextFactory
    )
) : Orchestrator.Holder {
    private var transportStateJob: Job? = null
    private var consentInFlight = false
    private var signingJob: Job? = null
    private var teardownJob: Job? = null
    private var pendingStart: Job? = null

    private val currentSession: HolderSession
        get() = checkNotNull(sessionManager.current) { "No active session" }

    private val sessionState: HolderSessionState
        get() = currentSession.currentState.value

    private val currentContext: HolderSessionContext
        get() = checkNotNull(currentSession.sessionContext) { "No session context" }

    private val postPreflightChecks: () -> Unit = {
        sessionManager.post {
            if (sessionManager.current != null) {
                performPreflightChecks()
            }
        }
    }

    override val holderSessionState: StateFlow<HolderSessionState> = sessionManager.state

    init {
        transportStateJob = sessionManager.post {
            peripheralBluetoothTransport.state.collect {
                handleMdocState(it)
            }
        }
    }

    override fun start() {
        sessionManager.post { requestStart() }
    }

    private fun requestStart() {
        val teardown = teardownJob?.takeIf { it.isActive }
        if (teardown == null) {
            startBehaviour()
            return
        }

        // a released session is still tearing down
        // start once finished, so new session's advertising can't overlap
        pendingStart?.cancel()
        pendingStart = sessionManager.post {
            teardown.join()
            pendingStart = null
            startBehaviour()
        }
    }

    private fun startBehaviour() {
        val session = sessionManager.current ?: checkNotNull(sessionManager.start())

        if (session.isComplete()) {
            consentInFlight = false
            sessionManager.refresh()
            logger.debug(
                logTag,
                recreateSessionOnStartMessage(Orchestrator.Holder.JOURNEY_NAME)
            )
        }

        if (sessionState !is HolderSessionState.NotStarted) {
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

        performPreflightChecks()
    }

    private fun performPreflightChecks() {
        try {
            prerequisiteGate.evaluatePrerequisites(
                Prerequisite.BLUETOOTH
            ).also {
                logger.debug(
                    logTag,
                    completedPrerequisiteChecks(
                        journey = Orchestrator.Holder.JOURNEY_NAME,
                        response = it
                    )
                )
            }.let { prerequisiteCheck ->
                handleStartPrerequisiteCheck(prerequisiteCheck)
                logger.debug(logTag, START_ORCHESTRATION_SUCCESS)
            }
        } catch (exception: IllegalStateException) {
            START_ORCHESTRATION_ERROR.let { logMessage ->
                logger.error(
                    logTag,
                    logMessage,
                    OrchestratorCannotStartException(logMessage, exception)
                )
            }
        }
    }

    private fun handleStartPrerequisiteCheck(prerequisiteCheck: List<MissingPrerequisite>) {
        if (prerequisiteCheck.isEmpty()) {
            safeTransitionTo(HolderSessionState.ReadyToPresent)

            sessionManager.launch {
                peripheralBluetoothTransport.start(
                    serviceUuid = currentContext.sessionUuid
                )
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
        } else {
            val checkResponse = prerequisiteCheck[0]

            when {
                !checkResponse.isRecoverable() -> {
                    HolderSessionState.Complete.Failed(
                        SessionError(
                            "Device cannot perform journey",
                            SessionErrorReason.UnrecoverablePrerequisite(checkResponse)
                        )
                    )
                }

                else -> {
                    val wasAwaitingBluetoothEnabled =
                        (sessionState as? HolderSessionState.Preflight)
                            ?.requiresBluetoothEnabled() == true

                    HolderSessionState.Preflight(
                        missingPrerequisites = prerequisiteCheck,
                        enableBluetoothDenied = wasAwaitingBluetoothEnabled,
                        onComplete = postPreflightChecks
                    )
                }
            }.let(::safeTransitionTo)
        }
    }

    override suspend fun confirmConsent() {
        sessionManager.post { confirmConsentBehaviour() }.join()
    }

    private fun confirmConsentBehaviour() {
        if (sessionManager.current == null) return
        // Guard against re-entry (e.g. double taps). Because signing now suspends on the
        // consumer's local-auth prompt, the session state remains AwaitingUserConsent until
        // execute() completes, so the state check alone cannot prevent concurrent submissions.
        if (consentInFlight) {
            logger.debug(logTag, "confirmConsent ignored: a submission is already in flight")
            return
        }
        consentInFlight = true

        val state = sessionState as? HolderSessionState.AwaitingUserConsent
        val context = currentContext
        try {
            assert(state is HolderSessionState.AwaitingUserConsent) {
                "confirmConsent called in an invalid state: $state"
            }
            checkNotNull(state)
            val activeSession = currentSession
            activeSession.updateConsentPresentation { it.copy(isBusy = true) }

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

            val sessionUuid = context.sessionUuid
            signingJob = sessionManager.launch {
                signAndRespond(submission, activeSession)
            }
        } catch (e: IllegalStateException) {
            consentInFlight = false
            sessionManager.launch {
                sendTerminationAndFail(e)
            }
        }
    }

    private suspend fun signAndRespond(submission: PendingConsent, activeSession: HolderSession) {
        try {
            val document = confirmConsentUseCase.execute(
                sessionTranscript = submission.sessionTranscript,
                deviceRequest = submission.deviceRequest,
                validatedCredential = submission.validatedCredential,
                filteredIssuerSigned = submission.filteredIssuerSigned
            )

            // The signing prompt can suspend for a long time. If the session was reset (replaced)
            // or terminated/cancelled while signing was in progress, the captured document and
            // skDevice no longer belong to the active session, so the response is discarded.
            if (!currentCoroutineContext().isActive || activeSession.isComplete()) {
                consentInFlight = false
                logger.debug(
                    logTag,
                    "Session changed during signing; discarding stale device response"
                )
                return
            }

            safeTransitionTo(HolderSessionState.ProcessingResponse())
            sendDeviceResponse(document = document, skDevice = submission.skDevice)
        } catch (e: CredentialSigningException.Recoverable) {
            // Neutral outcome: keep the session active on the consent screen.
            // The user can retry, deny, or cancel.
            val state = sessionState as? HolderSessionState.AwaitingUserConsent
            consentInFlight = false
            activeSession.updateConsentPresentation { it.copy(isBusy = false) }
            logger.debug(logTag, "$SIGNING_CANCELLED ${e.message ?: ""}".trimEnd())
        } catch (e: DeviceSignatureException) {
            handleFatalSigningFailure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            handleFatalSigningFailure(
                DeviceSignatureException(
                    e.message ?: "Unexpected error building or sending device response",
                    e
                )
            )
        }
    }

    private suspend fun sendDeviceResponse(
        document: VerifiableDocument.WithPresentation,
        skDevice: ByteArray
    ) {
        val context = currentContext
        val sessionDataBytes = holderCryptoService.buildDeviceResponse(
            documents = listOf(document),
            skDevice = skDevice,
            encryptCounter = context.encryptCounter
        )

        val sent = peripheralBluetoothTransport.sendMessage(
            data = sessionDataBytes
        )
        sessionTimer.reset()

        currentSession.updateSessionContext {
            it.copy(encryptCounter = it.encryptCounter + 1u)
        }

        if (sent) {
            safeTransitionTo(HolderSessionState.AwaitingVerifierResolution())
        } else {
            failWith(
                message = "Failed to send DeviceResponse",
                reason = SessionErrorReason.CannotSendMessage
            )
        }
    }

    private suspend fun handleFatalSigningFailure(exception: DeviceSignatureException) {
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
        sessionManager.post { denyConsentBehaviour() }.join()
    }

    private fun denyConsentBehaviour() {
        if (sessionManager.current == null) return

        val state = sessionState
        val context = currentContext
        try {
            check(state is HolderSessionState.AwaitingUserConsent) {
                "denyConsent called in an invalid state: $state"
            }

            signingJob?.cancel()
            consentInFlight = false

            val skDevice = checkNotNull(context.skDevice) {
                "Missing skDevice"
            }

            val sessionDataBytes = holderCryptoService.buildErrorSessionData(
                deviceResponseStatus = Status.OK,
                sessionDataStatus = SessionDataStatus.SESSION_TERMINATION,
                skDevice = skDevice,
                encryptCounter = context.encryptCounter
            )

            sessionManager.launch {
                terminateSession(
                    finalState = HolderSessionState.Complete.Success(
                        HolderSessionState.Complete.SuccessReason.Denied
                    ),
                    sessionDataToSend = sessionDataBytes
                )
            }
        } catch (e: IllegalStateException) {
            sessionManager.launch {
                sendTerminationAndFail(e)
            }
        }
    }

    override fun cancel() {
        sessionManager.post { cancelBehaviour() }
    }

    private fun cancelBehaviour() {
        if (sessionManager.current?.isComplete() != false) return
        signingJob?.cancel()
        consentInFlight = false
        sessionManager.launch {
            terminateSession(
                finalState = HolderSessionState.Complete.Cancelled,
                sessionDataToSend = null,
                sendEndCommand = true
            )
        }
    }

    override fun reset() = release()

    override fun release() {
        sessionManager.post { releaseBehaviour() }
    }

    private fun releaseBehaviour() {
        // leaving again before a waiting start has run means it should never run
        pendingStart?.cancel()
        pendingStart = null

        val session = sessionManager.current ?: return
        val state = session.currentState.value

        val isBluetoothRunning = state !is HolderSessionState.NotStarted && !state.isComplete()
        if (isBluetoothRunning) {
            // must complete even if session ends
            teardownJob = sessionManager.post { holderSessionTerminator.terminate() }
        }

        engagementTimer.stop()
        signingJob?.cancel()
        consentInFlight = false
        sessionManager.end()
        logger.debug(
            logTag,
            createSessionResetMessage(Orchestrator.Holder.JOURNEY_NAME)
        )
    }

    private fun enterGraceWindow() {
        currentSession.updateEngagementPresentation { it.withoutQr() }
        val refresh = sessionManager.launch(CoroutineStart.LAZY) { refreshEngagementSession() }
        engagementTimer.start(engagementTimingPolicy.graceDelay) {
            refresh?.join()
        }
    }

    private suspend fun refreshEngagementSession() {
        if (sessionState !is HolderSessionState.PresentingEngagement) {
            logger.debug(
                logTag,
                "Skipping engagement refresh: session is no longer presenting engagement"
            )
            return
        }

        peripheralBluetoothTransport.stop(
            sendEndCommand = false
        )
        sessionManager.refresh()
        performPreflightChecks()
    }

    private fun stopAdvertising(sendEndCommand: Boolean) {
        sessionManager.post {
            peripheralBluetoothTransport.stop(
                sendEndCommand = sendEndCommand
            )
        }
    }

    @Suppress("LongMethod")
    private fun handleMdocState(state: PeripheralBluetoothState) {
        logger.debug(logTag, "state = $state")

        val currentState = sessionManager.current?.currentState?.value ?: return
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
                val inactivityTimeout = sessionManager.launch(CoroutineStart.LAZY) {
                    cancelBehaviour()
                }
                sessionTimer.start(INACTIVITY_TIMEOUT) { inactivityTimeout?.join() }

                safeTransitionTo(HolderSessionState.ProcessingEstablishment())
                sessionManager.launch {
                    peripheralBluetoothTransport.stopAdvertising()
                }
                logger.debug(logTag, "Mdoc - Connected: ${state.address}")
            }

            is PeripheralBluetoothState.Disconnected -> {
                if (state.isSessionEnd) {
                    logger.debug(logTag, "BLE session terminated successfully via GATT End command")
                    stopAdvertising(sendEndCommand = false)
                } else {
                    handleConnectionLoss(state.address)
                }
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

    private fun handleMessageReceived(message: ByteArray) {
        sessionTimer.reset()
        when (val type = inboundMessageClassifier.getMessageType(message)) {
            is InboundMessageType.SessionEstablishment ->
                handleSessionEstablishment(message)

            is InboundMessageType.StatusOnly ->
                handlePeerTermination(type.status)

            is InboundMessageType.Unknown -> {
                logger.error(logTag, UNRECOGNISED_MESSAGE, LoggerException(UNRECOGNISED_MESSAGE))
                sessionManager.launch {
                    sendTerminationAndFail(
                        IllegalStateException(UNRECOGNISED_MESSAGE)
                    )
                }
            }
        }
    }

    private fun handleSessionEnded(state: PeripheralBluetoothState.Ended) {
        if (state.status == SessionEndStates.SUCCESS) {
            logger.debug(logTag, "Mdoc - Ending session")
        } else {
            val message = "Mdoc - Error while ending session: ${state.status}"
            logger.error(logTag, message, LoggerException(message))
        }

        handleConnectionLoss(isGattEnd = true)
    }

    @Suppress("LongMethod", "NestedBlockDepth")
    private fun handleSessionEstablishment(message: ByteArray) {
        val keypair = validateSessionEstablishmentPreconditions() ?: return

        try {
            val deviceRequest = decryptDeviceRequestUseCase.execute(
                sessionEstablishmentBytes = message,
                engagement = currentContext.engagement,
                holderPrivateKey = keypair,
                decryptCounter = currentContext.decryptCounter,
                onDeriveSkDevice = { skDevice ->
                    currentSession.updateSessionContext {
                        it.copy(skDevice = skDevice)
                    }
                },
                onDeriveSessionTranscript = { transcript ->
                    currentSession.updateSessionContext {
                        it.copy(sessionTranscriptBytes = transcript)
                    }
                }
            )

            currentSession.updateSessionContext {
                it.copy(decryptCounter = it.decryptCounter + 1u)
            }

            // To be removed in: https://govukverify.atlassian.net/browse/DCMAW-23451 (EX2)
            if (trustedReaderCertificates.isEmpty()) {
                // Empty list: only reachable via the deprecated presentCredentialSdk path,
                // which hardcodes emptyList(). Reader authentication is skipped to preserve
                // the existing behaviour. Temporarily populate authenticatedReaderRequest with
                // dummy privacy-policy and organisation name.
                logger.debug(logTag, "Cert list is empty")
                currentSession.updateSessionContext {
                    it.copy(
                        authenticatedReaderRequest = authenticatedReaderRequestFactory.create(
                            deviceRequest.docRequests.first()
                        )
                    )
                }

                currentSession.sessionContext?.authenticatedReaderRequest?.let {
                    logger.debug(logTag, "privacy policy = ${it.privacyPolicyUrl}")
                    logger.debug(logTag, "organisation name = ${it.readerOrganizationName}")
                }

                if (!deviceRequestContainsPortrait(deviceRequest)) {
                    logger.error(
                        logTag,
                        PORTRAIT_POLICY_VIOLATION,
                        IllegalArgumentException(PORTRAIT_POLICY_VIOLATION)
                    )
                    sessionManager.launch {
                        handlePolicyViolation()
                    }
                    return
                }

                val requestedDocType = deviceRequest.docRequests.first().itemsRequest.docType
                sessionManager.launch {
                    requestAndValidateCredential(requestedDocType, deviceRequest)
                }
            } else {
                sessionManager.launch {
                    processReaderAuthenticationAndCredentials(deviceRequest)
                }
                return
            }
        } catch (e: ReaderAuthenticationFailure) {
            sessionManager.launch {
                handleReaderAuthFailure(e)
            }
        } catch (e: DeviceRequestValidationException) {
            sessionManager.launch {
                handleDeviceRequestValidationFailure(e)
            }
        } catch (e: DeviceRequestDecodingException) {
            sessionManager.launch {
                handleDeviceRequestFailure(e)
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            sessionManager.launch {
                sendTerminationAndFail(e)
            }
        }
    }

    /**
     * Validates that the session is in the correct state and has a valid keypair.
     * Returns the [ECPrivateKey] if preconditions are met, or `null` if termination was triggered.
     */
    private fun validateSessionEstablishmentPreconditions(): ECPrivateKey? {
        val currentState = sessionState

        if (currentState !is HolderSessionState.ProcessingEstablishment) {
            val message = "Sequencing violation: message received in state $currentState"
            logger.error(
                logTag,
                message,
                IllegalStateException(message)
            )
            sessionManager.launch {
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
                sessionManager.launch {
                    sendTerminationAndFail(
                        IllegalStateException("Invalid or missing keypair")
                    )
                }
            }
        }
    }

    private suspend fun requestAndValidateCredential(
        requestedDocType: String,
        deviceRequest: DeviceRequest
    ) {
        try {
            val result = credentialRequestHandler.requestAndValidate(
                requestedDocType,
                deviceRequest
            )

            currentSession.updateSessionContext {
                it.copy(
                    validatedCredential = result.validatedCredential,
                    filteredIssuerSigned = result.filteredIssuerSigned
                )
            }

            val authenticatedReaderRequest = currentContext.authenticatedReaderRequest
                ?: error(
                    "AuthenticatedReaderRequest must be present before building the consent screen"
                )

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
        } catch (e: CredentialRequestException) {
            handleNoMatchTermination(e)
        }
    }

    private suspend fun handleNoMatchTermination(exception: Exception) {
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

    private suspend fun handleDeviceRequestFailure(exception: DeviceRequestDecodingException) {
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

    private suspend fun handleDeviceRequestValidationFailure(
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

    private suspend fun handlePolicyViolation() {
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

    private suspend fun handleReaderAuthFailure(failure: ReaderAuthenticationFailure) {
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

    private suspend fun processReaderAuthenticationAndCredentials(deviceRequest: DeviceRequest) {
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

    private suspend fun evaluateCandidate(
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

                    currentSession.updateSessionContext {
                        it.copy(authenticatedReaderRequest = authReq)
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

    private suspend fun sendTerminationAndFail(exception: Exception) {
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

    private fun failWith(message: String, reason: SessionErrorReason) {
        logger.warning(logTag, message)
        sessionManager.launch {
            terminateSession(
                finalState = HolderSessionState.Complete.Failed(
                    SessionError(message = message, reason = reason)
                ),
                sendEndCommand = true
            )
        }
    }

    private fun safeTransitionTo(
        state: HolderSessionState,
        logMessage: String = CANNOT_TRANSITION_TO_STATE.format(
            sessionState,
            state
        ),
        exceptionWrapper: ((String, Throwable) -> Exception)? = null
    ) {
        if (sessionState == state) {
            return
        }

        try {
            currentSession.transitionTo(state)
            if (state is HolderSessionState.PresentingEngagement) {
                val graceWindow = sessionManager.launch(CoroutineStart.LAZY) { enterGraceWindow() }
                engagementTimer.start(engagementTimingPolicy.qrVisibleDuration) {
                    graceWindow?.join()
                }
            } else {
                engagementTimer.stop()
            }
            if (state.isComplete()) {
                sessionTimer.stop()
            }
            logger.debug(logTag, "$TRANSITION_SUCCESSFUL_TO_STATE $state")
        } catch (exception: IllegalStateException) {
            val loggedException = exceptionWrapper?.invoke(logMessage, exception) ?: exception
            logger.error(logTag, logMessage, loggedException)
        }
    }

    private fun handlePeerTermination(status: SessionDataStatus) {
        val currentState = sessionState
        logger.debug(logTag, "Peer termination received (status: $status) in state: $currentState")

        when (currentState) {
            is HolderSessionState.AwaitingVerifierResolution -> {
                if (status == SessionDataStatus.SESSION_TERMINATION) {
                    safeTransitionTo(HolderSessionState.Complete.Success())
                } else {
                    safeTransitionTo(
                        HolderSessionState.Complete.Failed(
                            SessionError(
                                message = "Status error: unexpected status ${status.code}",
                                reason = SessionErrorReason.StatusError(status.code)
                            )
                        )
                    )
                }
                logger.debug(logTag, STOPPING_BLE_ADVERTISING)
                stopAdvertising(sendEndCommand = false)
                logger.debug(logTag, "Holder session terminated")
            }

            else -> {
                logger.debug(logTag, STOPPING_BLE_ADVERTISING)
                stopAdvertising(sendEndCommand = false)
                safeTransitionTo(
                    HolderSessionState.Complete.Failed(
                        SessionError(
                            message = "Peer terminated session (status: $status)",
                            reason = SessionErrorReason.PeerTermination
                        )
                    )
                )
            }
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

    private fun handleConnectionLoss(address: String? = null, isGattEnd: Boolean = false) {
        val currentState = sessionState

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
                sessionManager.launch { terminateSession(finalState) }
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
                    )
                )
            }

            is HolderSessionState.AwaitingVerifierResolution -> {
                sessionManager.launch {
                    terminateSession(finalState = HolderSessionState.Complete.Success())
                }
            }

            else -> {
                sessionManager.launch {
                    terminateSession(finalState = HolderSessionState.Complete.Cancelled)
                }
            }
        }
    }

    private suspend fun terminateSession(
        finalState: HolderSessionState,
        sessionDataToSend: ByteArray? = null,
        sendEndCommand: Boolean = false
    ) {
        val context = currentContext
        safeTransitionTo(HolderSessionState.SendingTermination)

        var sent = sessionDataToSend == null
        if (sessionDataToSend != null) {
            sent = peripheralBluetoothTransport.sendMessage(
                data = sessionDataToSend
            )
            sessionTimer.reset()
        }

        if (sent && sessionDataToSend != null) {
            holderSessionTerminator.terminate()
        } else if (sendEndCommand) {
            holderSessionTerminator.terminate()
        } else {
            stopAdvertising(sendEndCommand = false)
        }

        safeTransitionTo(finalState)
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
        const val STOPPING_BLE_ADVERTISING = "Stopping BLE advertising"
        const val SIGNING_CANCELLED =
            "Local authentication cancelled during signing; remaining on consent screen."
        const val SIGNING_FAILED = "Unable to sign the credential"
    }
}
