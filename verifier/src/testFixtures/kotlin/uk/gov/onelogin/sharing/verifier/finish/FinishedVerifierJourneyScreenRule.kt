package uk.gov.onelogin.sharing.verifier.finish

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import org.hamcrest.Matcher
import org.hamcrest.Matchers.greaterThan
import uk.gov.onelogin.sharing.verification.format.document.VerifiableDocument

class FinishedVerifierJourneyScreenRule(composeTestRule: ComposeContentTestRule) :
    ComposeContentTestRule by composeTestRule {
    private var hasExitedJourney: Boolean = false
    private var hasExitedJourneyCount = 0

    fun assertHasExitedJourney() = waitUntil { hasExitedJourney }

    fun assertHasExitedJourneyCount(expectedCount: Matcher<in Int> = greaterThan(0)) = waitUntil(
        "Unexpected exit journey call count! Actual: $hasExitedJourneyCount"
    ) { expectedCount.matches(hasExitedJourneyCount) }

    fun assertDataTransferIsDisplayed(milliseconds: Long) =
        assertAttributeIsDisplayed("Data transfer", "$milliseconds ms")

    fun assertDataTransferIsNotDisplayed() =
        onNodeWithText("Data transfer", substring = true).assertDoesNotExist()

    fun assertTitleIsDisplayed() = assertTextIsDisplayed("Document verified")

    fun assertDocTypeIsDisplayed(document: VerifiableDocument) =
        assertAttributeIsDisplayed("Document type", document.docType)

    fun assertNamespaceIsDisplayed(namespace: String) =
        assertAttributeIsDisplayed("Namespace", namespace)

    fun assertAttributeIsDisplayed(label: String, value: String) =
        assertTextIsDisplayed("$label: $value")

    fun assertPortraitIsDisplayed() = onNodeWithContentDescription(PORTRAIT_DESCRIPTION)
        .assertExists()
        .assertIsDisplayed()

    fun assertPortraitIsNotDisplayed() =
        onNodeWithContentDescription(PORTRAIT_DESCRIPTION).assertDoesNotExist()

    fun assertTextIsDisplayed(text: String) = onNodeWithText(text)
        .assertExists()
        .assertIsDisplayed()

    fun performExitJourneyClick() = onNodeWithText("Exit journey", useUnmergedTree = true)
        .onParent()
        .assertExists()
        .assertIsDisplayed()
        .performClick()

    fun updateHasExitedJourney(hasExitedJourney: Boolean = true) {
        this.hasExitedJourney = hasExitedJourney
        this.hasExitedJourneyCount++
    }

    private companion object {
        const val PORTRAIT_DESCRIPTION = "Portrait"
    }
}
