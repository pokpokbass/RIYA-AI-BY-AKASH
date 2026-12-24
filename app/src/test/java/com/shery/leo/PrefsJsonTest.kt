package com.shery.leo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefsJsonTest {
    @Test fun settingsSurviveBackupAndRestore() {
        val a = Prefs(FakeSharedPreferences())
        a.callIdleMin = 30
        a.voiceGate = false
        a.appLang = "ur"
        a.voiceEngine = "groq"
        a.budgetChat = 200
        a.lockedApps = setOf("com.one", "com.two")
        a.swipeSens = 1.25f
        a.secretaryContacts = setOf("Ali::03001234567")

        val b = Prefs(FakeSharedPreferences())
        b.fromJson(a.toJson())

        assertEquals(30, b.callIdleMin)
        assertFalse(b.voiceGate)
        assertEquals("ur", b.appLang)
        assertEquals("groq", b.voiceEngine)
        assertEquals(200, b.budgetChat)
        assertEquals(setOf("com.one", "com.two"), b.lockedApps)
        assertEquals(1.25f, b.swipeSens, 0.001f)
        assertEquals(setOf("Ali::03001234567"), b.secretaryContacts)
    }

    @Test fun defaultsAreSensible() {
        val p = Prefs(FakeSharedPreferences())
        assertEquals(15, p.callIdleMin)
        assertTrue(p.voiceGate)
        assertEquals("auto", p.voiceEngine)
        assertEquals("en", p.appLang)
        assertFalse(p.lockOtherApps)
    }
}
