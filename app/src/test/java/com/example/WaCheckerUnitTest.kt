package com.example

import com.example.util.PhoneNumberParser
import com.example.util.italic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaCheckerUnitTest {

    @Test
    fun italicHelperConvertsEnglishAndPreservesPlaceholdersAndBengali() {
        val raw = "Found %d numbers in %s — বাংলা 123"
        val converted = italic(raw)
        assertTrue(converted.contains("%d"))
        assertTrue(converted.contains("%s"))
        assertTrue(converted.contains("বাংলা 123"))
        assertFalse(converted.contains("Found"))
        val formatted = String.format(converted, 5, "test.txt")
        assertTrue(formatted.contains("5"))
        assertTrue(formatted.contains("test.txt"))
    }

    @Test
    fun phoneNumberParserFollowsRules() {
        val input = """
            +8801712-345678
            00919876543210; 1234, 8801712345678
            0014155552671 8801812345678
            1234567890123456
        """.trimIndent()
        val parsed = PhoneNumberParser.parseNumbers(input)
        assertEquals(
            listOf("8801712345678", "919876543210", "14155552671", "8801812345678"),
            parsed
        )
    }

    @Test
    fun pairingPhoneNormalizerSupportsPlusNoPlusAndAnyCountryFormats() {
        assertEquals("8801320515810", PhoneNumberParser.normalizeForPairing("+8801320515810"))
        assertEquals("8801320515810", PhoneNumberParser.normalizeForPairing("8801320515810"))
        assertEquals("8801320515810", PhoneNumberParser.normalizeForPairing("01320515810"))
        assertEquals("8801320515810", PhoneNumberParser.normalizeForPairing("+881320515810"))
        assertEquals("919876543210", PhoneNumberParser.normalizeForPairing("+91 98765-43210"))
        assertEquals("14155552671", PhoneNumberParser.normalizeForPairing("+1 (415) 555-2671"))
        assertEquals("447700900077", PhoneNumberParser.normalizeForPairing("+44 7700 900077"))
        assertEquals("966501234567", PhoneNumberParser.normalizeForPairing("00966501234567"))
        assertEquals("971501234567", PhoneNumberParser.normalizeForPairing("971501234567"))
    }
}
