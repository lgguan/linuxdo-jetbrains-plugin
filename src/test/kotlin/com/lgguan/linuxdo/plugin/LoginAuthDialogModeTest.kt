package com.lgguan.linuxdo.plugin

import com.intellij.openapi.util.Disposer
import com.lgguan.linuxdo.plugin.service.LinuxDoAuthService
import com.lgguan.linuxdo.plugin.ui.dialog.LoginAuthDialog
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import javax.swing.SwingUtilities

class LoginAuthDialogModeTest {

    @Test
    fun testAuthModeEnum() {
        val modes = LoginAuthDialog.AuthMode.values()
        assertEquals(2, modes.size)
        assertTrue(modes.contains(LoginAuthDialog.AuthMode.LOGIN))
        assertTrue(modes.contains(LoginAuthDialog.AuthMode.CHALLENGE))
    }

    @Test
    fun testDefaultModeWhenNotLoggedIn() {
        SwingUtilities.invokeAndWait {
            val auth = LinuxDoAuthService.getInstance()
            auth.logout()
            assertFalse(auth.isLoggedIn)

            val dialog = LoginAuthDialog(null)
            try {
                assertEquals(LoginAuthDialog.AuthMode.LOGIN, dialog.currentMode)
                assertTrue(dialog.title.contains("Authentication") || dialog.title.contains("Linux Do"))
            } finally {
                Disposer.dispose(dialog.disposable)
            }
        }
    }

    @Test
    fun testExplicitChallengeMode() {
        SwingUtilities.invokeAndWait {
            val dialog = LoginAuthDialog(null, LoginAuthDialog.AuthMode.CHALLENGE)
            try {
                assertEquals(LoginAuthDialog.AuthMode.CHALLENGE, dialog.currentMode)
                assertTrue(dialog.title.contains("Cloudflare") || dialog.title.contains("Challenge"))
            } finally {
                Disposer.dispose(dialog.disposable)
            }
        }
    }

    @Test
    fun testExplicitLoginMode() {
        SwingUtilities.invokeAndWait {
            val dialog = LoginAuthDialog(null, LoginAuthDialog.AuthMode.LOGIN)
            try {
                assertEquals(LoginAuthDialog.AuthMode.LOGIN, dialog.currentMode)
                assertTrue(dialog.title.contains("Authentication") || dialog.title.contains("Linux Do"))
            } finally {
                Disposer.dispose(dialog.disposable)
            }
        }
    }
}
