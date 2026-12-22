package uk.gov.onelogin.sharing.orchestration.holder.session

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.google.testing.junit.testparameterinjector.TestParameters
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.hamcrest.CoreMatchers
import org.hamcrest.MatcherAssert
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.awaitingUserConsentStub
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.engagementPresentationStub
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.hiddenEngagementPresentationStub
import uk.gov.onelogin.sharing.orchestration.holder.session.data.CompleteHolderSessionStates
import uk.gov.onelogin.sharing.orchestration.holder.session.data.HolderSessionContextStub.holderSessionContextStub
import uk.gov.onelogin.sharing.orchestration.holder.session.data.InvalidHolderSessionStateTransitions
import uk.gov.onelogin.sharing.orchestration.holder.session.data.ValidHolderSessionStateTransitions
import uk.gov.onelogin.sharing.orchestration.session.matchers.StateContainerMatchers

@RunWith(TestParameterInjector::class)
class HolderSessionImplTest {

    private var initialState: HolderSessionState = HolderSessionState.NotStarted

    private var validTransitions = validHolderTransitions

    private val logger = MemorisedLogger()
    private val session by lazy {
        HolderSessionImpl(
            logger = logger,
            internalState = MutableStateFlow(initialState),
            transitionMap = validTransitions,
            initialContext = holderSessionContextStub
        )
    }

    @Test
    @TestParameters(valuesProvider = InvalidHolderSessionStateTransitions::class)
    fun `IllegalStateExceptions occur when performing invalid transitions`(
        initial: HolderSessionState,
        transition: HolderSessionState
    ) = runTest {
        initialState = initial
        val exception = Assert.assertThrows(IllegalStateException::class.java) {
            session.transitionTo(transition)
        }

        MatcherAssert.assertThat(
            exception.message,
            CoreMatchers.equalTo(
                "Current state (${session.currentState.value::class.java.simpleName}) " +
                    "cannot transition to: ${transition::class.java.simpleName}"
            )
        )

        MatcherAssert.assertThat(
            session,
            StateContainerMatchers.hasCurrentState(initial)
        )

        assert("Cannot complete transition" in logger)
    }

    @Test
    fun `IllegalStateExceptions occur when the current state has no transitions available`(
        @TestParameter(valuesProvider = CompleteHolderSessionStates::class)
        state: HolderSessionState
    ) = runTest {
        initialState = state
        val exception = Assert.assertThrows(IllegalStateException::class.java) {
            session.transitionTo(state)
        }

        MatcherAssert.assertThat(
            exception.message,
            CoreMatchers.equalTo(
                "Cannot find applicable transitions for current state: " +
                    state::class.java.simpleName
            )
        )

        MatcherAssert.assertThat(
            session,
            StateContainerMatchers.hasCurrentState(state)
        )

        assert("Cannot complete transition" in logger)
    }

    @Test
    @TestParameters(valuesProvider = ValidHolderSessionStateTransitions::class)
    fun `Can successfully transition to a valid state`(
        initial: HolderSessionState,
        transition: HolderSessionState
    ) = runTest {
        initialState = initial
        session.transitionTo(transition)

        MatcherAssert.assertThat(
            session,
            StateContainerMatchers.hasCurrentState(transition)
        )

        assert(
            "Transitioned from '${initial::class.java.simpleName}' to " +
                "'${transition::class.java.simpleName}'" in logger
        )
    }

    @Test
    fun `updateEngagementPresentation hides the QR in place without a validated transition`() =
        runTest {
            initialState = HolderSessionState.PresentingEngagement(
                engagementPresentationStub.copy(qrPayload = "qr")
            )

            Assert.assertFalse(
                HolderSessionState.PresentingEngagement::class in session.getAvailableTransitions()
            )

            session.updateEngagementPresentation { it.withoutQr() }

            MatcherAssert.assertThat(
                session,
                StateContainerMatchers.hasCurrentState(
                    HolderSessionState.PresentingEngagement(
                        EngagementPresentation(qrPayload = null, cancelRequiresConfirmation = false)
                    )
                )
            )
        }

    @Test
    fun `updateEngagementPresentation is a no-op when the presentation matches`() = runTest {
        val state = HolderSessionState.PresentingEngagement(
            hiddenEngagementPresentationStub
        )
        initialState = state

        session.updateEngagementPresentation { it.withoutQr() }

        MatcherAssert.assertThat(
            session,
            StateContainerMatchers.hasCurrentState(state)
        )
    }

    @Test
    fun `updateEngagementPresentation is a no-op outside PresentingEngagement`(
        @TestParameter(valuesProvider = CompleteHolderSessionStates::class)
        state: HolderSessionState
    ) = runTest {
        initialState = state

        session.updateEngagementPresentation { it.withoutQr() }

        MatcherAssert.assertThat(
            session,
            StateContainerMatchers.hasCurrentState(state)
        )
    }

    @Test
    fun `updateConsentPresentation updates in place without a validated transition`() = runTest {
        val consent = awaitingUserConsentStub as HolderSessionState.AwaitingUserConsent
        initialState = consent

        Assert.assertFalse(
            HolderSessionState.AwaitingUserConsent::class in session.getAvailableTransitions()
        )

        session.updateConsentPresentation { it.copy(isBusy = true) }

        MatcherAssert.assertThat(
            session,
            StateContainerMatchers.hasCurrentState(
                consent.copy(presentation = consent.presentation.copy(isBusy = true))
            )
        )
    }

    @Test
    fun `updateConsentPresentation is a no-op when the presentation matches`() = runTest {
        initialState = awaitingUserConsentStub

        session.updateConsentPresentation { it.copy() }

        MatcherAssert.assertThat(
            session,
            StateContainerMatchers.hasCurrentState(awaitingUserConsentStub)
        )
        assert(
            "Transitioned from 'AwaitingUserConsent' to 'AwaitingUserConsent'" !in logger
        )
    }

    @Test
    fun `updateConsentPresentation is a no-op outside awaitingUserConsent`(
        @TestParameter(valuesProvider = CompleteHolderSessionStates::class)
        state: HolderSessionState
    ) = runTest {
        initialState = state

        session.updateConsentPresentation { it.copy(isBusy = true) }

        MatcherAssert.assertThat(
            session,
            StateContainerMatchers.hasCurrentState(state)
        )
    }

    @Test
    fun `updateSessionContext does nothing when there is no context`() {
        val session = HolderSessionImpl(logger = logger, initialContext = null)
        session.updateSessionContext { holderSessionContextStub }
        assertNull(session.sessionContext)
    }

    @Test
    fun `replaceSessionContext swaps the whole context including to null`() {
        val session = HolderSessionImpl(logger = logger, initialContext = holderSessionContextStub)
        val replacement = holderSessionContextStub.copy(qrCode = "replacement")

        session.replaceSessionContext(replacement)
        assertSame(replacement, session.sessionContext)

        session.replaceSessionContext(null)
        assertNull(session.sessionContext)
    }
}
