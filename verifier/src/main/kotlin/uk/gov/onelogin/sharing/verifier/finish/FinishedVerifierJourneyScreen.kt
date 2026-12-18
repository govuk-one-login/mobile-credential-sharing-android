package uk.gov.onelogin.sharing.verifier.finish

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import dev.zacsweers.metrox.viewmodel.metroViewModel
import java.io.ByteArrayOutputStream
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.launch
import uk.gov.android.ui.theme.m3.GdsLocalColorScheme
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.android.ui.theme.m3.toMappedColors
import uk.gov.android.ui.theme.spacingDouble
import uk.gov.android.ui.theme.spacingQuadruple
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.putScreenState
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.rememberMetricsStateHolder
import uk.gov.onelogin.sharing.core.presentation.theme.Borders
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.DeviceResponse
import uk.gov.onelogin.sharing.verifier.R

@Composable
internal fun FinishedVerifierJourneyScreen(
    response: DeviceResponse,
    modifier: Modifier = Modifier,
    transferDuration: Duration? = null,
    scrollState: ScrollState = rememberScrollState(),
    viewModel: FinishedVerifierJourneyViewModel = metroViewModel(),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(spacingDouble),
    onExitJourney: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val metrics = rememberMetricsStateHolder()
    LaunchedEffect(Unit) {
        metrics.putScreenState("FinishedVerifierJourneyScreen")
    }

    val exitJourney: () -> Unit = {
        scope.launch {
            viewModel.reset()
            onExitJourney()
        }
    }

    BackHandler(enabled = true, onBack = exitJourney)

    FinishedVerifierJourneyContent(
        documents = response.documents.orEmpty().map { it.toDisplayedDocument() },
        transferDuration = transferDuration,
        modifier = modifier,
        scrollState = scrollState,
        verticalArrangement = verticalArrangement,
        onExitJourney = exitJourney
    )
}

@Composable
private fun FinishedVerifierJourneyContent(
    documents: List<DisplayedDocument>,
    modifier: Modifier = Modifier,
    transferDuration: Duration? = null,
    scrollState: ScrollState = rememberScrollState(),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(spacingDouble),
    onExitJourney: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .padding(top = spacingQuadruple)
            .verticalScroll(scrollState),
        verticalArrangement = verticalArrangement
    ) {
        Text(
            stringResource(R.string.verifier_finished_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics {
                heading()
            }
        )

        documents.forEach { document ->
            DocumentCard(document)
        }

        Button(
            onClick = onExitJourney,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Exit journey")
        }

        transferDuration?.let { DebugInfo(it) }
    }
}

/** Debug-only information, shown at the bottom of the screen. */
@Composable
private fun DebugInfo(transferDuration: Duration, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.verifier_debug_info_heading),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        AttributeRow(
            label = stringResource(R.string.verifier_data_transfer_label),
            value = stringResource(
                R.string.verifier_data_transfer_value,
                transferDuration.inWholeMilliseconds
            )
        )
    }
}

@Composable
private fun DocumentCard(document: DisplayedDocument, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CARD_CORNER_RADIUS),
        colors = CardDefaults.cardColors(
            containerColor = GdsLocalColorScheme.current.cardBackground
        ),
        border = BorderStroke(CARD_BORDER_WIDTH, Borders.sharingCard.toMappedColors())
    ) {
        Column(
            modifier = Modifier.padding(spacingDouble),
            verticalArrangement = Arrangement.spacedBy(spacingDouble)
        ) {
            AttributeRow(
                label = stringResource(R.string.verifier_document_type_label),
                value = document.docType,
                modifier = Modifier.semantics {
                    heading()
                }
            )
            document.attributes.forEach { (namespace, attributes) ->
                AttributeRow(
                    label = stringResource(R.string.verifier_namespace_label),
                    value = namespace
                )
                attributes.forEachIndexed { index, attribute ->
                    if (index > 0) HorizontalDivider()
                    val label = attributeLabel(namespace, attribute.elementIdentifier)
                    when (val value = attribute.value) {
                        is DisplayedValue.Text -> AttributeRow(label, value.text)
                        is DisplayedValue.Image -> PortraitImage(label, value)
                    }
                }
            }
        }
    }
}

/** A bold label followed by its value on the same line, e.g. "**Last name:** Doe". */
@Composable
internal fun AttributeRow(label: String, value: String, modifier: Modifier = Modifier) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$label:") }
            append(" $value")
        },
        style = MaterialTheme.typography.bodyLarge,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
@Preview(showBackground = true)
internal fun FinishedVerifierJourneyContentPreview() {
    val namespace = "org.iso.18013.5.1"
    GdsTheme {
        FinishedVerifierJourneyContent(
            documents = listOf(
                DisplayedDocument(
                    docType = "org.iso.18013.5.1.mDL",
                    attributes = mapOf(
                        namespace to listOf(
                            DisplayedAttribute("portrait", DisplayedValue.Image(previewPng())),
                            DisplayedAttribute("given_name", DisplayedValue.Text("Jane")),
                            DisplayedAttribute("family_name", DisplayedValue.Text("Doe")),
                            DisplayedAttribute("birth_date", DisplayedValue.Text("1990-01-31")),
                            DisplayedAttribute("age_over_21", DisplayedValue.Text("true")),
                            DisplayedAttribute("custom_attribute", DisplayedValue.Text("value"))
                        )
                    )
                )
            ),
            transferDuration = PREVIEW_TRANSFER_DURATION,
            modifier = Modifier.padding(spacingDouble)
        )
    }
}

private val CARD_CORNER_RADIUS = 16.dp
private val CARD_BORDER_WIDTH = 1.dp
private const val PREVIEW_PORTRAIT_SIZE = 64
private const val PNG_QUALITY = 100
private val PREVIEW_TRANSFER_DURATION = 1234.milliseconds

private fun previewPng(): ByteArray {
    val bitmap = createBitmap(PREVIEW_PORTRAIT_SIZE, PREVIEW_PORTRAIT_SIZE)
    bitmap.eraseColor(Color.LTGRAY)
    return ByteArrayOutputStream().also {
        bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it)
    }.toByteArray()
}
