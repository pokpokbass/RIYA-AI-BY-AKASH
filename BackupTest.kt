package com.shery.leo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.AEADBadTagException

class BackupTest {
    @Test fun lockedTextComesBackWithTheSamePassphrase() {
        val plain = """{"voice":"Kore","note":"Urdu: \u0627\u0631\u062f\u0648"}"""
        val file = Backup.encrypt(plain, "secret-phrase")
        assertFalse(file.contains("Kore"))
        assertEquals(plain, Backup.decrypt(file, "secret-phrase"))
    }

    @Test fun wrongPassphraseIsRefused() {
        val file = Backup.encrypt("hello", "secret-phrase")
        try {
            Backup.decrypt(file, "another-phrase")
            fail("a wrong passphrase must not open the backup")
        } catch (_: AEADBadTagException) {
        }
    }

    @Test fun shortPassphraseIsRefused() {
        try {
            Backup.encrypt("hello", "abc")
            fail("a short passphrase must be refused")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun otherFilesAreNotBackups() {
        try {
            Backup.decrypt("""{"app":"something else"}""", "secret-phrase")
            fail("a file from another app must be refused")
        } catch (_: IllegalArgumentException) {
        }
    }
}
