package com.lgguan.linuxdo.plugin

import com.intellij.openapi.project.Project
import com.intellij.testFramework.LightPlatformTestCase
import com.lgguan.linuxdo.plugin.common.Constants
import com.lgguan.linuxdo.plugin.ui.toolwindow.AppSquarePanel
import com.lgguan.linuxdo.plugin.ui.toolwindow.IssueListPanel
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy

class AppSquarePanelTest {

    private fun mockProject(): Project {
        return Proxy.newProxyInstance(
            Project::class.java.classLoader,
            arrayOf(Project::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "isDisposed" -> false
                "getName" -> "MockProject"
                "toString" -> "MockProject"
                "hashCode" -> 42
                "equals" -> false
                else -> null
            }
        } as Project
    }

    @Test
    fun testAppsUrlConstant() {
        assertEquals("https://linux.do/apps", Constants.APPS_URL)
    }

    @Test
    fun testAppSquarePanelComponentsAndDefaults() {
        val project = mockProject()
        val panel = AppSquarePanel(project)

        assertEquals(Constants.APPS_URL, panel.currentUrl)
        assertNotNull(panel.homeBtn)
        assertNotNull(panel.backBtn)
        assertNotNull(panel.forwardBtn)
        assertNotNull(panel.refreshBtn)
        assertNotNull(panel.openBrowserBtn)
        assertNotNull(panel.copyUrlBtn)
        assertNotNull(panel.statusLabel)

        // Initially back/forward are disabled
        assertFalse(panel.backBtn.isEnabled)
        assertFalse(panel.forwardBtn.isEnabled)

        // Navigate updates currentUrl
        panel.navigateTo("https://linux.do/apps/tool-demo")
        assertEquals("https://linux.do/apps/tool-demo", panel.currentUrl)

        // Dispose succeeds cleanly
        panel.dispose()
    }

    @Test
    fun testTopicLinkInterception() {
        val project = mockProject()
        val panel = AppSquarePanel(project)

        // Non-topic URLs should not be intercepted (handled = false)
        assertFalse(panel.handleNavigation("https://linux.do/apps"))
        assertFalse(panel.handleNavigation("https://linux.do/apps/my-app"))
        assertFalse(panel.handleNavigation("https://example.com/other"))

        // Topic URLs should be intercepted (handled = true)
        assertTrue(panel.handleNavigation("https://linux.do/t/sample-topic/12345"))
        assertTrue(panel.handleNavigation("https://linux.do/t/12345"))
        assertTrue(panel.handleNavigation("https://linux.do/t/sample-topic/12345/3"))
        assertTrue(panel.handleNavigation("http://linux.do/t/9999"))

        panel.dispose()
    }

    @Test
    fun testMainModuleEnum() {
        val modules = IssueListPanel.MainModule.values()
        assertEquals(3, modules.size)
        assertTrue(modules.contains(IssueListPanel.MainModule.FORUM))
        assertTrue(modules.contains(IssueListPanel.MainModule.APPS))
        assertTrue(modules.contains(IssueListPanel.MainModule.MY))
    }
}
