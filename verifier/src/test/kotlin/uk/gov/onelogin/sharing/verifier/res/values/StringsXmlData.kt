package uk.gov.onelogin.sharing.verifier.res.values

import androidx.annotation.StringRes
import uk.gov.onelogin.sharing.core.R as CoreR
import uk.gov.onelogin.sharing.verifier.R

/**
 * Test data used with [StringsXmlTest] for resource IDs that explicitly state a value.
 *
 * Ensures that tests would fail when strings update without updating this test data.
 */
enum class StringsXmlData(val expected: String, @param:StringRes val resourceId: Int) {
    CAMERA_PERMISSION_IS_PERMANENTLY_DENIED(
        expected = "The camera permission is permanently denied.",
        resourceId = R.string.camera_permission_is_permanently_denied
    ),
    CANNOT_USE_THE_SCANNED_QR(
        expected = "Cannot use the scanned QR code",
        resourceId = R.string.cannot_use_the_scanned_qr
    ),
    GENERIC_ERROR(
        expected = "Generic error",
        resourceId = CoreR.string.generic_error
    ),
    DID_NOT_SCAN_DIGITAL_CREDENTIAL_QR(
        expected = "The scanned QR code didn’t contain a digital credential. " +
            "Please check the correct QR code to scan, then try again.",
        resourceId = R.string.did_not_scan_digital_credential_qr
    ),
    ENABLE_CAMERA_PERMISSION_TO_CONTINUE(
        expected = "Please enable the camera permission to continue.",
        resourceId = CoreR.string.enable_camera_permission_to_continue
    ),
    BLUETOOTH_CONNECTION_FAILED(
        expected = "Bluetooth connection failed",
        resourceId = CoreR.string.bluetooth_connection_failed
    ),
    OPEN_APP_PERMISSIONS(
        expected = "Open app permissions",
        resourceId = R.string.open_app_permissions
    ),
    VERIFIER_PORTRAIT_CONTENT_DESCRIPTION(
        expected = "Portrait",
        resourceId = R.string.verifier_portrait_content_description
    ),
    VERIFIER_FINISHED_TITLE(
        expected = "Document verified",
        resourceId = R.string.verifier_finished_title
    ),
    VERIFIER_DEBUG_INFO_HEADING(
        expected = "Debug info",
        resourceId = R.string.verifier_debug_info_heading
    ),
    VERIFIER_DATA_TRANSFER_LABEL(
        expected = "Data transfer",
        resourceId = R.string.verifier_data_transfer_label
    ),
    TRY_AGAIN(
        expected = "Try again",
        resourceId = CoreR.string.try_again
    )
}
