package com.opentune.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidCloudBackupTest {

    @Test
    fun remoteApplyGuardSkipsOnlyMatchingLibraryIdentity() {
        val applied = Any()
        val edited = Any()

        AndroidCloudBackup.markRemoteApplied(applied)
        assertTrue(AndroidCloudBackup.isRemoteApplyCurrent(applied))
        assertFalse(AndroidCloudBackup.isRemoteApplyCurrent(edited))
    }
}
