package com.opentune.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterInstallStateTest {

    @Test
    fun activeStatesDriveLiveInstallerUi() {
        Updater.setInstallState(Updater.InstallState.Downloading(0.25f))
        assertTrue(Updater.installState.value.isActive)
        assertEquals(Updater.InstallState.Downloading(0.25f), Updater.installState.value)

        Updater.setInstallState(Updater.InstallState.Verifying)
        assertTrue(Updater.installState.value.isActive)

        Updater.setInstallState(Updater.InstallState.Staging(0.5f))
        assertTrue(Updater.installState.value.isActive)

        Updater.setInstallState(Updater.InstallState.Installing(0.8f))
        assertTrue(Updater.installState.value.isActive)

        Updater.setInstallState(Updater.InstallState.WaitingForUser)
        assertTrue(Updater.installState.value.isActive)

        Updater.setInstallState(Updater.InstallState.Installed)
        assertFalse(Updater.installState.value.isActive)

        Updater.setInstallState(Updater.InstallState.Failed("nope"))
        assertFalse(Updater.installState.value.isActive)

        Updater.resetInstallState()
        assertEquals(Updater.InstallState.Idle, Updater.installState.value)
    }
}
