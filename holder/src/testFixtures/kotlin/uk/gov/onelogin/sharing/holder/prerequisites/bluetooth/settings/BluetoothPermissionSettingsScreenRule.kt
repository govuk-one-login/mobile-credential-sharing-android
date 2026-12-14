package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import android.content.Context
import android.content.res.Resources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import uk.gov.android.ui.componentsv2.matchers.SemanticsMatchers.hasRole
import uk.gov.android.ui.theme.minimumTouchTarget
import uk.gov.onelogin.sharing.holder.R

class BluetoothPermissionSettingsScreenRule(
    private val composeTestRule: ComposeContentTestRule = createComposeRule(),
    private val resources: Resources =
        ApplicationProvider.getApplicationContext<Context>().resources
) : ComposeContentTestRule by composeTestRule {

    private val title = text(R.string.holder_bluetooth_permission_settings_title) and isHeading()
    private val firstParagraph = text(R.string.holder_bluetooth_permission_settings_body_1)
    private val listTitle = text(R.string.holder_bluetooth_permission_settings_list_title)
    private val listSteps = listOf(
        R.string.holder_bluetooth_permission_settings_step_1,
        R.string.holder_bluetooth_permission_settings_step_2,
        R.string.holder_bluetooth_permission_settings_step_3
    ).map(::text)
    private val secondParagraph = text(R.string.holder_bluetooth_permission_settings_body_2)

    /**
     * ErrorScreen builds its buttons twice: once off-screen to measure their height, and once
     * where they're shown. The off-screen copies still exist in the semantic tree - Ignore them
     * and only match placed nodes.
     */
    private val isPlaced = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

    private val goToSettingsButton =
        hasText(
            resources.getString(
                R.string.holder_bluetooth_permission_settings_go_to_settings_button
            ),
            substring = true
        ) and hasRole(Role.Button) and isPlaced
    private val cancelButton =
        text(R.string.holder_bluetooth_permission_settings_cancel_button) and
            hasRole(Role.Button) and isPlaced

    // node finders

    fun onGoToSettingsButton() = onAllNodes(goToSettingsButton).onFirst()
    fun onCancelButton() = onAllNodes(cancelButton).onFirst()

    // assertions

    fun assertTitleIsDisplayed() = onNode(title).assertIsDisplayed()
    fun assertTitleDoesNotExist() = onNode(title).assertDoesNotExist()

    fun assertBodyIsDisplayed() {
        assertIsDisplayed(firstParagraph)
        assertIsDisplayed(listTitle)
        listSteps.forEach(::assertIsDisplayed)
        assertIsDisplayed(secondParagraph)
    }

    fun assertButtonsAreDisplayed() {
        listOf(goToSettingsButton, cancelButton).forEach {
            assertIsDisplayed(it)
                .assertHasClickAction()
                .assertWidthIsAtLeast(minimumTouchTarget)
                .assertHeightIsAtLeast(minimumTouchTarget)
        }
    }

    fun performGoToSettingsClick() =
        scrollTo(goToSettingsButton).onGoToSettingsButton().performClick()

    fun performCancelClick() = scrollTo(cancelButton).onCancelButton().performClick()

    // helpers

    private fun text(id: Int): SemanticsMatcher = hasText(resources.getString(id))

    private fun scrollTo(matcher: SemanticsMatcher) = apply {
        val isAnchored = onAllNodes(matcher and !hasAnyAncestor(hasScrollToNodeAction()))
            .fetchSemanticsNodes()
            .isNotEmpty()

        if (!isAnchored) {
            onNode(hasScrollToNodeAction())
                .performScrollToNode(matcher)
        }
    }

    private fun assertIsDisplayed(matcher: SemanticsMatcher) =
        scrollTo(matcher).onAllNodes(matcher).onFirst().assertIsDisplayed()
}
