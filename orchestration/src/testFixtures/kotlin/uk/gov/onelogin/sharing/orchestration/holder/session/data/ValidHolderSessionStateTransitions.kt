package uk.gov.onelogin.sharing.orchestration.holder.session.data

import com.google.testing.junit.testparameterinjector.TestParameters
import com.google.testing.junit.testparameterinjector.TestParametersValuesProvider
import uk.gov.onelogin.sharing.cryptoService.DeviceRequestStub.deviceRequestStub
import uk.gov.onelogin.sharing.orchestration.holder.session.EngagementPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.consentPresentationStub
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.preflightEmptyPermissions
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.successStub
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.userCancellation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.userJourneyFailure

class ValidHolderSessionStateTransitions : TestParametersValuesProvider() {
    override fun provideValues(context: Context?): List<TestParameters.TestParametersValues?>? =
        inputs.mapIndexed { index, (testName, initial, transition) ->
            TestParameters.TestParametersValues.builder()
                .name("${index + 1}. $testName")
                .addParameter("initial", initial)
                .addParameter("transition", transition)
                .build()
        }

    companion object {
        private val notStartedTransitions = listOf(
            "Holder session begins initialising" to preflightEmptyPermissions,
            "Holder session meets all prerequisites" to HolderSessionState.ReadyToPresent,
            "User cancels before startup completes" to userCancellation,
            "Incapable device fails prerequisite checks" to userJourneyFailure
        ).map { (testName, transition) ->
            Triple(
                testName,
                HolderSessionState.NotStarted,
                transition
            )
        }
        private val preflightTransitions = listOf(
            "User still isn't meeting prerequisites" to preflightEmptyPermissions,
            "User cancels during permission request" to userCancellation,
            "User permanently denies requested permissions" to userJourneyFailure,
            "User allows all requested permissions" to HolderSessionState.ReadyToPresent,
            "Preflight fails and begins termination" to HolderSessionState.SendingTermination
        ).map { (testName, transition) ->
            Triple(
                testName,
                preflightEmptyPermissions,
                transition
            )
        }
        private val readyToPresentTransitions = listOf(
            "User cancels whilst generating QR code is shown" to userCancellation,
            "QR generation fails" to userJourneyFailure,
            "Generated QR code gets shown to the User" to
                HolderSessionStateStubs.presentingEngagementStub,
            "Ready to present fails and begins termination" to HolderSessionState.SendingTermination
        ).map { (testName, transition) ->
            Triple(
                testName,
                HolderSessionState.ReadyToPresent,
                transition
            )
        }
        private val presentingEngagementTransitions = listOf(
            "User cancels from the QR code screen" to userCancellation,
            "QR generation fails" to userJourneyFailure,
            "QR code handshake completes" to HolderSessionState.ProcessingEstablishment(),
            "Handshake fails and begins termination" to HolderSessionState.SendingTermination,
            "Engagement session expires and is refreshed" to HolderSessionState.Complete.Expired
        ).map { (testName, transition) ->
            Triple(
                testName,
                HolderSessionStateStubs.presentingEngagementStub,
                transition
            )
        }
        private val connectingTransitions = listOf(
            "User cancels whilst connecting with Verifier device" to userCancellation,
            "Connection with verifier device cannot be established" to userJourneyFailure,
            "Receives Verifier device's data transfer request" to
                HolderSessionState.AwaitingUserConsent(deviceRequestStub, consentPresentationStub),
            "No matching attributes begins session termination" to
                HolderSessionState.SendingTermination,
            "No matching attributes terminates successfully" to successStub
        ).map { (testName, transition) ->
            Triple(
                testName,
                HolderSessionState.ProcessingEstablishment(),
                transition
            )
        }
        private val awaitingUserConsentTransitions = listOf(
            "User cancels the data transfer request" to userCancellation,
            "Data transfer disconnects before completion" to userJourneyFailure,
            "Holder device begins processing the response" to
                HolderSessionState.ProcessingResponse(),
            "Consent fails and begins termination" to HolderSessionState.SendingTermination
        ).map { (testName, transition) ->
            Triple(
                testName,
                HolderSessionState.AwaitingUserConsent(deviceRequestStub, consentPresentationStub),
                transition
            )
        }
        private val processingResponseTransitions = listOf(
            "User cancels the journey whilst validating the response" to userCancellation,
            "Failure occurs when validating the Verifier response" to userJourneyFailure,
            "Holder sends response and awaits verifier resolution" to
                HolderSessionState.AwaitingVerifierResolution(),
            "Holder begins session termination protocol" to
                HolderSessionState.SendingTermination,
            "User completes the Holder User journey" to successStub
        ).map { (testName, transition) ->
            Triple(
                testName,
                HolderSessionState.ProcessingResponse(),
                transition
            )
        }

        private val awaitingVerifierResolutionTransitions = listOf(
            "User cancels whilst awaiting verifier resolution" to userCancellation,
            "Failure occurs whilst awaiting verifier resolution" to userJourneyFailure,
            "Verifier resolves and journey completes" to successStub,
            "Verifier resolution fails and begins termination" to
                HolderSessionState.SendingTermination
        ).map { (testName, transition) ->
            Triple(
                testName,
                HolderSessionState.AwaitingVerifierResolution(),
                transition
            )
        }

        private val terminatingSessionTransitions = listOf(
            "User cancels whilst session is terminating" to userCancellation,
            "Failure occurs during session termination" to userJourneyFailure,
            "Session termination completes successfully" to successStub
        ).map { (testName, transition) ->
            Triple(
                testName,
                HolderSessionState.SendingTermination,
                transition
            )
        }

        val inputs: List<Triple<String, HolderSessionState, HolderSessionState>> =
            notStartedTransitions +
                preflightTransitions +
                readyToPresentTransitions +
                presentingEngagementTransitions +
                connectingTransitions +
                awaitingUserConsentTransitions +
                processingResponseTransitions +
                awaitingVerifierResolutionTransitions +
                terminatingSessionTransitions
    }
}
