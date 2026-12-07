package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import android.content.Context
import android.content.res.Resources
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import uk.gov.onelogin.sharing.holder.R
import uk.gov.onelogin.sharing.holder.error.ErrorScreenTemplateRule

class BleOffHolderErrorScreenRule(
    composeTestRule: ComposeContentTestRule = createComposeRule(),
    private val resources: Resources = ApplicationProvider
        .getApplicationContext<Context>()
        .resources
) : ComposeContentTestRule by composeTestRule {

    fun assertValidUi(useUnmergedTree: Boolean = false) {
        assertTitle(useUnmergedTree)
        assertValidBody1(useUnmergedTree)
        assertValidBody2(useUnmergedTree)
        assertValidBody3(useUnmergedTree)
    }

    fun performContinue(useUnmergedTree: Boolean = false) = onContinueButton(useUnmergedTree)
        .performClick()

    fun performBack(useUnmergedTree: Boolean = false) = onBackButton(useUnmergedTree)
        .performClick()

    private fun assertTitle(useUnmergedTree: Boolean = false) = onTitle(useUnmergedTree)
        .assertExists()

    private fun assertValidBody1(useUnmergedTree: Boolean = false) = onBody1(useUnmergedTree)
        .assertExists()

    private fun assertValidBody2(useUnmergedTree: Boolean = false) = onBody2(useUnmergedTree)
        .assertExists()

    private fun assertValidBody3(useUnmergedTree: Boolean = false) = onBody3(useUnmergedTree)
        .assertExists()

    private fun onBody1(useUnmergedTree: Boolean = false) = onNodeWithText(
        resources.getString(R.string.holder_device_ble_off_body_1),
        useUnmergedTree = useUnmergedTree
    )

    private fun onBody2(useUnmergedTree: Boolean = false) = onNodeWithText(
        resources.getString(R.string.holder_device_ble_off_body_2),
        useUnmergedTree = useUnmergedTree
    )

    private fun onBody3(useUnmergedTree: Boolean = false) = onNodeWithText(
        resources.getString(R.string.holder_device_ble_off_body_3),
        useUnmergedTree = useUnmergedTree
    )

    private fun onTitle(useUnmergedTree: Boolean) = onNodeWithText(
        resources.getString(R.string.holder_device_ble_off_title),
        useUnmergedTree = useUnmergedTree
    )

    private fun onContinueButton(useUnmergedTree: Boolean = false) = onAllNodesWithText(
        resources.getString(R.string.holder_device_ble_off_continue_button),
        useUnmergedTree = useUnmergedTree
    ).onFirst()

    fun onBackButton(useUnmergedTree: Boolean = false) = onAllNodesWithText(
        resources.getString(R.string.holder_device_ble_off_cancel_button),
        useUnmergedTree = useUnmergedTree
    ).onFirst()
}
