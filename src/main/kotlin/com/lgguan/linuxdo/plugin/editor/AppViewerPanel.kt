package com.lgguan.linuxdo.plugin.editor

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
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.lgguan.linuxdo.plugin.common.LinuxDoLog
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
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.SwingConstants

class AppViewerPanel(
    private val project: Project,
    val initialUrl: String,
    private val virtualFile: VirtualFile
) : JPanel(BorderLayout()), Disposable {

    @Volatile
    var currentUrl: String = initialUrl
        private set

    @Volatile
    private var browser: LinuxDoBrowser? = null

    @Volatile
    private var isDisposed = false

    @Volatile
    private var initializing = false

    private val centerContainer = JPanel(BorderLayout())
    private val loadingLabel = JBLabel("正在加载应用...", SwingConstants.CENTER)

    val homeBtn = JButton(AllIcons.Nodes.HomeFolder).apply {
        toolTipText = "返回应用首页"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener { navigateTo(initialUrl) }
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

    @Volatile
    var focusModeEnabled: Boolean = true
        private set

    val focusBtn = JButton(AllIcons.General.FitContent).apply {
        toolTipText = "切换聚焦模式 (当前: 仅保留应用主体)"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener {
            focusModeEnabled = !focusModeEnabled
            applyFocusMode(focusModeEnabled)
            toolTipText = if (focusModeEnabled) "切换聚焦模式 (当前: 仅保留应用主体)" else "切换聚焦模式 (当前: 显示论坛完整界面)"
            val tip = if (focusModeEnabled) "聚焦模式已开启 (仅保留应用主体)" else "聚焦模式已关闭 (显示完整网页)"
            val currentTitle = LinuxDoAppVirtualFile.title(virtualFile)
            statusLabel.text = "$tip - ${if (currentTitle.isNotBlank() && currentTitle != currentUrl) currentTitle else currentUrl}"
        }
    }

    val openBrowserBtn = JButton(AllIcons.General.Web).apply {
        toolTipText = "在外部默认浏览器中打开"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener {
            val url = currentUrl.takeIf { it.isNotBlank() && !LinuxDoAppVirtualFile.isIgnoredOrChallengeUrl(it) } ?: initialUrl
            BrowserUtil.browse(url)
        }
    }

    val copyUrlBtn = JButton(AllIcons.Actions.Copy).apply {
        toolTipText = "复制当前链接"
        preferredSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        margin = JBUI.insets(1)
        isFocusable = false
        addActionListener {
            val url = currentUrl.takeIf { it.isNotBlank() && !LinuxDoAppVirtualFile.isIgnoredOrChallengeUrl(it) } ?: initialUrl
            CopyPasteManager.getInstance().setContents(StringSelection(url))
            Messages.showInfoMessage("链接已复制到剪贴板:\n$url", "提示")
        }
    }

    val statusLabel = JBLabel(initialUrl).apply {
        font = JBUI.Fonts.smallFont()
        foreground = UIUtil.getContextHelpForeground()
        toolTipText = initialUrl
    }

    init {
        border = JBUI.Borders.empty()
        val toolbar = JPanel(BorderLayout(JBUI.scale(4), 0)).apply {
            border = JBUI.Borders.empty(4, 6)

            val leftBox = JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(2), 0)).apply {
                add(homeBtn)
                add(backBtn)
                add(forwardBtn)
                add(refreshBtn)
                add(focusBtn)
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

        initBrowser()
    }

    fun reload() {
        applyCurrentTheme()
        val b = browser
        if (b != null && !b.isDisposed) {
            b.cefBrowser.reload()
        } else {
            navigateTo(currentUrl.takeIf { it.isNotBlank() && !LinuxDoAppVirtualFile.isIgnoredOrChallengeUrl(it) } ?: initialUrl)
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
                if (focusModeEnabled) {
                    newBrowser.addPreloadScript(buildFocusModeJs(true))
                }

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

                    override fun onLoadStart(cefBrowser: CefBrowser?, frame: CefFrame?, transitionType: org.cef.network.CefRequest.TransitionType?) {
                        if (frame?.isMain == true && focusModeEnabled) {
                            applyFocusMode(true)
                        }
                    }

                    override fun onLoadEnd(cefBrowser: CefBrowser?, frame: CefFrame?, httpStatusCode: Int) {
                        val url = cefBrowser?.url
                        if (!url.isNullOrBlank() && !url.startsWith("about:") && !LinuxDoAppVirtualFile.isIgnoredOrChallengeUrl(url)) {
                            currentUrl = url
                            ApplicationManager.getApplication()?.invokeLater {
                                if (!isDisposed) {
                                    val title = LinuxDoAppVirtualFile.title(virtualFile)
                                    val hasCustomTitle = title.isNotBlank() && !title.startsWith("[应用]") && title != url
                                    statusLabel.text = if (hasCustomTitle) "$title ($url)" else url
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
                            applyFocusMode(focusModeEnabled)
                        }
                    }
                }, newBrowser.cefBrowser)

                // Attach CefDisplayHandler to monitor page title and console messages
                newBrowser.jbCefClient.addDisplayHandler(object : CefDisplayHandlerAdapter() {
                    override fun onTitleChange(cefBrowser: CefBrowser?, title: String?) {
                        if (!title.isNullOrBlank() && !title.equals("Just a moment...", ignoreCase = true) &&
                            !title.contains("Cloudflare", ignoreCase = true) && !title.contains("frame-host", ignoreCase = true)) {
                            val cleanTitle = title.removeSuffix(" - LINUX DO").removeSuffix("- LINUX DO").trim()
                            LinuxDoAppVirtualFile.setTitle(virtualFile, cleanTitle)
                            ApplicationManager.getApplication()?.invokeLater {
                                if (!isDisposed && !project.isDisposed) {
                                    statusLabel.text = "$cleanTitle ($currentUrl)"
                                    statusLabel.toolTipText = currentUrl
                                    runCatching {
                                        com.intellij.openapi.fileEditor.ex.FileEditorManagerEx.getInstanceEx(project).updateFilePresentation(virtualFile)
                                    }
                                }
                            }
                        }
                    }

                    override fun onConsoleMessage(
                        browser: CefBrowser?,
                        level: org.cef.CefSettings.LogSeverity?,
                        message: String?,
                        source: String?,
                        line: Int
                    ): Boolean {
                        if (message?.startsWith("[AppViewer") == true) {
                            LinuxDoLog.info(message)
                        }
                        return false
                    }
                }, newBrowser.cefBrowser)

                centerContainer.removeAll()
                centerContainer.add(newBrowser.component, BorderLayout.CENTER)
                centerContainer.revalidate()
                centerContainer.repaint()

                newBrowser.loadURL(currentUrl)
            }.onFailure { error ->
                LinuxDoLog.warn("AppViewerPanel browser initialization failed: ${error.message}")
                showFallback("应用页面加载失败: ${error.message ?: "未知错误"}")
            }
        }
    }

    internal fun handleNavigation(targetUrl: String): Boolean {
        // Intercept topic links: e.g. https://linux.do/t/topic-slug/12345 or https://linux.do/t/12345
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
        return false // Allow in-place navigation within the app tab
    }

    private fun showFallback(message: String) {
        centerContainer.removeAll()
        val fallbackBox = JPanel(BorderLayout(0, JBUI.scale(12))).apply {
            border = JBUI.Borders.empty(24)
            val tipLabel = JBLabel("<html><center>$message<br/><br/>您可以点击下方按钮直接在外部浏览器中访问该应用：</center></html>", SwingConstants.CENTER)
            val btnBox = JPanel(FlowLayout(FlowLayout.CENTER)).apply {
                val openBtn = JButton("在外部浏览器打开", AllIcons.General.Web).apply {
                    addActionListener { BrowserUtil.browse(currentUrl) }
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
            applyFocusMode(focusModeEnabled)
        }
    }

    /**
     * Builds the JavaScript snippet for focus mode to isolate the core application container.
     */
    fun buildFocusModeJs(enabled: Boolean): String = """
            (function() {
                try {
                    var styleId = 'linuxdo-app-focus-style';
                    var style = document.getElementById(styleId);
                    var enabled = $enabled;
                    if (!enabled) {
                        if (style) style.remove();
                        window._linuxdoFocusEnabled = false;
                        var mowRestore = document.getElementById('main-outlet-wrapper') || document.querySelector('.main-outlet-wrapper');
                        if (mowRestore) {
                            mowRestore.style.display = '';
                            mowRestore.style.gridTemplateColumns = '';
                            mowRestore.style.gridTemplateAreas = '';
                        }
                        var moRestore = document.getElementById('main-outlet');
                        if (moRestore) {
                            moRestore.style.gridArea = '';
                            moRestore.style.gridColumn = '';
                            moRestore.style.maxWidth = '';
                            moRestore.style.width = '';
                        }
                        return;
                    }
                    if (!style) {
                        style = document.createElement('style');
                        style.id = styleId;
                        (document.head || document.documentElement).appendChild(style);
                    }
                    style.textContent = `
                        /* 1. 隐藏论坛顶栏 */
                        .d-header-wrap,
                        .d-header,
                        header.d-header,
                        #site-header {
                            display: none !important;
                            height: 0 !important;
                            min-height: 0 !important;
                            visibility: hidden !important;
                        }

                        /* 2. 隐藏论坛左侧边栏并彻底移出布局流，绝不占用网格列 */
                        .sidebar-wrapper,
                        #sidebar-wrapper,
                        aside.sidebar,
                        aside.sidebar-wrapper,
                        .d-sidebar,
                        #d-sidebar,
                        .sidebar-toggle,
                        .d-sidebar-toggle,
                        .btn-sidebar-toggle {
                            display: none !important;
                            position: absolute !important;
                            left: -9999px !important;
                            width: 0 !important;
                            min-width: 0 !important;
                            max-width: 0 !important;
                            visibility: hidden !important;
                        }

                        /* 3. 隐藏全站公告横幅与提示信息 */
                        #banner,
                        .alert.alert-info,
                        .alert-info,
                        .global-notice,
                        .custom-header,
                        .banner-box,
                        .top-notices {
                            display: none !important;
                            height: 0 !important;
                            visibility: hidden !important;
                        }

                        /* 4. 隐藏底部与聊天浮层 */
                        footer,
                        .d-footer,
                        #site-footer,
                        .chat-drawer,
                        .chat-channel-box,
                        .chat-widget,
                        #chat-channel-toggle-wrapper {
                            display: none !important;
                        }

                        /* 5. 清除顶栏和侧边栏变量占位，杜绝水平滚动条 */
                        :root {
                            --header-offset: 0px !important;
                            --d-sidebar-width: 0px !important;
                            --d-sidebar-width-closed: 0px !important;
                            --d-sidebar-inline-width: 0px !important;
                        }

                        *, *::before, *::after {
                            box-sizing: border-box !important;
                        }

                        html, body {
                            padding: 0 !important;
                            margin: 0 !important;
                            width: 100% !important;
                            max-width: 100% !important;
                            overflow-x: hidden !important;
                        }

                        /* 6. 彻底解除 CSS Grid 侧边栏分栏，恢复全宽单列 block 布局，消除左侧空白 */
                        html body #main-outlet-wrapper,
                        html body .main-outlet-wrapper,
                        #main-outlet-wrapper,
                        .main-outlet-wrapper {
                            display: block !important;
                            width: 100% !important;
                            max-width: 100% !important;
                            padding: 0 !important;
                            margin: 0 !important;
                            grid-template-columns: 100% !important;
                            grid-template-areas: none !important;
                        }

                        html body #main-outlet,
                        #main-outlet {
                            display: block !important;
                            grid-area: auto !important;
                            grid-column: 1 / -1 !important;
                            width: 100% !important;
                            max-width: 100% !important;
                            padding: 8px 16px !important;
                            margin: 0 !important;
                        }

                        .wrap {
                            max-width: 100% !important;
                            padding: 0 !important;
                            margin: 0 !important;
                        }

                        /* 7. 应用容器与 iframe 强制充满宽度，使小程序以完整的桌面横屏宽屏模式渲染 */
                        html body #main-outlet > *,
                        #main-outlet > * {
                            width: 100% !important;
                            max-width: 100% !important;
                            margin-left: 0 !important;
                            margin-right: 0 !important;
                        }

                        html body #main-outlet iframe,
                        #main-outlet iframe {
                            width: 100% !important;
                            min-width: 100% !important;
                            max-width: 100% !important;
                            margin-left: 0 !important;
                            margin-right: 0 !important;
                            border: none !important;
                        }
                    `;

                    // DOM Observer to guarantee style persistence across Ember page transitions
                    function applyDirectOverrides() {
                        try {
                            if (document.body) {
                                document.body.classList.remove('has-sidebar');
                            }
                            var mow = document.getElementById('main-outlet-wrapper') || document.querySelector('.main-outlet-wrapper');
                            if (mow) {
                                mow.style.display = 'block';
                                mow.style.gridTemplateColumns = '100%';
                                mow.style.gridTemplateAreas = 'none';
                                mow.style.width = '100%';
                                mow.style.maxWidth = '100%';
                                mow.style.margin = '0';
                                mow.style.padding = '0';
                            }
                            var mo = document.getElementById('main-outlet');
                            if (mo) {
                                mo.style.gridArea = 'auto';
                                mo.style.gridColumn = '1 / -1';
                                mo.style.maxWidth = '100%';
                                mo.style.width = '100%';
                                mo.style.margin = '0';
                                mo.style.padding = '8px 16px';
                            }
                            var sb = document.querySelector('.sidebar-wrapper, #d-sidebar, aside.sidebar');
                            if (sb) {
                                sb.style.display = 'none';
                            }
                        } catch(e) {}
                    }

                    applyDirectOverrides();

                    if (!window._linuxdoFocusObserver) {
                        window._linuxdoFocusObserver = new MutationObserver(function() {
                            if (window._linuxdoFocusEnabled) {
                                if (!document.getElementById(styleId)) {
                                    (document.head || document.documentElement).appendChild(style);
                                }
                                applyDirectOverrides();
                            }
                        });
                        window._linuxdoFocusObserver.observe(document.documentElement, { childList: true, subtree: true });
                    }
                    window._linuxdoFocusEnabled = enabled;

                    // Trigger resize event so responsive canvases / container queries recalculate to full width
                    window.dispatchEvent(new Event('resize'));
                    var iframes = document.querySelectorAll('iframe');
                    iframes.forEach(function(ifr) {
                        try {
                            if (ifr.contentWindow) ifr.contentWindow.dispatchEvent(new Event('resize'));
                        } catch(e) {}
                    });

                    // Log layout metrics for verification
                    var mainOutlet = document.getElementById('main-outlet');
                    var ifr = document.querySelector('iframe');
                    console.log('[AppViewer Layout] window width: ' + window.innerWidth + 
                        ', mainOutlet width: ' + (mainOutlet ? mainOutlet.offsetWidth : 'null') + 
                        ', mainOutlet left: ' + (mainOutlet ? mainOutlet.getBoundingClientRect().left : 'null') + 
                        ', iframe width: ' + (ifr ? ifr.offsetWidth : 'null') + 
                        ', iframe left: ' + (ifr ? ifr.getBoundingClientRect().left : 'null'));

                    // Dynamically extract app title from DOM if available
                    var titleEl = document.querySelector('.mini-app-header .title, .app-header .title, .mapp-title, .app-title, .app-detail .name');
                    if (titleEl && titleEl.textContent && titleEl.textContent.trim()) {
                        var detectedTitle = titleEl.textContent.trim();
                        if (detectedTitle && !document.title.includes(detectedTitle)) {
                            document.title = detectedTitle + ' - LINUX DO';
                        }
                    }
                } catch(e) {}
            })();
        """.trimIndent()

    /**
     * Applies focus mode to retain exclusively the core application container (red-box content),
     * hiding forum top headers, community announcement banners, and left navigation sidebars.
     */
    fun applyFocusMode(enabled: Boolean = focusModeEnabled) {
        if (isDisposed) return
        val b = browser ?: return
        if (b.isDisposed) return

        val js = buildFocusModeJs(enabled)
        try {
            b.cefBrowser.executeJavaScript(js, b.cefBrowser.url ?: "https://linux.do/", 0)
        } catch (_: Throwable) {}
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

    fun preferredFocusedComponent(): JComponent {
        return browser?.component ?: centerContainer
    }

    override fun dispose() {
        isDisposed = true
        browser = null
    }
}
