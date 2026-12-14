package uk.gov.onelogin.sharing.core.presentation.walkthrough

import android.content.Context
import android.content.res.Resources
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import uk.gov.android.ui.componentsv2.button.GdsIconButtonDefaults
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.onelogin.sharing.core.R

private const val LONG_CONTENT_LINES = 60
private const val CANCELLED_SWIPE_FRACTION = 0.1f
private const val SLOW_SWIPE_MILLIS = 1_000L
private const val HELD_SWIPE_FRACTION = 0.7f
private const val HELD_SWIPE_STEPS = 10

/**
 * Renders [Walkthrough] with placeholder steps and exposes its controls, callback counts and
 * navigation gestures.
 */
class WalkthroughRule(
    composeTestRule: ComposeContentTestRule = createComposeRule(),
    private val resources: Resources =
        ApplicationProvider.getApplicationContext<Context>().resources
) : ComposeContentTestRule by composeTestRule {
    val next: String = resources.getString(R.string.walkthrough_next)
    val done: String = resources.getString(R.string.walkthrough_done)
    val close: String = resources.getString(R.string.walkthrough_close)

    var completeCount: Int = 0
        private set
    var exitCount: Int = 0
        private set
    var hostBackCount: Int = 0
        private set

    private var back: String = ""
    private var backDispatcherOwner: OnBackPressedDispatcherOwner? = null

    fun render(
        stepCount: Int,
        longContent: Boolean = false,
        finalButtonTitle: String? = null,
        exitButtonTitle: String? = null
    ) = setContent {
        Content(
            stepCount = stepCount,
            longContent = longContent,
            finalButtonTitle = finalButtonTitle,
            exitButtonTitle = exitButtonTitle
        )
    }

    /**
     * Includes a host Back handler registered before [Walkthrough], which only runs if the
     * walkthrough lets system Back through.
     */
    @Composable
    fun Content(
        stepCount: Int,
        modifier: Modifier = Modifier,
        longContent: Boolean = false,
        finalButtonTitle: String? = null,
        exitButtonTitle: String? = null
    ) {
        backDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
        back = GdsIconButtonDefaults.defaultBackContent().contentDescription
        BackHandler { hostBackCount++ }

        val steps = List(stepCount) { index ->
            WalkthroughStep {
                Column {
                    Text(body(index + 1))
                    if (longContent) repeat(LONG_CONTENT_LINES) { Text(longLine(it)) }
                }
            }
        }

        GdsTheme {
            if (finalButtonTitle != null && exitButtonTitle != null) {
                Walkthrough(
                    steps = steps,
                    onComplete = { completeCount++ },
                    onExit = { exitCount++ },
                    modifier = modifier,
                    finalButtonTitle = finalButtonTitle,
                    exitButtonTitle = exitButtonTitle
                )
            } else {
                Walkthrough(
                    steps = steps,
                    onComplete = { completeCount++ },
                    onExit = { exitCount++ },
                    modifier = modifier
                )
            }
        }
    }

    fun onIndicator(position: Int, total: Int): SemanticsNodeInteraction = onNodeWithText(
        resources.getString(R.string.walkthrough_step_indicator, position, total)
    )

    fun onBody(position: Int): SemanticsNodeInteraction = onNodeWithText(body(position))

    fun onLastLongLine(): SemanticsNodeInteraction =
        onNodeWithText(longLine(LONG_CONTENT_LINES - 1))

    fun onBackButton(): SemanticsNodeInteraction = onNodeWithContentDescription(back)

    fun onNextButton(): SemanticsNodeInteraction = onNodeWithText(next)

    fun onFinalButton(title: String = done): SemanticsNodeInteraction = onNodeWithText(title)

    fun onExitButton(title: String = close): SemanticsNodeInteraction = onNodeWithText(title)

    fun assertStepIsDisplayed(position: Int, total: Int) =
        onIndicator(position, total).assertIsDisplayed()

    fun assertBackButtonIsHidden() = onAllNodesWithContentDescription(back).assertNoneDisplayed()

    fun assertTextIsHidden(text: String) = onAllNodesWithText(text).assertNoneDisplayed()

    fun performNextClick() = onNextButton().performClick()

    fun performBackClick() = onBackButton().performClick()

    fun performFinalClick(title: String = done) = onFinalButton(title).performClick()

    fun performExitClick(title: String = close) = onExitButton(title).performClick()

    fun performScrollToEndOfLongContent() = onLastLongLine().performScrollTo()

    fun performSystemBack() {
        runOnUiThread { backDispatcherOwner?.onBackPressedDispatcher?.onBackPressed() }
        waitForIdle()
    }

    fun performSwipeToNextStep() = onRoot().performTouchInput { swipeLeft() }

    fun performSwipeToPreviousStep() = onRoot().performTouchInput { swipeRight() }

    fun performCancelledSwipe() = onRoot().performTouchInput {
        swipe(
            start = center,
            end = center - Offset(width * CANCELLED_SWIPE_FRACTION, 0f),
            durationMillis = SLOW_SWIPE_MILLIS
        )
    }

    fun performHeldSwipePastHalfway() = onRoot().performTouchInput {
        down(center)
        repeat(HELD_SWIPE_STEPS) {
            moveBy(Offset(-width * HELD_SWIPE_FRACTION / HELD_SWIPE_STEPS, 0f))
        }
    }

    fun performReleaseSwipe() = onRoot().performTouchInput { up() }

    private fun SemanticsNodeInteractionCollection.assertNoneDisplayed() =
        repeat(fetchSemanticsNodes().size) { get(it).assertIsNotDisplayed() }

    private fun body(position: Int) = "Step body $position"

    private fun longLine(index: Int) = "Long line $index"
}
