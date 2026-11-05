package com.lgguan.linuxdo.plugin

import com.lgguan.linuxdo.plugin.model.Topic
import com.lgguan.linuxdo.plugin.theme.EditorColorSchemeAdapter
import com.lgguan.linuxdo.plugin.ui.toolwindow.TopicCardCellRenderer
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.awt.Color
import java.awt.Component
import java.awt.Container
import javax.swing.JLabel
import javax.swing.JList

class TopicCardCellRendererTest {

    private fun findLabels(comp: Component): List<JLabel> {
        val result = mutableListOf<JLabel>()
        if (comp is JLabel) result.add(comp)
        if (comp is Container) {
            for (child in comp.components) {
                result.addAll(findLabels(child))
            }
        }
        return result
    }

    @Test
    fun testCategoryAndReplyCountDistinctColors() {
        val renderer = TopicCardCellRenderer()
        val list = JList<Topic>()
        val topic = Topic(
            id = 123,
            title = "Test Topic Title",
            postsCount = 5,
            replyCount = 4,
            views = 100,
            unreadPosts = 2
        )

        val component = renderer.getListCellRendererComponent(list, topic, 0, false, false)
        assertNotNull(component)

        val labels = findLabels(component)
        val textMap = labels.associateBy { it.text }

        // Category label should exist and have keyword color
        val categoryLabel = labels.firstOrNull { it.text == "General" }
        assertNotNull(categoryLabel, "Category label should be rendered")
        val theme = EditorColorSchemeAdapter.getCurrentThemeColors()
        val expectedKeywordColor = Color.decode(theme.keywordHex)
        assertEquals(expectedKeywordColor, categoryLabel?.foreground, "Category should use keyword color")

        // Unread label should have red accent
        val unreadLabel = labels.firstOrNull { it.text == "2 未读" }
        assertNotNull(unreadLabel, "Unread label should be rendered")

        // Reply count label should exist with clear format
        val replyLabel = labels.firstOrNull { it.text == "4 回复" }
        assertNotNull(replyLabel, "Reply count label should be rendered as '4 回复'")
        assertNotEquals(categoryLabel?.foreground, replyLabel?.foreground, "Category and reply count should have distinct colors")
    }

    @Test
    fun testEnsureContrastProducesAccessibleColors() {
        val darkBg = Color(0x2B, 0x2D, 0x30)
        val faintGray = Color(0x35, 0x38, 0x3C) // Almost identical to darkBg
        val boostedDark = EditorColorSchemeAdapter.ensureContrast(faintGray, darkBg, isDark = true, minRatio = 4.0)
        assertNotEquals(faintGray, boostedDark)
        assertTrue(boostedDark.red > 100, "Dark mode text should be brightened for contrast")

        val lightBg = Color(0xF8, 0xF9, 0xFA)
        val faintLight = Color(0xEB, 0xED, 0xF0) // Almost identical to lightBg
        val boostedLight = EditorColorSchemeAdapter.ensureContrast(faintLight, lightBg, isDark = false, minRatio = 4.0)
        assertNotEquals(faintLight, boostedLight)
        assertTrue(boostedLight.red < 150, "Light mode text should be darkened for contrast")
    }
}
