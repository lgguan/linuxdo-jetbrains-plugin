package com.lgguan.linuxdo.plugin.ui.toolwindow

import com.lgguan.linuxdo.plugin.editor.LinuxDoEditorOpener
import com.intellij.openapi.project.Project
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import javax.swing.JPanel

class LinuxDoDocMainPanel(private val project: Project) : JPanel(BorderLayout()) {

    val issueListPanel = IssueListPanel(
        project = project,
        onTopicSelected = { topic ->
            LinuxDoEditorOpener.openTopic(project, topic.id, topic.title, topic.searchPostNumber)
        },
        onBossKeyTriggered = {
            toggleBossKey()
        }
    )

    init {
        border = JBUI.Borders.empty()
        add(issueListPanel, BorderLayout.CENTER)
    }

    fun toggleBossKey() {
        com.lgguan.linuxdo.plugin.service.LinuxDoBossKeyService.getInstance(project).toggle()
    }

    fun refreshAll() {
        when (issueListPanel.currentModule) {
            IssueListPanel.MainModule.FORUM -> issueListPanel.loadInitialData()
            IssueListPanel.MainModule.APPS -> issueListPanel.appSquarePanel.reload()
            IssueListPanel.MainModule.MY -> issueListPanel.personalContentPanel.refreshCurrent()
        }
    }
}
