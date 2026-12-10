package uk.gov.onelogin.sharing.holder.awaitingresolution

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.zacsweers.metrox.viewmodel.metroViewModel
import uk.gov.android.ui.componentsv2.button.ButtonTypeV2
import uk.gov.android.ui.componentsv2.button.GdsButton
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.putScreenState
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.rememberMetricsStateHolder
import uk.gov.onelogin.sharing.holder.R
import uk.gov.onelogin.sharing.holder.rememberHolderExit
import uk.gov.onelogin.sharing.holder.success.HolderSuccessViewModel

@Composable
internal fun AwaitingVerifierResolutionScreen(
    onExitJourney: () -> Unit,
    viewModel: HolderSuccessViewModel = metroViewModel()
) {
    val requestExit = rememberHolderExit {
        viewModel.dismiss()
        onExitJourney()
    }

    val metrics = rememberMetricsStateHolder()
    LaunchedEffect(Unit) {
        metrics.putScreenState("AwaitingVerifierResolutionScreen")
    }

    AwaitingVerifierResolutionContent(onExit = requestExit)
}

@Composable
internal fun AwaitingVerifierResolutionContent(onExit: () -> Unit = {}) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.holder_awaiting_resolution_title),
            style = MaterialTheme.typography.headlineSmall
        )
        GdsButton(
            text = stringResource(R.string.go_back_to_documents),
            buttonType = ButtonTypeV2.Primary(),
            onClick = onExit,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
@Preview(showBackground = true)
internal fun AwaitingVerifierResolutionScreenPreview() {
    AwaitingVerifierResolutionContent()
}
