package uk.gov.onelogin.sharing.bluetooth.internal.central

import org.hamcrest.Description
import org.hamcrest.Matcher
import org.hamcrest.Matchers.instanceOf
import org.hamcrest.TypeSafeMatcher
import uk.gov.onelogin.sharing.bluetooth.api.central.connector.BluetoothGattConnector
import uk.gov.onelogin.sharing.bluetooth.internal.central.connector.ApiAwareBluetoothGattConnector
import kotlin.reflect.KClass

object ApiAwareBluetoothGattConnectorMatchers {

    fun <Connector : BluetoothGattConnector> hasCinnamonBunConnector(
        klass: KClass<in Connector>
    ) = hasCinnamonBunConnector(instanceOf(klass.java))

    fun hasCinnamonBunConnector(
        matcher: Matcher<in BluetoothGattConnector>,
    ): Matcher<in ApiAwareBluetoothGattConnector> = TransformMatcher(matcher) {
        it?.cinnamonBun
    }

    fun <Connector : BluetoothGattConnector> hasDefaultConnector(
        klass: KClass<in Connector>
    ) = hasDefaultConnector(instanceOf(klass.java))

    fun hasDefaultConnector(
        matcher: Matcher<in BluetoothGattConnector>,
    ): Matcher<in ApiAwareBluetoothGattConnector> = TransformMatcher(matcher) {
        it?.default
    }

    private class TransformMatcher<T>(
        private val matcher: Matcher<in T>,
        private val transformer: (ApiAwareBluetoothGattConnector?) -> T?
    ) : TypeSafeMatcher<ApiAwareBluetoothGattConnector>() {
        override fun describeTo(description: Description?) = matcher.describeTo(description)
        override fun describeMismatchSafely(
            item: ApiAwareBluetoothGattConnector?,
            mismatchDescription: Description?
        ) = matcher.describeMismatch(transformer(item), mismatchDescription)

        override fun matchesSafely(
            item: ApiAwareBluetoothGattConnector?
        ): Boolean = matcher.matches(transformer(item))
    }
}