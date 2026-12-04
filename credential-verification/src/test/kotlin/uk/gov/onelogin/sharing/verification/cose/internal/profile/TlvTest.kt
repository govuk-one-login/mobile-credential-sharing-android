package uk.gov.onelogin.sharing.verification.cose.internal.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class TlvTest {

    private val instance = Tlv(
        tag = 1,
        value = byteArrayOf(1, 2, 3)
    )
    private val instanceCopy = instance.copy()
    private val differentTag = instance.copy(tag = 2)
    private val differentValue = instance.copy(
        value = byteArrayOf(2, 3, 4)
    )

    /**
     * Purposefully suppresses `EqualsNullCall` to verify behaviour.
     */
    @Suppress("EqualsNullCall")
    @Test
    fun `equality contract`() {
        assertEquals(instance, instance)
        assertEquals(instance, instanceCopy)

        assertFalse(instance.equals(null))
        assertFalse(instance.equals("different class"))
        assertNotEquals(instance, differentTag)
        assertNotEquals(instance, differentValue)
    }

    @Test
    fun `hashcode contract`() {
        assertEquals(instance.hashCode(), instance.hashCode())
        assertEquals(instance.hashCode(), instanceCopy.hashCode())

        assertNotEquals(instance.hashCode(), differentTag.hashCode())
        assertNotEquals(instance.hashCode(), differentValue.hashCode())
    }
}
