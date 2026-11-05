package com.lgguan.linuxdo.plugin.theme

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.ui.ColorUtil
import com.intellij.ui.JBColor
import java.awt.Color

object EditorColorSchemeAdapter {

    data class ThemeColors(
        val bgHex: String,
        val fgHex: String,
        val commentHex: String,
        val keywordHex: String,
        val linkHex: String,
        val selectionBgHex: String,
        val selectionFgHex: String,
        val codeBlockBgHex: String,
        val borderHex: String,
        val fontName: String,
        val fontSize: Int,
        val isDark: Boolean
    )

    fun getCurrentThemeColors(): ThemeColors {
        val scheme = try { EditorColorsManager.getInstance()?.globalScheme } catch (_: Throwable) { null }
        val uiDark = try { !JBColor.isBright() } catch (_: Throwable) { true }
        val bg = scheme?.defaultBackground ?: (if (uiDark) Color(0x2B, 0x2D, 0x30) else Color(0xF8, 0xF9, 0xFA))
        val isDark = ColorUtil.isDark(bg)
        val fg = scheme?.defaultForeground ?: (if (isDark) Color(0xDF, 0xE1, 0xE5) else Color(0x1F, 0x23, 0x28))

        val rawComment = scheme?.getAttributes(DefaultLanguageHighlighterColors.LINE_COMMENT)?.foregroundColor
            ?: scheme?.getAttributes(DefaultLanguageHighlighterColors.BLOCK_COMMENT)?.foregroundColor
            ?: scheme?.getAttributes(DefaultLanguageHighlighterColors.DOC_COMMENT)?.foregroundColor
            ?: scheme?.getColor(EditorColors.LINE_NUMBERS_COLOR)
            ?: (if (isDark) Color(0x9A, 0xA0, 0xA6) else Color(0x57, 0x60, 0x6A))
        val comment = ensureContrast(rawComment, bg, isDark, minRatio = 4.0)

        val selectionBg = scheme?.getColor(EditorColors.SELECTION_BACKGROUND_COLOR)
            ?: (if (isDark) Color(0x32, 0x43, 0x5C) else Color(0xB6, 0xD6, 0xFB))
        val selectionFg = scheme?.getColor(EditorColors.SELECTION_FOREGROUND_COLOR) ?: fg

        // Code block background is slightly lighter or darker than main bg
        val codeBlockBg = if (isDark) {
            ColorUtil.darker(bg, 1).let { if (it == bg) Color(0x1E, 0x1F, 0x22) else it }
        } else {
            Color(0xF6, 0xF8, 0xFA)
        }

        val border = if (isDark) Color(0x39, 0x3B, 0x40) else Color(0xD0, 0xD7, 0xDE)
        val keyword = if (isDark) "#CC7832" else "#0033B3"
        val link = if (isDark) "#589DF6" else "#0969DA"

        val rawFont = scheme?.editorFontName ?: "JetBrains Mono"
        val fontName = rawFont.substringBefore(",").trim().ifBlank { "JetBrains Mono" }
        val fontSize = scheme?.editorFontSize?.takeIf { it in 10..24 } ?: 13

        return ThemeColors(
            bgHex = "#" + ColorUtil.toHex(bg),
            fgHex = "#" + ColorUtil.toHex(fg),
            commentHex = "#" + ColorUtil.toHex(comment),
            keywordHex = keyword,
            linkHex = link,
            selectionBgHex = "#" + ColorUtil.toHex(selectionBg),
            selectionFgHex = "#" + ColorUtil.toHex(selectionFg),
            codeBlockBgHex = "#" + ColorUtil.toHex(codeBlockBg),
            borderHex = "#" + ColorUtil.toHex(border),
            fontName = fontName,
            fontSize = fontSize,
            isDark = isDark
        )
    }

    private fun luminance(c: Color): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun contrastRatio(c1: Color, c2: Color): Double {
        val l1 = luminance(c1)
        val l2 = luminance(c2)
        val lighter = Math.max(l1, l2)
        val darker = Math.min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun ensureContrast(color: Color, bg: Color, isDark: Boolean, minRatio: Double = 4.0): Color {
        if (contrastRatio(color, bg) >= minRatio) return color
        var current = color
        for (step in 1..25) {
            current = if (isDark) {
                Color(
                    (current.red + (255 - current.red) * 0.12).toInt().coerceIn(0, 255),
                    (current.green + (255 - current.green) * 0.12).toInt().coerceIn(0, 255),
                    (current.blue + (255 - current.blue) * 0.12).toInt().coerceIn(0, 255)
                )
            } else {
                Color(
                    (current.red * 0.88).toInt().coerceIn(0, 255),
                    (current.green * 0.88).toInt().coerceIn(0, 255),
                    (current.blue * 0.88).toInt().coerceIn(0, 255)
                )
            }
            if (contrastRatio(current, bg) >= minRatio) return current
        }
        return if (isDark) Color(0xA8, 0xAD, 0xB4) else Color(0x57, 0x60, 0x6A)
    }
}
