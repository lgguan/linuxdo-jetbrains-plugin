package com.lgguan.linuxdo.plugin.editor

import com.intellij.openapi.fileEditor.impl.EditorTabTitleProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

class LinuxDoAppTabTitleProvider : EditorTabTitleProvider, DumbAware {
    override fun getEditorTabTitle(project: Project, file: VirtualFile): String? {
        if (LinuxDoAppVirtualFile.accepts(file)) {
            val title = LinuxDoAppVirtualFile.title(file)
            val clean = title.removePrefix("[应用]").trim()
            return "[应用] $clean"
        }
        return null
    }
}
