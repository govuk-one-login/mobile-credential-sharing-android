package uk.gov.onelogin.sharing.holder.qrcode

import android.app.Activity
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class ScreenCaptureEffectTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val activity = mockk<Activity>(relaxed = true)
    private val callback = slot<Activity.ScreenCaptureCallback>()
    private var captureCount = 0

    @Before
    fun setUp() {
        every {
            activity.registerScreenCaptureCallback(any(), capture(callback))
        } just Runs
    }

    @Test
    fun `Registers a callback that notifies on every screen capture`() {
        composeTestRule.run {
            setContent { Render() }
            waitForIdle()

            callback.captured.onScreenCaptured()
            callback.captured.onScreenCaptured()
        }

        verify(exactly = 1) { activity.registerScreenCaptureCallback(any(), any()) }
        assertThat(captureCount, equalTo(2))
    }

    @Test
    fun `Unregisters the same callback when leaving the composition`() {
        var showEffect by mutableStateOf(true)

        composeTestRule.run {
            setContent { if (showEffect) Render() }
            waitForIdle()

            showEffect = false
            waitForIdle()
        }

        verify(exactly = 1) { activity.unregisterScreenCaptureCallback(callback.captured) }
    }

    @Test
    fun `Does nothing when there is no activity`() {
        composeTestRule.run {
            setContent {
                CompositionLocalProvider(LocalActivity provides null) {
                    ScreenCaptureEffect { captureCount++ }
                }
            }
            waitForIdle()
        }

        verify(exactly = 0) { activity.registerScreenCaptureCallback(any(), any()) }
    }

    @Composable
    private fun Render() {
        CompositionLocalProvider(LocalActivity provides activity) {
            ScreenCaptureEffect { captureCount++ }
        }
    }
}
