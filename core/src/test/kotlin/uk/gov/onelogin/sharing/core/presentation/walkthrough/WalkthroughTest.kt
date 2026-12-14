package uk.gov.onelogin.sharing.core.presentation.walkthrough

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WalkthroughTest {
    @get:Rule
    val composeTestRule = WalkthroughRule()

    @Test
    fun `Starts on the first step with only Close and Next`() = runTest {
        render(stepCount = 3)

        assertStepIsDisplayed(1, 3)
        onBody(1).assertIsDisplayed()
        onExitButton().assertIsDisplayed()
        onNextButton().assertIsDisplayed()
        assertBackButtonIsHidden()
    }

    @Test
    fun `A single step shows the final button and Close immediately`() = runTest {
        render(stepCount = 1)

        assertStepIsDisplayed(1, 1)
        onFinalButton().assertIsDisplayed()
        onExitButton().assertIsDisplayed()
        assertTextIsHidden(next)
        assertBackButtonIsHidden()
    }

    @Test
    fun `Rejects an empty step list`() {
        assertFailsWith<IllegalArgumentException> {
            composeTestRule.render(stepCount = 0)
            composeTestRule.waitForIdle()
        }
    }

    @Test
    fun `Uses the supplied button titles`() = runTest {
        render(stepCount = 1, finalButtonTitle = "Finish", exitButtonTitle = "Skip")

        onFinalButton("Finish").assertIsDisplayed()
        onExitButton("Skip").assertIsDisplayed()
        assertTextIsHidden(done)
        assertTextIsHidden(close)
    }

    @Test
    fun `Next moves forward and shows the final button on the last step`() = runTest {
        render(stepCount = 3)

        performNextClick()
        waitForIdle()
        assertStepIsDisplayed(2, 3)
        onBackButton().assertIsDisplayed()
        onNextButton().assertIsDisplayed()

        performNextClick()
        waitForIdle()
        assertStepIsDisplayed(3, 3)
        onFinalButton().assertIsDisplayed()
        assertTextIsHidden(next)
    }

    @Test
    fun `Back button moves back and hides on the first step`() = runTest {
        render(stepCount = 3)
        performNextClick()
        waitForIdle()

        performBackClick()
        waitForIdle()

        assertStepIsDisplayed(1, 3)
        assertBackButtonIsHidden()
    }

    @Test
    fun `Swiping moves to the adjacent step`() = runTest {
        render(stepCount = 3)

        performSwipeToNextStep()
        waitForIdle()
        assertStepIsDisplayed(2, 3)
        onBackButton().assertIsDisplayed()

        performSwipeToPreviousStep()
        waitForIdle()
        assertStepIsDisplayed(1, 3)
        assertBackButtonIsHidden()
    }

    @Test
    fun `Swiping past the last step stays on the last step`() = runTest {
        render(stepCount = 2)
        performNextClick()
        waitForIdle()

        performSwipeToNextStep()
        waitForIdle()

        assertStepIsDisplayed(2, 2)
        onFinalButton().assertIsDisplayed()
    }

    @Test
    fun `System Back moves back a step`() = runTest {
        render(stepCount = 3)
        performNextClick()
        waitForIdle()

        performSystemBack()

        assertStepIsDisplayed(1, 3)
        assertEquals(0, hostBackCount)
    }

    @Test
    fun `System Back on the first step is consumed without exiting`() = runTest {
        render(stepCount = 3)

        performSystemBack()

        assertStepIsDisplayed(1, 3)
        assertEquals(0, hostBackCount)
        assertEquals(0, exitCount)
    }

    @Test
    fun `Long content scrolls with the indicator while the controls stay fixed`() = runTest {
        render(stepCount = 2, longContent = true)

        performScrollToEndOfLongContent()

        onLastLongLine().assertIsDisplayed()
        onIndicator(1, 2).assertIsNotDisplayed()
        onExitButton().assertIsDisplayed()
        onNextButton().assertIsDisplayed()
    }

    @Test
    fun `The final button calls onComplete on each tap`() = runTest {
        render(stepCount = 1)

        repeat(2) {
            performFinalClick()
            waitForIdle()
        }

        assertEquals(2, completeCount)
        assertEquals(0, exitCount)
    }

    @Test
    fun `The exit button calls onExit at most once`() = runTest {
        render(stepCount = 3)

        repeat(3) {
            performExitClick()
            waitForIdle()
        }

        assertEquals(1, exitCount)
        assertEquals(0, completeCount)
    }

    @Test
    fun `Repeated Next taps during a transition do not skip steps`() = runTest {
        render(stepCount = 3)
        mainClock.autoAdvance = false

        repeat(3) { performNextClick() }
        mainClock.autoAdvance = true
        waitForIdle()

        assertStepIsDisplayed(2, 3)
        onNextButton().assertIsDisplayed()
    }

    @Test
    fun `Repeated Back taps during a transition do not skip steps`() = runTest {
        render(stepCount = 3)
        repeat(2) {
            performNextClick()
            waitForIdle()
        }
        mainClock.autoAdvance = false

        repeat(3) { performBackClick() }
        mainClock.autoAdvance = true
        waitForIdle()

        assertStepIsDisplayed(2, 3)
    }

    @Test
    fun `Controls do not change while a swipe is held past halfway`() = runTest {
        render(stepCount = 3)

        performHeldSwipePastHalfway()
        waitForIdle()

        assertBackButtonIsHidden()
        onNextButton().assertIsDisplayed()

        performReleaseSwipe()
        waitForIdle()
    }

    @Test
    fun `The final button is ignored while leaving the last step`() = runTest {
        render(stepCount = 2)
        performNextClick()
        waitForIdle()
        mainClock.autoAdvance = false

        performBackClick()
        mainClock.advanceTimeByFrame()
        performFinalClick()
        mainClock.autoAdvance = true
        waitForIdle()

        assertEquals(0, completeCount)
        assertStepIsDisplayed(1, 2)
    }

    @Test
    fun `Controls only update once the new step settles`() = runTest {
        render(stepCount = 3)
        mainClock.autoAdvance = false

        performNextClick()
        mainClock.advanceTimeByFrame()
        assertBackButtonIsHidden()

        mainClock.autoAdvance = true
        waitForIdle()
        onBackButton().assertIsDisplayed()
    }

    @Test
    fun `A cancelled swipe keeps the current step and controls`() = runTest {
        render(stepCount = 3)

        performCancelledSwipe()
        waitForIdle()

        assertStepIsDisplayed(1, 3)
        onNextButton().assertIsDisplayed()
        assertBackButtonIsHidden()
    }

    @Test
    fun `Restores the settled step after recreation`() = runTest {
        val restorationTester = StateRestorationTester(this)
        restorationTester.setContent { Content(stepCount = 3) }
        performNextClick()
        waitForIdle()

        restorationTester.emulateSavedInstanceStateRestore()

        assertStepIsDisplayed(2, 3)
        onBackButton().assertIsDisplayed()
    }

    private fun runTest(block: WalkthroughRule.() -> Unit) = composeTestRule.block()
}
