package com.puantajtakip.app.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminPinHasherTest {

    @Test
    fun pinFormatValidation_accepts4To8DigitsOnly() {
        assertTrue(AdminPinHasher.isValidPinFormat("1234"))
        assertTrue(AdminPinHasher.isValidPinFormat("98765432"))
        assertFalse(AdminPinHasher.isValidPinFormat("123"))
        assertFalse(AdminPinHasher.isValidPinFormat("123456789"))
        assertFalse(AdminPinHasher.isValidPinFormat("12ab"))
        assertFalse(AdminPinHasher.isValidPinFormat(""))
    }

    @Test
    fun hashAndVerify_usesUniqueSaltAndRejectsWrongPin() {
        val salt1 = AdminPinHasher.generateSaltBase64()
        val salt2 = AdminPinHasher.generateSaltBase64()
        assertNotEquals(salt1, salt2)

        val hash1 = AdminPinHasher.hashPin("4829", salt1)
        val hash2 = AdminPinHasher.hashPin("4829", salt2)
        assertNotEquals(hash1, hash2)

        assertTrue(AdminPinHasher.verifyPin("4829", hash1, salt1))
        assertFalse(AdminPinHasher.verifyPin("4820", hash1, salt1))
        assertFalse(AdminPinHasher.verifyPin("4829", hash1, salt2))
    }

    @Test
    fun workplaceSettings_strictlyClampsRadiusToMax100Meters() {
        val overLimit = WorkplaceSettings(allowedRadiusMeters = 500f)
        assertEquals(100f, overLimit.effectiveRadiusMeters, 0.01f)

        val underLimit = WorkplaceSettings(allowedRadiusMeters = 5f)
        assertEquals(15f, underLimit.effectiveRadiusMeters, 0.01f)

        val inRange = WorkplaceSettings(allowedRadiusMeters = 75f)
        assertEquals(75f, inRange.effectiveRadiusMeters, 0.01f)
    }
}
