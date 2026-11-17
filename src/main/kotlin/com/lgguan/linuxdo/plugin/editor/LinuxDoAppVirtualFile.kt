package com.lgguan.linuxdo.plugin.editor

import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.LightVirtualFile
import java.net.URI

/** Closed-tab history may outlive the plugin. Never put plugin-owned objects in it. */
object LinuxDoAppVirtualFile {
    private val APP_URL = Key.create<String>("linuxdo.app.url")
    private val APP_TITLE = Key.create<String>("linuxdo.app.title")

    fun isIgnoredOrChallengeUrl(url: String): Boolean {
        val lower = url.lowercase().trim()
        return lower.isBlank() ||
               lower.startsWith("about:") ||
               lower.contains("challenges.cloudflare.com") ||
               lower.contains("cloudflare.com") ||
               lower.contains("turnstile") ||
               lower.contains("/cdn-cgi/") ||
               lower.endsWith("/normal") ||
               lower.contains("challenge")
    }

    fun create(url: String, title: String? = null): LightVirtualFile {
        require(url.isNotBlank()) { "App URL must not be blank" }
        require(!isIgnoredOrChallengeUrl(url)) { "Challenge/internal URL cannot be an app file: $url" }
        val displayTitle = title?.takeIf { it.isNotBlank() } ?: extractTitleFromUrl(url)
        return LightVirtualFile("[应用] ${sanitizeFileName(displayTitle)}.app", PlainTextFileType.INSTANCE, "").apply {
            isWritable = false
            putUserData(APP_URL, url)
            putUserData(APP_TITLE, displayTitle)
        }
    }

    fun accepts(file: VirtualFile): Boolean = file is LightVirtualFile && file.getUserData(APP_URL) != null

    fun url(file: VirtualFile): String = requireNotNull(file.getUserData(APP_URL))

    fun title(file: VirtualFile): String = file.getUserData(APP_TITLE) ?: file.name

    fun setTitle(file: VirtualFile, title: String) {
        if (title.isNotBlank()) {
            file.putUserData(APP_TITLE, title)
        }
    }

    fun sanitizeFileName(title: String): String {
        val clean = title.replace(Regex("[/\\\\:*?\"<>|\\r\\n]"), "_").trim()
        return if (clean.length > 35) clean.take(35) + "..." else clean
    }

    fun extractTitleFromUrl(url: String): String {
        return runCatching {
            val uri = URI(url)
            val path = uri.path?.trim('/') ?: ""
            if (path.startsWith("apps/") && path.length > 5) {
                path.substring(5).replace('/', ' ')
            } else if (path.isNotEmpty() && !path.equals("normal", ignoreCase = true)) {
                path.substringAfterLast('/')
            } else {
                uri.host ?: url
            }
        }.getOrDefault(url).takeIf { it.isNotBlank() } ?: "Linux Do App"
    }
}
