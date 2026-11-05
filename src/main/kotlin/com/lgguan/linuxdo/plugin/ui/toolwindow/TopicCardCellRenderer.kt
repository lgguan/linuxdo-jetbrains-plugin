package com.lgguan.linuxdo.plugin.ui.toolwindow

import com.lgguan.linuxdo.plugin.config.LinuxDoSettingsState
import com.lgguan.linuxdo.plugin.model.Topic
import com.lgguan.linuxdo.plugin.service.LinuxDoReadTrackingService
import com.lgguan.linuxdo.plugin.service.LinuxDoTopicService
import com.lgguan.linuxdo.plugin.theme.EditorColorSchemeAdapter
import com.lgguan.linuxdo.plugin.theme.NamespaceFormatter
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.*
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.ListCellRenderer

class TopicCardCellRenderer : ListCellRenderer<Topic> {

    private val panel = JPanel(BorderLayout(0, 4))
    private val titleLabel = CustomLabel()
    private val metaPanel = JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(6), 0)).apply { isOpaque = false; border = JBUI.Borders.empty() }
    private val categoryLabel = CustomLabel()
    private val sep1 = CustomLabel().apply { text = "·" }
    private val unreadLabel = CustomLabel()
    private val sep2 = CustomLabel().apply { text = "·" }
    private val replyLabel = CustomLabel()
    private val sep3 = CustomLabel().apply { text = "·" }
    private val timeLabel = CustomLabel()
    private val summaryLabel = CustomLabel()
    private val tagPanel = JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(5), 0)).apply { isOpaque = false }
    private val footer = JPanel(BorderLayout(0, JBUI.scale(3))).apply {
        isOpaque = false
        add(metaPanel, BorderLayout.NORTH)
        add(tagPanel, BorderLayout.SOUTH)
    }

    init {
        panel.border = JBUI.Borders.empty(6, 10)
        panel.isOpaque = true

        titleLabel.isOpaque = false
        categoryLabel.isOpaque = false
        sep1.isOpaque = false
        unreadLabel.isOpaque = false
        sep2.isOpaque = false
        replyLabel.isOpaque = false
        sep3.isOpaque = false
        timeLabel.isOpaque = false

        metaPanel.add(categoryLabel)
        metaPanel.add(sep1)
        metaPanel.add(unreadLabel)
        metaPanel.add(sep2)
        metaPanel.add(replyLabel)
        metaPanel.add(sep3)
        metaPanel.add(timeLabel)

        panel.add(titleLabel, BorderLayout.NORTH)
        panel.add(footer, BorderLayout.SOUTH)
        panel.add(summaryLabel, BorderLayout.CENTER)
    }

    override fun getListCellRendererComponent(
        list: JList<out Topic>?,
        value: Topic?,
        index: Int,
        isSelected: Boolean,
        cellHasFocus: Boolean
    ): Component {
        if (value == null) return panel

        val theme = EditorColorSchemeAdapter.getCurrentThemeColors()
        val settings = LinuxDoSettingsState.getInstance()
        val isRead = LinuxDoReadTrackingService.getInstance().isTopicRead(value)

        // Background color
        if (isSelected) {
            panel.background = Color(
                Integer.valueOf(theme.selectionBgHex.removePrefix("#"), 16)
            )
        } else {
            panel.background = if (index % 2 == 0) {
                Color(Integer.valueOf(theme.bgHex.removePrefix("#"), 16))
            } else {
                Color(Integer.valueOf(theme.codeBlockBgHex.removePrefix("#"), 16))
            }
        }

        // Font with native CJK fallback support from IntelliJ UI
        val baseFont = com.intellij.util.ui.JBFont.label()
        val editorFont = baseFont.deriveFont(if (isRead) Font.PLAIN else Font.BOLD, (theme.fontSize + 1).toFloat())
        val metaFont = baseFont.deriveFont(Font.PLAIN, (theme.fontSize * 0.88f).coerceAtLeast(11f))

        titleLabel.font = editorFont
        categoryLabel.font = metaFont.deriveFont(Font.BOLD)
        unreadLabel.font = metaFont.deriveFont(Font.BOLD)
        replyLabel.font = metaFont
        timeLabel.font = metaFont
        sep1.font = metaFont
        sep2.font = metaFont
        sep3.font = metaFont

        // Category & Namespace
        val category = LinuxDoTopicService.getInstance().getCategory(value.categoryId)
        val namespace = if (settings.categoryNamespaceFormat) {
            NamespaceFormatter.format(category?.name, category?.slug)
        } else {
            category?.name ?: "General"
        }

        // Title formatted like an Issue / Commit / RFC with unescaped HTML entities
        val prefix = if (value.pinned) "[PIN] " else ""
        val readMarker = if (isRead) "" else "• "
        val cleanTitle = unescapeHtml(value.title)
        val displayTitle = "$readMarker$prefix$cleanTitle"
        titleLabel.text = displayTitle
        titleLabel.foreground = if (isSelected) {
            Color(Integer.valueOf(theme.selectionFgHex.removePrefix("#"), 16))
        } else if (isRead) {
            Color(Integer.valueOf(theme.commentHex.removePrefix("#"), 16))
        } else {
            Color(Integer.valueOf(theme.fgHex.removePrefix("#"), 16))
        }

        val selectionFg = Color(Integer.valueOf(theme.selectionFgHex.removePrefix("#"), 16))
        val metaColor = Color(Integer.valueOf(theme.commentHex.removePrefix("#"), 16))

        // 1. Category / Namespace: prominently colored using keyword color for high clarity
        categoryLabel.text = namespace
        categoryLabel.foreground = if (isSelected) selectionFg else Color.decode(theme.keywordHex)

        // 2. Unread status badge: red accent
        val unreadText = if (value.unreadPosts > 0) "${value.unreadPosts} 未读" else if (value.unseen) "新话题" else ""
        val hasUnread = unreadText.isNotBlank()
        unreadLabel.isVisible = hasUnread
        sep2.isVisible = hasUnread
        if (hasUnread) {
            unreadLabel.text = unreadText
            unreadLabel.foreground = if (isSelected) selectionFg else JBColor(0xCF222E, 0xF85149)
        }

        // 3. Reply count: high-contrast secondary color
        replyLabel.text = "${value.replyCount} 回复"
        replyLabel.foreground = if (isSelected) selectionFg else metaColor

        // 4. Relative time
        val timeText = com.lgguan.linuxdo.plugin.theme.RelativeTime.format(value.lastPostedAt ?: value.bumpedAt ?: value.createdAt)
        timeLabel.text = timeText
        timeLabel.foreground = if (isSelected) selectionFg else metaColor

        // Separators
        val sepColor = if (isSelected) selectionFg else Color(metaColor.red, metaColor.green, metaColor.blue, (255 * 0.6).toInt())
        sep1.foreground = sepColor
        sep2.foreground = sepColor
        sep3.foreground = sepColor

        summaryLabel.text = value.searchBlurb?.let { org.jsoup.Jsoup.parse(it).text() }.orEmpty()
        summaryLabel.isVisible = summaryLabel.text.isNotBlank()
        summaryLabel.font = metaFont
        summaryLabel.foreground = if (isSelected) selectionFg else metaColor

        tagPanel.removeAll()
        value.tags.orEmpty().forEach { tag -> tagPanel.add(CustomLabel().apply {
            text = "#${tag.name}"; font = metaFont
            foreground = if (isSelected) selectionFg else Color.decode(theme.linkHex)
            toolTipText = "按标签「${tag.name}」筛选"
        }) }
        tagPanel.isVisible = !value.tags.isNullOrEmpty()

        return panel
    }

    fun tagAt(list: JList<out Topic>, topic: Topic, index: Int, point: Point, size: Dimension): String? {
        getListCellRendererComponent(list, topic, index, list.selectedIndex == index, false)
        panel.size = size; panel.doLayout(); footer.doLayout(); tagPanel.doLayout()
        val origin = javax.swing.SwingUtilities.convertPoint(tagPanel, 0, 0, panel)
        return tagPanel.components.mapIndexedNotNull { i, component ->
            if (Rectangle(origin.x + component.x, origin.y + component.y, component.width, component.height).contains(point)) topic.tags?.getOrNull(i)?.name else null
        }.firstOrNull()
    }

    private fun unescapeHtml(text: String): String {
        return text.replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&hellip;", "…")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&nbsp;", " ")
    }

    private class CustomLabel : javax.swing.JLabel() {
        init {
            border = JBUI.Borders.empty()
            putClientProperty("html.disable", true)
        }
    }
}
