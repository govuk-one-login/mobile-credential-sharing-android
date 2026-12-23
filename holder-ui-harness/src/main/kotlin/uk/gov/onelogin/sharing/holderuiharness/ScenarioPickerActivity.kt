package uk.gov.onelogin.sharing.holderuiharness

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.onelogin.sharing.holderuiharness.scenario.HolderScenarios

/**
 * Lists every scripted scenario so a tester can start one by hand.
 *
 * Selecting a scenario fires the same deep link automation uses, so both paths behave the same.
 */
class ScenarioPickerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            GdsTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .safeDrawingPadding()
                        .semantics { testTagsAsResourceId = true }
                ) {
                    Text(
                        text = stringResource(R.string.picker_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.picker_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyColumn(modifier = Modifier.padding(top = 8.dp)) {
                        items(HolderScenarios.all, key = { it.id }) { scenario ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("scenario_${scenario.id}")
                                    .clickable { startScenario(scenario.id) }
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = scenario.title,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = scenario.description,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    private fun startScenario(id: String) {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("uigov-harness://holder/$id"))
                .setPackage(packageName)
        )
    }
}
