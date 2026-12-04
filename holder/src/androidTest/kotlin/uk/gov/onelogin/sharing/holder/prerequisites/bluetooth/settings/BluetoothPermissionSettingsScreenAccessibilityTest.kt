package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult
import com.google.android.apps.common.testing.accessibility.framework.checks.RedundantDescriptionCheck
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.onelogin.sharing.core.accessibility.AccessibilityHelper.performAccessibilityCheck
import uk.gov.onelogin.sharing.core.accessibility.AccessibilityViewCheckResultMatchers.hasSourceCheckClass

@RunWith(AndroidJUnit4::class)
class BluetoothPermissionSettingsScreenAccessibilityTest {

    @get:Rule
    val accessibilityRule = createAndroidComposeRule<ComponentActivity>()

    /**
     * Steps 1 and 2 tell the user what to "tap" in settings. The numbered list exposes each step
     * as a content description, so RedundantDescriptionCheck reads "tap" as the step's own action,
     * even though the steps aren't clickable.
     */
    private val validator = AccessibilityValidator().apply {
        setThrowExceptionFor(AccessibilityCheckResult.AccessibilityCheckResultType.WARNING)
        setSuppressingResultMatcher(hasSourceCheckClass(RedundantDescriptionCheck::class))
    }

    @Test
    fun passesAccessibilityChecks() {
        accessibilityRule.performAccessibilityCheck(validator) { Render() }
    }

    @Composable
    private fun Render() {
        GdsTheme { BluetoothPermissionSettingsContent(modifier = Modifier.fillMaxSize()) }
    }
}
