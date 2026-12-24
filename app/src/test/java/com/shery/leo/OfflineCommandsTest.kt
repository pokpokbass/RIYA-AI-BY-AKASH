package com.shery.leo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineCommandsTest {
    @Test fun openAppNamesAreFound() {
        assertEquals("youtube", OfflineCommands.parseOpenApp("open youtube"))
        assertEquals("youtube", OfflineCommands.parseOpenApp("Open YouTube!"))
        assertEquals("whatsapp", OfflineCommands.parseOpenApp("please open whatsapp app"))
    }

    @Test fun otherSentencesAreNotOpenCommands() {
        assertNull(OfflineCommands.parseOpenApp("hello how are you"))
        assertNull(OfflineCommands.parseOpenApp("open"))
        assertNull(OfflineCommands.parseOpenApp(""))
    }
}
