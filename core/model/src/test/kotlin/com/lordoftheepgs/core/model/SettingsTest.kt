package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SettingsTest {
    @Test fun verifiesCorrectPinOnly() {
        val lock = ParentalLock.create("1234")
        assertTrue(lock.verify("1234"))
        assertFalse(lock.verify("1235"))
        assertFalse(lock.verify(""))
    }

    @Test fun saltMakesHashesDiffer() {
        assertNotEquals(ParentalLock.create("1234").hashHex, ParentalLock.create("1234").hashHex)
    }

    @Test fun storedFormHidesPin() {
        val lock = ParentalLock.create("4321", ByteArray(16) { it.toByte() })
        assertEquals(64, lock.hashHex.length)
        assertFalse(lock.hashHex.contains("4321"))
    }

    @Test fun badSaltNeverVerifies() {
        assertFalse(ParentalLock("zz", "00").verify("1234"))
    }

    @Test fun pinValidation() {
        assertTrue(ParentalLock.isValidPin("0000"))
        assertFalse(ParentalLock.isValidPin("123"))
        assertFalse(ParentalLock.isValidPin("12a4"))
    }
}
