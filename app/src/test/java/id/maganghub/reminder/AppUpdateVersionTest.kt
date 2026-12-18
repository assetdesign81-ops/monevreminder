package id.maganghub.reminder

import id.maganghub.reminder.update.AppUpdateManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateVersionTest {

    @Test
    fun detectsHigherMinorAndPatchVersions() {
        assertTrue(AppUpdateManager.isNewerVersion("1.1.0", "1.0.2"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.2.0", "1.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("1.10.0", "1.9.9"))
        assertTrue(AppUpdateManager.isNewerVersion("2.0.0", "1.99.99"))
    }

    @Test
    fun returnsFalseForEqualOrOlderVersions() {
        assertFalse(AppUpdateManager.isNewerVersion("1.1.0", "1.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.9", "1.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("0.9.0", "1.0.0"))
    }
}
