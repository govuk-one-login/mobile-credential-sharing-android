package uk.gov.onelogin.sharing.holder.navigation

import uk.gov.onelogin.sharing.holder.SharingViewModel

/**
 * Navigation actions for the share credential journey.
 *
 * [SharingViewModel] depends on this interface rather than a `NavController`, so it can drive
 * navigation without knowing about Compose navigation. The Compose tree supplies the
 * implementation (see [NavControllerSharingNavigation]) once a `NavController` exists.
 */
interface SharingNavigation {
    fun navigateToLoading()

    fun navigateToPrerequisites()

    fun navigateToConsent()

    fun navigateToBleDenied()

    fun navigateToTurnOnBluetooth()

    fun navigateToBluetoothPermissionDenied()

    fun navigateToBluetoothConnectionError()

    fun navigateToBleRestricted()

    fun navigateToGenericError()

    fun navigateToUserCancellation()

    fun navigateToUnfulfillableError()

    fun navigateToSuccess()

    fun navigateToAwaitingResolution()

    fun navigateToQrCode()

    fun navigateToGetReadyToShare()
}
