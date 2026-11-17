package com.lgguan.linuxdo.plugin.ui.toolwindow

import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.ide.ui.LafManagerListener
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.colors.EditorColorsListener
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.util.Disposer
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.lgguan.linuxdo.plugin.common.Constants
import com.lgguan.linuxdo.plugin.common.LinuxDoLog
import com.lgguan.linuxdo.plugin.editor.LinuxDoEditorOpener
import com.lgguan.linuxdo.plugin.net.IsolatedCefRuntime
import com.lgguan.linuxdo.plugin.net.LinuxDoBrowser
import com.lgguan.linuxdo.plugin.net.LinuxDoHttpClient
import com.lgguan.linuxdo.plugin.theme.EditorColorSchemeAdapter
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.handler.CefDisplayHandlerAdapter
import org.cef.handler.CefLoadHandlerAdapter
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.datatransfer.StringSelection
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.SwingConstants

class AppSquarePanel(private val project: Project) : JPanel(BorderLayout()), Disposable {

    @Volatile
    var currentUrl: String = Constants.APPS_URL
        private set

    @Volatile
    private var browser: LinuxDoBrowser? = null

    @Volatile
    private var isDisposed = false

    @Volatile
    private var initializing = false

    private val centerContainer = JPanel(BorderLayout())
    private val loadingLabel = JBLabel("正在加载应用广场...", SwingConstants.CENTER)

    // Toolbar controls
    val homeBtn = JButton(AllIcons.Nodes.HomeFolder).apply {
        toolTipText = "返回应用广场首页"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener { navigateTo(Constants.APPS_URL) }
    }

    val backBtn = JButton(AllIcons.Actions.Back).apply {
        toolTipText = "后退"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        isEnabled = false
        addActionListener {
            browser?.cefBrowser?.let { if (it.canGoBack()) it.goBack() }
        }
    }

    val forwardBtn = JButton(AllIcons.Actions.Forward).apply {
        toolTipText = "前进"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        isEnabled = false
        addActionListener {
            browser?.cefBrowser?.let { if (it.canGoForward()) it.goForward() }
        }
    }

    val refreshBtn = JButton(AllIcons.Actions.Refresh).apply {
        toolTipText = "刷新页面"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener { reload() }
    }

    val openInEditorBtn = JButton(AllIcons.Actions.OpenNewTab).apply {
        toolTipText = "在主窗口中打开当前页面"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener {
            val url = currentUrl.takeIf { it.isNotBlank() && !isIgnoredOrChallengeUrl(it) } ?: Constants.APPS_URL
            LinuxDoEditorOpener.openApp(project, url)
        }
    }

    val openBrowserBtn = JButton(AllIcons.General.Web).apply {
        toolTipText = "在外部默认浏览器中打开"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener {
            val url = currentUrl.takeIf { it.isNotBlank() && !isIgnoredOrChallengeUrl(it) } ?: Constants.APPS_URL
            BrowserUtil.browse(url)
        }
    }

    val copyUrlBtn = JButton(AllIcons.Actions.Copy).apply {
        toolTipText = "复制当前链接"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener {
            val url = currentUrl.takeIf { it.isNotBlank() && !isIgnoredOrChallengeUrl(it) } ?: Constants.APPS_URL
            CopyPasteManager.getInstance().setContents(StringSelection(url))
            Messages.showInfoMessage("链接已复制到剪贴板:\n$url", "提示")
        }
    }

    val statusLabel = JBLabel("应用广场 (https://linux.do/apps)").apply {
        font = JBUI.Fonts.smallFont()
        foreground = UIUtil.getContextHelpForeground()
        toolTipText = Constants.APPS_URL
    }

