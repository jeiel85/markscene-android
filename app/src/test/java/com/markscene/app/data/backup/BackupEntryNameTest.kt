package com.markscene.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupEntryNameTest {

    @Test
    fun `plain file names under the prefix are accepted`() {
        assertEquals("abc-123.jpg", BackupManager.safeEntryFileName("images/abc-123.jpg", "images/"))
        assertEquals("abc-123.m4a", BackupManager.safeEntryFileName("audio/abc-123.m4a", "audio/"))
    }

    @Test
    fun `names that could escape the target folder are rejected`() {
        assertNull(BackupManager.safeEntryFileName("images/../evil.jpg", "images/"))
        assertNull(BackupManager.safeEntryFileName("images/../../databases/markscene.db", "images/"))
        assertNull(BackupManager.safeEntryFileName("images/sub/evil.jpg", "images/"))
        assertNull(BackupManager.safeEntryFileName("images/..\\evil.jpg", "images/"))
        assertNull(BackupManager.safeEntryFileName("images/..", "images/"))
        assertNull(BackupManager.safeEntryFileName("images/C:evil.jpg", "images/"))
    }

    @Test
    fun `empty names and other prefixes are rejected`() {
        assertNull(BackupManager.safeEntryFileName("images/", "images/"))
        assertNull(BackupManager.safeEntryFileName("other/a.jpg", "images/"))
        assertNull(BackupManager.safeEntryFileName("data.json", "images/"))
    }
}
