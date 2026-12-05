package com.empowerswr.luksave.ui.contact

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactNumbersTest {
    @Test fun localSevenDigitsGetVanuatuPrefix() {
        assertEquals("6787787832", ContactNumbers.waDigits("7787832"))
        assertEquals("https://wa.me/6787787832", ContactNumbers.waUrl(" 778 7832 "))
    }

    @Test fun internationalNumbersAreUsedAsTyped() {
        assertEquals("61412345678", ContactNumbers.waDigits("+61 412 345 678"))
        assertEquals("6421234567", ContactNumbers.waDigits("+64 21 234 567"))
        assertEquals("61412345678", ContactNumbers.waDigits("0061 412 345 678"))
        assertEquals("6787787832", ContactNumbers.waDigits("+678 778 7832"))
        assertEquals("6787787832", ContactNumbers.waDigits("6787787832"))
    }

    @Test fun otherNumbersCannotBeLinked() {
        assertNull(ContactNumbers.waDigits("0412 345 678"))
        assertNull(ContactNumbers.waDigits("12345"))
        assertNull(ContactNumbers.waDigits(""))
        assertNull(ContactNumbers.waDigits(null))
        assertTrue(ContactNumbers.needsCountryCode("0412 345 678"))
        assertFalse(ContactNumbers.needsCountryCode(""))
        assertFalse(ContactNumbers.needsCountryCode("7787832"))
    }

    @Test fun cleanPhoneKeepsDigitsAndLeadingPlus() {
        assertEquals("7787832", ContactNumbers.cleanPhone(" 778-7832 "))
        assertEquals("+61412345678", ContactNumbers.cleanPhone("+61 (412) 345 678"))
        assertEquals("", ContactNumbers.cleanPhone(null))
        assertEquals(20, ContactNumbers.cleanPhone("1".repeat(40)).length)
    }

    @Test fun plausiblePhone() {
        assertTrue(ContactNumbers.isPlausiblePhone("7787832"))
        assertTrue(ContactNumbers.isPlausiblePhone("+61412345678"))
        assertFalse(ContactNumbers.isPlausiblePhone("12345"))
        assertFalse(ContactNumbers.isPlausiblePhone("1".repeat(16)))
    }

    @Test fun emailCheck() {
        assertTrue(ContactNumbers.isValidEmail("a.b@x.com"))
        assertTrue(ContactNumbers.isValidEmail(" first+tag@mail.example.co.nz "))
        assertFalse(ContactNumbers.isValidEmail("not-an-email"))
        assertFalse(ContactNumbers.isValidEmail("a@b"))
    }

    @Test fun hintNumbersBecomeLocalWhenVanuatu() {
        assertEquals("7787832", ContactNumbers.fromHint("+6787787832"))
        assertEquals("+61412345678", ContactNumbers.fromHint("+61412345678"))
        assertEquals("", ContactNumbers.fromHint(null))
    }

    @Test fun sameNumberIgnoresFormatting() {
        assertTrue(ContactNumbers.sameNumber("778 7832", "7787832"))
        assertTrue(ContactNumbers.sameNumber("+678 7787832", "7787832"))
        assertFalse(ContactNumbers.sameNumber("", ""))
        assertFalse(ContactNumbers.sameNumber("7787832", "7787833"))
    }

    @Test fun formJsonKeepsTheOldKeysAndAddsTheNewOnes() {
        val form = ContactForm.build(
            phone = " 778 7832 ", phone2 = "", aunzPhone = "+61 412 345 678", email = "  a@x.com ",
            whatsappNo = "7787832", imoNo = "", facebook = "Joe \"JJ\" Tari", messenger = "joe.tari"
        )
        val o = JsonParser.parseString(form.toJsonString()).asJsonObject
        assertEquals("7787832", o["phone"].asString)
        assertEquals("", o["phone2"].asString)
        assertEquals("+61412345678", o["aunzPhone"].asString)
        assertEquals("a@x.com", o["email"].asString)
        assertEquals("7787832", o["whatsappNo"].asString)
        assertEquals("", o["imoNo"].asString)
        assertEquals("Joe \"JJ\" Tari", o["socialFB"].asString)
        assertEquals("joe.tari", o["socialMessenger"].asString)
        assertEquals(8, o.size())
    }
}