    init {
        border = JBUI.Borders.empty()
        val toolbar = JPanel(BorderLayout(JBUI.scale(4), 0)).apply {
            border = JBUI.Borders.empty(2, 4)

            val leftBox = JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(2), 0)).apply {
                add(homeBtn)
                add(backBtn)
                add(forwardBtn)
                add(refreshBtn)
                add(openInEditorBtn)
                add(openBrowserBtn)
                add(copyUrlBtn)
            }
            val rightBox = JPanel(FlowLayout(FlowLayout.RIGHT, JBUI.scale(4), 0)).apply {
                add(statusLabel)
            }
            add(leftBox, BorderLayout.WEST)
            add(rightBox, BorderLayout.CENTER)
        }

        add(toolbar, BorderLayout.NORTH)
        centerContainer.add(loadingLabel, BorderLayout.CENTER)
        add(centerContainer, BorderLayout.CENTER)

        runCatching {
            val connection = ApplicationManager.getApplication()?.messageBus?.connect(this)
            connection?.subscribe(EditorColorsManager.TOPIC, EditorColorsListener { applyCurrentTheme() })
            connection?.subscribe(LafManagerListener.TOPIC, LafManagerListener { applyCurrentTheme() })
        }
    }

    fun onActivated() {
        if (browser == null && !initializing && !isDisposed) {
            initBrowser()
        } else {
            applyCurrentTheme()
        }
    }

    fun reload() {
        applyCurrentTheme()
        val b = browser
        if (b != null && !b.isDisposed) {
            b.cefBrowser.reload()
        } else {
            navigateTo(currentUrl.takeIf { it.isNotBlank() && !isIgnoredOrChallengeUrl(it) } ?: Constants.APPS_URL)
        }
    }

    fun navigateTo(url: String) {
        currentUrl = url
        applyCurrentTheme()
        val b = browser
        if (b != null && !b.isDisposed) {
            b.loadURL(url)
        } else if (!initializing && !isDisposed) {
            initBrowser()
        }
    }

    private fun initBrowser() {
        if (isDisposed || initializing) return
        initializing = true

        if (!IsolatedCefRuntime.isSupported()) {
            showFallback("当前环境未支持 JCEF 浏览器组件")
            initializing = false
            return
        }

        centerContainer.removeAll()
        centerContainer.add(loadingLabel, BorderLayout.CENTER)
        centerContainer.revalidate()
        centerContainer.repaint()

        IsolatedCefRuntime.prepareBrowser { prepared ->
            initializing = false
            if (isDisposed || project.isDisposed) {
                prepared.getOrNull()?.let { Disposer.dispose(it) }
                return@prepareBrowser
            }

            prepared.onSuccess { newBrowser ->
                browser = newBrowser
                Disposer.register(this, newBrowser)

                val isDark = try {
                    EditorColorSchemeAdapter.getCurrentThemeColors().isDark
                } catch (_: Throwable) {
                    false
                }
                syncCookieJar(isDark)
                newBrowser.syncTheme(isDark)

                // Intercept navigation
                newBrowser.onUserNavigation { targetUrl ->
                    handleNavigation(targetUrl)
                }

                // Attach CefLoadHandler to monitor URL and history state
                newBrowser.jbCefClient.addLoadHandler(object : CefLoadHandlerAdapter() {
                    override fun onLoadingStateChange(
                        cefBrowser: CefBrowser?,
                        isLoading: Boolean,
                        canGoBack: Boolean,
                        canGoForward: Boolean
                    ) {
                        ApplicationManager.getApplication()?.invokeLater {
                            if (!isDisposed) {
                                backBtn.isEnabled = canGoBack
                                forwardBtn.isEnabled = canGoForward
                            }
                        }
                    }

                    override fun onLoadEnd(cefBrowser: CefBrowser?, frame: CefFrame?, httpStatusCode: Int) {
                        val url = cefBrowser?.url
                        if (!url.isNullOrBlank() && !url.startsWith("about:") && !isIgnoredOrChallengeUrl(url)) {
                            currentUrl = url
                            ApplicationManager.getApplication()?.invokeLater {
                                if (!isDisposed) {
                                    val displayUrl = if (isAppSquareHome(url)) "应用广场" else url
                                    statusLabel.text = displayUrl
                                    statusLabel.toolTipText = url
                                }
                            }
                        }
                        if (frame?.isMain == true) {
                            val dark = try {
                                EditorColorSchemeAdapter.getCurrentThemeColors().isDark
                            } catch (_: Throwable) {
                                false
                            }
                            newBrowser.executeThemeScript(dark)
                        }
                    }
                }, newBrowser.cefBrowser)

                // Attach CefDisplayHandler to monitor address change (SPA navigation detection)
                newBrowser.jbCefClient.addDisplayHandler(object : CefDisplayHandlerAdapter() {
                    override fun onAddressChange(cefBrowser: CefBrowser?, frame: CefFrame?, url: String?) {
                        if (frame?.isMain == true && !url.isNullOrBlank() && !url.startsWith("about:") && !isIgnoredOrChallengeUrl(url)) {
                            val topicPattern = Regex("""^https?://[^/]+/t/(?:[^/]+/)?(\d+)(?:/(\d+))?""")
                            val match = topicPattern.find(url)
                            if (match != null) {
                                val topicId = match.groupValues[1].toLongOrNull()
                                val postNumber = match.groupValues.getOrNull(2)?.toIntOrNull()
                                if (topicId != null) {
                                    ApplicationManager.getApplication()?.invokeLater {
                                        if (!isDisposed) {
                                            LinuxDoEditorOpener.openTopic(project, topicId, postNumber = postNumber)
                                            navigateTo(Constants.APPS_URL)
                                        }
                                    }
                                    return
                                }
                            }
                            if (isSpecificAppUrl(url)) {
                                ApplicationManager.getApplication()?.invokeLater {
                                    if (!isDisposed) {
                                        LinuxDoEditorOpener.openApp(project, url)
                                        navigateTo(Constants.APPS_URL)
                                    }
                                }
                                return
                            }
                            currentUrl = url
                            ApplicationManager.getApplication()?.invokeLater {
                                if (!isDisposed) {
                                    val displayUrl = if (isAppSquareHome(url)) "应用广场" else url
                                    statusLabel.text = displayUrl
                                    statusLabel.toolTipText = url
                                }
                            }
                        }
                    }
                }, newBrowser.cefBrowser)

                centerContainer.removeAll()
                centerContainer.add(newBrowser.component, BorderLayout.CENTER)
                centerContainer.revalidate()
                centerContainer.repaint()

                newBrowser.loadURL(currentUrl)
            }.onFailure { error ->
                LinuxDoLog.warn("AppSquarePanel browser initialization failed: ${error.message}")
                showFallback("应用广场浏览器启动失败: ${error.message ?: "未知错误"}")
            }
        }
    }

    internal fun isIgnoredOrChallengeUrl(url: String): Boolean = Constants.isIgnoredOrChallengeUrl(url)

    internal fun isSpecificAppUrl(url: String): Boolean {
        if (isIgnoredOrChallengeUrl(url)) return false
        if (isAppSquareHome(url)) return false
        val lower = url.lowercase().trim()
        if (lower.startsWith("https://linux.do/") || lower.startsWith("http://linux.do/")) {
            val path = lower.substringAfter("linux.do/").substringBefore('?').substringBefore('#')
            if (path.startsWith("apps/") && path.length > 5) {
                val sub = path.substring(5).trim('/')
                return sub.isNotEmpty() && !sub.contains("frame-host") && !sub.contains("mini-app-api")
            }
            return false
        }
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    internal fun isAppSquareHome(url: String): Boolean {
        val clean = url.trim().removeSuffix("/")
        val base = Constants.APPS_URL.removeSuffix("/")
        return clean == base || clean.startsWith("$base?") || clean.startsWith("$base#")
    }

    internal fun isForumInternalUrl(url: String): Boolean {
        val lower = url.lowercase().trim()
        if (isIgnoredOrChallengeUrl(lower)) return true
        if (isAppSquareHome(lower)) return true

        if (lower.startsWith("https://linux.do/") || lower.startsWith("http://linux.do/")) {
            val path = lower.substringAfter("linux.do/").substringBefore('?').substringBefore('#')
            // /apps/... with subpath is an app detail/launcher (e.g. /apps/lottery)
            if (path.startsWith("apps/") && path.length > 5) {
                return false
            }
            if (path == "apps" || path.isEmpty()) {
                return true
            }
            val internalPrefixes = listOf(
                "login", "signup", "session", "invites", "auth",
                "c/", "categories", "tag/", "tags", "latest", "top", "hot", "new", "unread",
                "search", "badges", "u/", "user-cards", "drafts", "pub/"
            )
            if (internalPrefixes.any { path.startsWith(it) }) {
                return true
            }
        }
        return false
    }

    internal fun handleNavigation(targetUrl: String): Boolean {
        // 0. Cloudflare challenges, turnstile, and internal infra MUST NEVER be intercepted
        if (isIgnoredOrChallengeUrl(targetUrl)) return false

        // 1. Intercept topic links: e.g. https://linux.do/t/topic-slug/12345 or https://linux.do/t/12345
        val topicPattern = Regex("""^https?://[^/]+/t/(?:[^/]+/)?(\d+)(?:/(\d+))?""")
        val match = topicPattern.find(targetUrl)
        if (match != null) {
            val topicId = match.groupValues[1].toLongOrNull()
            val postNumber = match.groupValues.getOrNull(2)?.toIntOrNull()
            if (topicId != null) {
                runCatching { LinuxDoEditorOpener.openTopic(project, topicId, postNumber = postNumber) }
                return true // Handled natively in topic editor tab
            }
        }

        // 2. Allow in-place browsing on App Square home & categories & forum internal pages
        if (isForumInternalUrl(targetUrl)) {
            return false
        }

        // 3. Genuine app URL clicked by user: open in main editor window
        if (isSpecificAppUrl(targetUrl)) {
            runCatching {
                LinuxDoEditorOpener.openApp(project, targetUrl)
            }
            return true // Intercept so sidebar remains on the App Square market
        }
        return false
    }

    private fun showFallback(message: String) {
        centerContainer.removeAll()
        val fallbackBox = JPanel(BorderLayout(0, JBUI.scale(12))).apply {
            border = JBUI.Borders.empty(24)
            val tipLabel = JBLabel("<html><center>$message<br/><br/>您可以点击下方按钮直接在外部浏览器中访问应用广场：</center></html>", SwingConstants.CENTER)
            val btnBox = JPanel(FlowLayout(FlowLayout.CENTER)).apply {
                val openBtn = JButton("在外部浏览器打开应用广场", AllIcons.General.Web).apply {
                    addActionListener { BrowserUtil.browse(Constants.APPS_URL) }
                }
                val retryBtn = JButton("重试加载", AllIcons.Actions.Refresh).apply {
                    addActionListener { initBrowser() }
                }
                add(openBtn)
                add(retryBtn)
            }
            add(tipLabel, BorderLayout.CENTER)
            add(btnBox, BorderLayout.SOUTH)
        }
        centerContainer.add(fallbackBox, BorderLayout.CENTER)
        centerContainer.revalidate()
        centerContainer.repaint()
    }

    fun applyCurrentTheme() {
        val isDark = try {
            EditorColorSchemeAdapter.getCurrentThemeColors().isDark
        } catch (_: Throwable) {
            false
        }
        syncCookieJar(isDark)
        val b = browser
        if (b != null && !b.isDisposed) {
            b.syncTheme(isDark)
            b.executeThemeScript(isDark)
        }
    }

    internal fun syncCookieJar(isDark: Boolean) {
        runCatching {
            val mode = if (isDark) "dark" else "light"
            val cookie = Cookie.Builder()
                .domain("linux.do")
                .path("/")
                .name("forced_color_mode")
                .value(mode)
                .secure()
                .build()
            val httpUrl = "https://linux.do/".toHttpUrl()
            LinuxDoHttpClient.cookieJar.saveFromResponse(httpUrl, listOf(cookie))
        }
    }

    override fun dispose() {
        isDisposed = true
        browser = null
    }
}
