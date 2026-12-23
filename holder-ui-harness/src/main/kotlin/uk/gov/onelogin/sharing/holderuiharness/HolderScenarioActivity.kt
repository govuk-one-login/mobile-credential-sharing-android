package uk.gov.onelogin.sharing.holderuiharness

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.onelogin.sharing.holderuiharness.di.createHarnessAppGraph
import uk.gov.onelogin.sharing.holderuiharness.scenario.HolderScenarios
import uk.gov.onelogin.sharing.holderuiharness.scenario.ScriptedHolderOrchestrator
import uk.gov.onelogin.sharing.sdk.FakeCredentialPresenter
import uk.gov.onelogin.sharing.ui.impl.ShareCredential

/**
 * Runs a single scripted Holder journey using the real Holder UI.
 *
 * Launch with `uigov-harness://holder/<scenarioId>`. Add `?delayMs=<millis>` to change the pause
 * between states in multi-step scenarios.
 */
class HolderScenarioActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val uri = intent.data
        val scenarioId = uri?.lastPathSegment ?: intent.getStringExtra(EXTRA_SCENARIO_ID)
        val scenario = HolderScenarios.find(scenarioId)
        val delayMs = uri?.getQueryParameter(QUERY_DELAY_MS)?.toLongOrNull()
            ?: ScriptedHolderOrchestrator.DEFAULT_STEP_DELAY_MS

        setContent {
            GdsTheme {
                if (scenario == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .safeDrawingPadding()
                    ) {
                        Text(
                            text = stringResource(R.string.unknown_scenario, scenarioId.orEmpty()),
                            modifier = Modifier.testTag("unknownScenario")
                        )
                    }
                } else {
                    val presenter = remember {
                        FakeCredentialPresenter(
                            appGraph = createHarnessAppGraph(applicationContext),
                            orchestrator = ScriptedHolderOrchestrator(scenario, delayMs)
                        )
                    }
                    ShareCredential(
                        component = presenter,
                        // Exposes Compose testTags as Android resource ids so Maestro can use `id:`
                        modifier = Modifier.semantics { testTagsAsResourceId = true }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A new deep link while a scenario is open must switch scenario, not be ignored
        setIntent(intent)
        recreate()
    }

    companion object {
        const val EXTRA_SCENARIO_ID: String = "scenarioId"
        const val QUERY_DELAY_MS: String = "delayMs"
    }
}
