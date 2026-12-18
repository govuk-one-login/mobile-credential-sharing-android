package uk.gov.onelogin.sharing.verifier.finish

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.google.testing.junit.testparameterinjector.KotlinTestParameters.namedTestValues
import com.google.testing.junit.testparameterinjector.TestParameter
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.test.runTest
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.MatcherAssert.assertThat
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestParameterInjector
import uk.gov.onelogin.sharing.core.MainDispatcherRule
import uk.gov.onelogin.sharing.models.mdoc.cbor.CborMapper
import uk.gov.onelogin.sharing.models.mdoc.cbor.serializers.EmbeddedCbor
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.DeviceResponse
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.DeviceResponseStub
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.SharingIssuerSigned
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator

@RunWith(RobolectricTestParameterInjector::class)
class FinishedVerifierJourneyScreenTest {

    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = FinishedVerifierJourneyScreenRule(createComposeRule())

    private var response: DeviceResponse = DeviceResponseStub.successWithDocuments

    private var transferDuration: Duration? = null

    private val orchestrator by lazy {
        FakeOrchestrator()
    }

    private val viewModel by lazy {
        FinishedVerifierJourneyViewModel(
            orchestrator = orchestrator
        )
    }

    @Test
    fun `Exits the journey`(
        @TestParameter action: (
            OnBackPressedDispatcherOwner?,
            FinishedVerifierJourneyScreenRule
        ) -> Unit = namedTestValues(
            "Exit journey button" to { _, rule -> rule.performExitJourneyClick() },
            "Back press" to { dispatcher, _ ->
                dispatcher?.onBackPressedDispatcher?.onBackPressed()
            }
        )
    ) = runTest(dispatcherRule.testDispatcher) {
        composeTestRule.run {
            var backPressedDispatcher: OnBackPressedDispatcherOwner? = null
            setContent {
                backPressedDispatcher = LocalOnBackPressedDispatcherOwner.current
                Render()
            }

            action(backPressedDispatcher, composeTestRule)

            assertHasExitedJourney()
            assertHasExitedJourneyCount(equalTo(1))
            assertThat(
                orchestrator.resetCount,
                equalTo(1)
            )
        }
    }

    @Test
    fun `Displays the data transfer duration as debug info`() =
        runTest(dispatcherRule.testDispatcher) {
            transferDuration = 1234.milliseconds

            composeTestRule.run {
                setContent {
                    Render()
                }

                assertDataTransferIsDisplayed(1234)
            }
        }

    @Test
    fun `Does not display debug info when the data transfer was not measured`() =
        runTest(dispatcherRule.testDispatcher) {
            composeTestRule.run {
                setContent {
                    Render()
                }

                assertDataTransferIsNotDisplayed()
            }
        }

    @Test
    fun `Displays the title`() = runTest(dispatcherRule.testDispatcher) {
        composeTestRule.run {
            setContent {
                Render()
            }

            assertTitleIsDisplayed()
        }
    }

    @Test
    fun `Outputs the Document attributes to the User`() = runTest(dispatcherRule.testDispatcher) {
        response = DeviceResponse(
            documents = listOf(
                DeviceResponseStub.document.copy(
                    issuerSigned = SharingIssuerSigned(
                        nameSpaces = mapOf(
                            NAMESPACE to listOf(
                                encodeItem(1, "given_name", "Jane"),
                                encodeItem(2, "age_over_21", true),
                                encodeItem(3, "portrait", byteArrayOf(1, 2, 3))
                            )
                        ),
                        issuerAuth = byteArrayOf(0x02)
                    )
                )
            )
        )

        composeTestRule.run {
            setContent {
                Render()
            }

            assertDocTypeIsDisplayed(response.documents!![0])
            assertNamespaceIsDisplayed(NAMESPACE)
            assertAttributeIsDisplayed("First name(s)", "Jane")
            assertAttributeIsDisplayed("Over 21", "true")
            assertAttributeIsDisplayed("Photo", "<3 bytes>")
        }
    }

    @Test
    fun `Falls back to the raw identifier for an unknown attribute`() =
        runTest(dispatcherRule.testDispatcher) {
            response = DeviceResponse(
                documents = listOf(
                    DeviceResponseStub.document.copy(
                        issuerSigned = SharingIssuerSigned(
                            nameSpaces = mapOf(
                                NAMESPACE to listOf(encodeItem(1, "custom_attribute", "value"))
                            ),
                            issuerAuth = byteArrayOf(0x02)
                        )
                    )
                )
            )

            composeTestRule.run {
                setContent {
                    Render()
                }

                assertAttributeIsDisplayed("custom_attribute", "value")
            }
        }

    @Test
    fun `Displays a valid portrait as an image`() = runTest(dispatcherRule.testDispatcher) {
        response = responseWithPortrait(PortraitFixtures.PNG)

        composeTestRule.run {
            setContent {
                Render()
            }

            assertPortraitIsDisplayed()
            onNodeWithText("<${PortraitFixtures.PNG.size} bytes>").assertDoesNotExist()
        }
    }

    @Test
    fun `Falls back to text for a portrait that cannot be decoded`() =
        runTest(dispatcherRule.testDispatcher) {
            response = responseWithPortrait(PortraitFixtures.CORRUPT_PNG)

            composeTestRule.run {
                setContent {
                    Render()
                }

                assertPortraitIsNotDisplayed()
                assertAttributeIsDisplayed(
                    "Photo",
                    "<${PortraitFixtures.CORRUPT_PNG.size} bytes>"
                )
            }
        }

    @Test
    fun `Does not display a portrait when none is shared`() =
        runTest(dispatcherRule.testDispatcher) {
            composeTestRule.run {
                setContent {
                    Render()
                }

                assertPortraitIsNotDisplayed()
            }
        }

    @Test
    fun `Skips attributes that cannot be decoded`() = runTest(dispatcherRule.testDispatcher) {
        composeTestRule.run {
            setContent {
                Render()
            }

            assertDocTypeIsDisplayed(response.documents!![0])
            assertNamespaceIsDisplayed(NAMESPACE)
        }
    }

    private fun responseWithPortrait(portrait: ByteArray) = DeviceResponse(
        documents = listOf(
            DeviceResponseStub.document.copy(
                issuerSigned = SharingIssuerSigned(
                    nameSpaces = mapOf(NAMESPACE to listOf(encodeItem(1, "portrait", portrait))),
                    issuerAuth = byteArrayOf(0x02)
                )
            )
        )
    )

    private fun encodeItem(digestId: Int, elementIdentifier: String, elementValue: Any): ByteArray {
        val item = CborMapper.default.writeValueAsBytes(
            mapOf(
                "digestID" to digestId,
                "random" to byteArrayOf(0),
                "elementIdentifier" to elementIdentifier,
                "elementValue" to elementValue
            )
        )
        return CborMapper.default.writeValueAsBytes(EmbeddedCbor(item))
    }

    @Composable
    private fun Render() {
        FinishedVerifierJourneyScreen(
            response = response,
            transferDuration = transferDuration,
            viewModel = viewModel,
            onExitJourney = { composeTestRule.updateHasExitedJourney() }
        )
    }

    private companion object {
        const val NAMESPACE = "org.iso.18013.5.1"
    }
}
