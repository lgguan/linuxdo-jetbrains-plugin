package com.lgguan.linuxdo.plugin

import okhttp3.HttpUrl.Companion.toHttpUrl

import com.intellij.openapi.project.Project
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
        assertNotNull(panel.openInEditorBtn)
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
    fun testNavigationInterception() {
        val project = mockProject()
        val panel = AppSquarePanel(project)

        // 1. App Square home and filters remain in sidebar (handled = false)
        assertFalse(panel.handleNavigation("https://linux.do/apps"))
        assertFalse(panel.handleNavigation("https://linux.do/apps/"))
        assertFalse(panel.handleNavigation("https://linux.do/apps?category=tools"))
        assertFalse(panel.handleNavigation("https://linux.do/apps#popular"))

        // 2. Cloudflare challenges, Turnstile normal URLs, and frame-host subframes must NEVER be intercepted (handled = false)
        assertFalse(panel.handleNavigation("https://challenges.cloudflare.com/cdn-cgi/challenge-platform/h/b/turnstile/f/av0/rch/kh17o/0x4AAAAAAAc2BQjPEms9tKlM/auto/fbE/new/normal"))
        assertFalse(panel.handleNavigation("https://challenges.cloudflare.com/"))
        assertFalse(panel.handleNavigation("https://linux.do/cdn-cgi/challenge-platform/h/b/scripts/main.js"))
        assertFalse(panel.handleNavigation("https://linux.do/session/passkey/challenge.json"))
        assertFalse(panel.handleNavigation("https://linux.do/mini-app-api/frame-host"))
        assertFalse(panel.handleNavigation("https://linux.do/mini-app-api/load"))
        assertFalse(panel.handleNavigation("about:blank"))

        // Verify isSpecificAppUrl
        assertTrue(panel.isSpecificAppUrl("https://linux.do/apps/01a1c99a-ea7e-71fc-8099-b4cd14c663b4"))
        assertTrue(panel.isSpecificAppUrl("https://linux.do/apps/lottery"))
        assertFalse(panel.isSpecificAppUrl("https://linux.do/apps"))
        assertFalse(panel.isSpecificAppUrl("https://linux.do/apps/"))
        assertFalse(panel.isSpecificAppUrl("https://linux.do/apps?category=game"))
        assertFalse(panel.isSpecificAppUrl("https://linux.do/mini-app-api/frame-host"))
        assertFalse(panel.isSpecificAppUrl("https://challenges.cloudflare.com/turnstile"))

        // 3. Forum internal pages remain in sidebar (handled = false)
        assertFalse(panel.handleNavigation("https://linux.do/login"))
        assertFalse(panel.handleNavigation("https://linux.do/session"))
        assertFalse(panel.handleNavigation("https://linux.do/c/tech/12"))

        // 4. Topic URLs are intercepted to open natively in editor tab (handled = true)
        assertTrue(panel.handleNavigation("https://linux.do/t/sample-topic/12345"))
        assertTrue(panel.handleNavigation("https://linux.do/t/12345"))
        assertTrue(panel.handleNavigation("https://linux.do/t/sample-topic/12345/3"))
        assertTrue(panel.handleNavigation("http://linux.do/t/9999"))

        // 5. Application detail and external URLs are intercepted to open in main window (handled = true)
        assertTrue(panel.handleNavigation("https://linux.do/apps/my-app"))
        assertTrue(panel.handleNavigation("https://example.com/other-tool"))
        assertTrue(panel.handleNavigation("https://chat.oaifree.com/"))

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

    @Test
    fun testThemeSynchronizationAndCookie() {
        val project = mockProject()
        val panel = AppSquarePanel(project)

        // 1. Sync dark mode cookie
        panel.syncCookieJar(isDark = true)
        val httpUrl = "https://linux.do/".toHttpUrl()
        val darkCookies = com.lgguan.linuxdo.plugin.net.LinuxDoHttpClient.cookieJar.loadForRequest(httpUrl)
        val darkCookie = darkCookies.find { it.name == "forced_color_mode" }
        assertNotNull(darkCookie)
        assertEquals("dark", darkCookie?.value)

        // 2. Sync light mode cookie
        panel.syncCookieJar(isDark = false)
        val lightCookies = com.lgguan.linuxdo.plugin.net.LinuxDoHttpClient.cookieJar.loadForRequest(httpUrl)
        val lightCookie = lightCookies.find { it.name == "forced_color_mode" }
        assertNotNull(lightCookie)
        assertEquals("light", lightCookie?.value)

        // 3. applyCurrentTheme executes safely without active browser
        assertDoesNotThrow { panel.applyCurrentTheme() }

        panel.dispose()
    }
}
