package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import android.content.Context
import android.content.res.Resources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import uk.gov.android.ui.componentsv2.matchers.SemanticsMatchers.hasRole
import uk.gov.android.ui.theme.minimumTouchTarget
import uk.gov.onelogin.sharing.holder.R

class BleConnectionErrorScreenRule(
    private val composeTestRule: ComposeContentTestRule = createComposeRule(),
    private val resources: Resources =
        ApplicationProvider.getApplicationContext<Context>().resources
) : ComposeContentTestRule by composeTestRule {

    private val titleRes = resources.getString(R.string.holder_bluetooth_connection_error_title)

    private val bodyResources = listOf(
        R.string.holder_bluetooth_connection_error_body_1,
        R.string.holder_bluetooth_connection_error_body_2,
        R.string.holder_bluetooth_connection_error_body_3
    ).map { resources.getString(it) }

    private val tryAgainButtonRes =
        resources.getString(R.string.holder_bluetooth_connection_error_primary_button)

    private val cancelButtonRes =
        resources.getString(R.string.holder_bluetooth_connection_error_secondary_button)

    fun onTitle() = onNode(hasText(titleRes) and isHeading())

    fun onBody(index: Int) = onNodeWithText(bodyResources[index])

    fun onTryAgainButton() = onAllNodes(
        hasText(tryAgainButtonRes) and hasRole(Role.Button)
    ).onFirst()

    fun onCancelButton() = onAllNodes(
        hasText(cancelButtonRes) and hasRole(Role.Button)
    ).onFirst()

    fun assertTitleIsDisplayed() = onTitle().assertIsDisplayed()

    fun assertValidUi() {
        assertTitleIsDisplayed()
        bodyResources.indices.forEach { onBody(it).assertIsDisplayed() }
        listOf(onTryAgainButton(), onCancelButton()).forEach {
            it.assertHasClickAction()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(minimumTouchTarget)
                .assertWidthIsAtLeast(minimumTouchTarget)
        }
    }

    fun performTryAgainClick() = onTryAgainButton().performClick()

    fun performCancelClick() = onCancelButton().performClick()
}
