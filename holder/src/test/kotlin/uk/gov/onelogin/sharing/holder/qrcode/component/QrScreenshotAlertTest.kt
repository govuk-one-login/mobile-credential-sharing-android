package uk.gov.onelogin.sharing.holder.qrcode.component

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.onelogin.sharing.holder.R

@RunWith(AndroidJUnit4::class)
class QrScreenshotAlertTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private var okCount = 0
    private var dismissCount = 0

    @Test
    fun `Displays the title, body and OK button`() {
        composeTestRule.run {
            setContent { Render() }
            assertContentsAreDisplayed()
        }
    }

    @Test
    fun `Tapping OK only calls the OK action`() {
        composeTestRule.run {
            setContent { Render() }
            onNodeWithText(resources.getString(R.string.qr_screenshot_alert_ok_button))
                .performClick()
            waitForIdle()
        }

        assertThat(okCount, equalTo(1))
        assertThat(dismissCount, equalTo(0))
    }

    @Test
    fun `Preview follows the same display as the alert`() {
        composeTestRule.run {
            setContent { QrScreenshotAlertPreview() }
            assertContentsAreDisplayed()
        }
    }

    private fun assertContentsAreDisplayed() = composeTestRule.run {
        listOf(
            R.string.qr_screenshot_alert_title,
            R.string.qr_screenshot_alert_body,
            R.string.qr_screenshot_alert_ok_button
        ).forEach { onNodeWithText(resources.getString(it)).assertIsDisplayed() }
    }

    @androidx.compose.runtime.Composable
    private fun Render() {
        GdsTheme {
            QrScreenshotAlert(
                onOk = { okCount++ },
                onDismissRequest = { dismissCount++ }
            )
        }
    }
}
