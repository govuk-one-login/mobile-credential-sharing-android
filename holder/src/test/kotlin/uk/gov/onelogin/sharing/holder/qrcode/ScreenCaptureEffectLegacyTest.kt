package uk.gov.onelogin.sharing.holder.qrcode

import android.app.Activity
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.mockk
import io.mockk.verify
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.TIRAMISU])
class ScreenCaptureEffectLegacyTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val activity = mockk<Activity>(relaxed = true)
    private var captureCount = 0

    @Test
    fun `Does not try to register before Android 14`() {
        composeTestRule.run {
            setContent {
                CompositionLocalProvider(LocalActivity provides activity) {
                    ScreenCaptureEffect { captureCount++ }
                }
            }
            waitForIdle()
        }

        verify(exactly = 0) { activity.mainExecutor }
        assertThat(captureCount, equalTo(0))
    }
}
