package com.shery.leo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretaryStoreTest {
    private fun prefs(): Prefs {
        val p = Prefs(FakeSharedPreferences())
        p.secretaryContacts = setOf("Ali::+92 300 1234567")
        return p
    }

    @Test fun savedNameMatchesWhateverTheCase() {
        assertTrue(SecretaryStore.isSelectedName(prefs(), "ali"))
        assertFalse(SecretaryStore.isSelectedName(prefs(), "Ahmed"))
        assertFalse(SecretaryStore.isSelectedName(prefs(), ""))
    }

    @Test fun numbersMatchOnTheirLastTenDigits() {
        assertTrue(SecretaryStore.isSelectedName(prefs(), "+92 300 1234567"))
        assertTrue(SecretaryStore.isSelectedNumber(prefs(), "03001234567"))
        assertFalse(SecretaryStore.isSelectedNumber(prefs(), "03009999999"))
        assertFalse(SecretaryStore.isSelectedNumber(prefs(), "123"))
    }
}
