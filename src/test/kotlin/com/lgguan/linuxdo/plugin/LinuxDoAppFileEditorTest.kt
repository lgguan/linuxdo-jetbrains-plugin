package com.lgguan.linuxdo.plugin

import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.project.Project
import com.intellij.testFramework.LightVirtualFile
import com.lgguan.linuxdo.plugin.editor.LinuxDoAppEditorProvider
import com.lgguan.linuxdo.plugin.editor.LinuxDoAppFileEditor
import com.lgguan.linuxdo.plugin.editor.LinuxDoAppVirtualFile
import com.lgguan.linuxdo.plugin.editor.AppViewerPanel
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy

class LinuxDoAppFileEditorTest {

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
    fun testLinuxDoAppVirtualFileCreationAndProperties() {
        val url = "https://linux.do/apps/lottery-assistant"
        val title = "Linux Do 抽奖助手"
        val file = LinuxDoAppVirtualFile.create(url, title)

        assertTrue(LinuxDoAppVirtualFile.accepts(file))
        assertEquals(url, LinuxDoAppVirtualFile.url(file))
        assertEquals(title, LinuxDoAppVirtualFile.title(file))
        assertTrue(file.name.contains("Linux Do 抽奖助手"))
        assertTrue(file.name.endsWith(".app"))
        assertFalse(file.isWritable)

        // Title update
        LinuxDoAppVirtualFile.setTitle(file, "新标题")
        assertEquals("新标题", LinuxDoAppVirtualFile.title(file))

        // Normal file rejection
        val plainFile = LightVirtualFile("test.txt", "hello")
        assertFalse(LinuxDoAppVirtualFile.accepts(plainFile))

        // Challenge, Turnstile and frame-host subframe URLs must be rejected
        assertTrue(LinuxDoAppVirtualFile.isIgnoredOrChallengeUrl("https://challenges.cloudflare.com/..."))
        assertTrue(LinuxDoAppVirtualFile.isIgnoredOrChallengeUrl("https://challenges.cloudflare.com/cdn-cgi/challenge-platform/h/b/turnstile/f/av0/rch/kh17o/normal"))
        assertTrue(LinuxDoAppVirtualFile.isIgnoredOrChallengeUrl("https://linux.do/mini-app-api/frame-host"))
        assertThrows(IllegalArgumentException::class.java) {
            LinuxDoAppVirtualFile.create("https://challenges.cloudflare.com/cdn-cgi/challenge-platform/h/b/turnstile/f/av0/rch/kh17o/normal")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LinuxDoAppVirtualFile.create("https://linux.do/mini-app-api/frame-host")
        }
    }

    @Test
    fun testExtractTitleAndSanitizeFileName() {
        assertEquals("lottery", LinuxDoAppVirtualFile.extractTitleFromUrl("https://linux.do/apps/lottery"))
        assertEquals("01a1c99a-ea7e-71fc-8099-b4cd14c663b4", LinuxDoAppVirtualFile.extractTitleFromUrl("https://linux.do/apps/01a1c99a-ea7e-71fc-8099-b4cd14c663b4"))
        assertEquals("test-tool", LinuxDoAppVirtualFile.extractTitleFromUrl("https://example.com/test-tool"))
        assertEquals("example.com", LinuxDoAppVirtualFile.extractTitleFromUrl("https://example.com/"))

        val dirtyName = "Tool: with/illegal*chars?\"<>|"
        val cleanName = LinuxDoAppVirtualFile.sanitizeFileName(dirtyName)
        assertFalse(cleanName.contains(":"))
        assertFalse(cleanName.contains("/"))
        assertFalse(cleanName.contains("*"))
        assertFalse(cleanName.contains("?"))
    }

    @Test
    fun testLinuxDoAppEditorProvider() {
        val provider = LinuxDoAppEditorProvider()
        val project = mockProject()
        val appFile = LinuxDoAppVirtualFile.create("https://linux.do/apps/demo", "Demo App")
        val plainFile = LightVirtualFile("readme.txt", "text")

        assertTrue(provider.accept(project, appFile))
        assertFalse(provider.accept(project, plainFile))

        assertEquals("LinuxDoAppEditor", provider.editorTypeId)
        assertEquals(FileEditorPolicy.HIDE_DEFAULT_EDITOR, provider.policy)

        val editor = provider.createEditor(project, appFile)
        assertNotNull(editor)
        assertTrue(editor is LinuxDoAppFileEditor)
        assertEquals("Demo App", editor.name)
        assertEquals(appFile, editor.file)
        assertTrue(editor.isValid)
        assertFalse(editor.isModified)

        editor.dispose()
    }

    @Test
    fun testAppViewerPanelComponentsAndNavigation() {
        val project = mockProject()
        val appFile = LinuxDoAppVirtualFile.create("https://linux.do/apps/calculator", "Calculator")
        val panel = AppViewerPanel(project, "https://linux.do/apps/calculator", appFile)

        assertNotNull(panel.homeBtn)
        assertNotNull(panel.backBtn)
        assertNotNull(panel.forwardBtn)
        assertNotNull(panel.refreshBtn)
        assertNotNull(panel.focusBtn)
        assertNotNull(panel.openBrowserBtn)
        assertNotNull(panel.copyUrlBtn)
        assertNotNull(panel.statusLabel)

        // Focus mode is enabled by default to isolate core app container
        assertTrue(panel.focusModeEnabled)

        // Toggle focus mode
        panel.focusBtn.doClick()
        assertFalse(panel.focusModeEnabled)
        panel.focusBtn.doClick()
        assertTrue(panel.focusModeEnabled)

        // Verify TabTitleProvider
        val titleProvider = com.lgguan.linuxdo.plugin.editor.LinuxDoAppTabTitleProvider()
        assertEquals("[应用] Calculator", titleProvider.getEditorTabTitle(project, appFile))

        // Topic links should be intercepted
        assertTrue(panel.handleNavigation("https://linux.do/t/test/123"))

        // In-app links should be allowed in-place
        assertFalse(panel.handleNavigation("https://linux.do/apps/calculator/settings"))
        assertFalse(panel.handleNavigation("https://example.com/api"))

        panel.dispose()
    }
}
