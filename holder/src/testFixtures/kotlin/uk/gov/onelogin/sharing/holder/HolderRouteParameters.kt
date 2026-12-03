package uk.gov.onelogin.sharing.holder

import androidx.navigation.testing.TestNavHostController
import androidx.navigation.toRoute
import com.google.testing.junit.testparameterinjector.TestParameters
import com.google.testing.junit.testparameterinjector.TestParametersValuesProvider
import org.hamcrest.CoreMatchers.instanceOf
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BtConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenRoute
import uk.gov.onelogin.sharing.holder.consent.HolderConsentRoute
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorRoute
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareRoute
import uk.gov.onelogin.sharing.holder.prerequisites.HolderPrerequisitesRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.denied.DeviceBleDeniedRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsRoute
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeRoute

class HolderRouteParameters : TestParametersValuesProvider() {
    private val inputs = listOf<Triple<String, Any, TestNavHostController.() -> Boolean>>(
        Triple(
            "Holder prerequisites route",
            HolderPrerequisitesRoute
        ) {
            instanceOf<HolderPrerequisitesRoute>(
                HolderPrerequisitesRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<HolderPrerequisitesRoute>()
            )
        },
        Triple(
            "Holder unrecoverable error",
            GenericHolderErrorRoute
        ) {
            instanceOf<GenericHolderErrorRoute>(
                GenericHolderErrorRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<GenericHolderErrorRoute>()
            )
        },
        Triple(
            "Retry holder prerequisites",
            GetReadyToShareRoute
        ) {
            instanceOf<GetReadyToShareRoute>(
                GetReadyToShareRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<GetReadyToShareRoute>()
            )
        },
        Triple(
            "Holder device Bluetooth enable denied",
            DeviceBleDeniedRoute
        ) {
            instanceOf<DeviceBleDeniedRoute>(
                DeviceBleDeniedRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<DeviceBleDeniedRoute>()
            )
        },
        Triple(
            "Holder Bluetooth permission settings",
            BluetoothPermissionSettingsRoute
        ) {
            instanceOf<BluetoothPermissionSettingsRoute>(
                BluetoothPermissionSettingsRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<BluetoothPermissionSettingsRoute>()
            )
        },
        Triple(
            "Holder present QR route",
            QrCodeRoute
        ) {
            instanceOf<QrCodeRoute>(
                QrCodeRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<QrCodeRoute>()
            )
        },
        Triple(
            "Holder consent confirmation",
            HolderConsentRoute
        ) {
            instanceOf<HolderConsentRoute>(
                HolderConsentRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<HolderConsentRoute>()
            )
        },
        Triple(
            "Holder bluetooth connection error",
            BtConnectionErrorRoute("This is a unit test")
        ) {
            instanceOf<BtConnectionErrorRoute>(
                BtConnectionErrorRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<BtConnectionErrorRoute>()
            )
        },
        Triple(
            "Holder cancellation screen",
            HolderCancellationScreenRoute
        ) {
            HolderCancellationScreenRoute::class.java == currentBackStackEntry
                ?.toRoute<HolderCancellationScreenRoute>()?.javaClass
        },
        Triple(
            "Bluetooth permission denied",
            BluetoothPermissionDeniedRoute
        ) {
            instanceOf<BluetoothPermissionDeniedRoute>(
                BluetoothPermissionDeniedRoute::class.java
            ).matches(
                currentBackStackEntry?.toRoute<BluetoothPermissionDeniedRoute>()
            )
        }
    )

    override fun provideValues(context: Context?): List<TestParameters.TestParametersValues?> =
        inputs.map { (name, route, assertion) ->
            TestParameters.TestParametersValues.builder()
                .name(name)
                .addParameter("route", route)
                .addParameter("assertion", assertion)
                .build()
        }
}
