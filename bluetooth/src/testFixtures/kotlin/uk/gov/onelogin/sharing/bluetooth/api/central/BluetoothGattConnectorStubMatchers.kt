package uk.gov.onelogin.sharing.bluetooth.api.central

import org.hamcrest.Description
import org.hamcrest.Matcher
import org.hamcrest.Matchers.equalTo
import org.hamcrest.TypeSafeMatcher

object BluetoothGattConnectorStubMatchers {
    fun hasInteractionCount(expected: Int) = hasInteractionCount(equalTo(expected))
    fun hasInteractionCount(
        matcher: Matcher<Int>
    ): Matcher<BluetoothGattConnectorStub> = TransformMatcher(matcher) {
        it?.interactionCount
    }

    private class TransformMatcher<T>(
        private val matcher: Matcher<T>,
        private val transformer: (BluetoothGattConnectorStub?) -> T?
    ) : TypeSafeMatcher<BluetoothGattConnectorStub>() {
        override fun describeTo(description: Description?) = matcher.describeTo(description)
        override fun describeMismatchSafely(
            item: BluetoothGattConnectorStub?,
            mismatchDescription: Description?
        ) = matcher.describeMismatch(transformer(item), mismatchDescription)

        override fun matchesSafely(
            item: BluetoothGattConnectorStub?)
                : Boolean = matcher.matches(transformer(item))

    }
}