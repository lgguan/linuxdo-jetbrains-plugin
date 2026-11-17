package com.lgguan.linuxdo.plugin.editor

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VirtualFile
import java.beans.PropertyChangeListener
import javax.swing.JComponent

class LinuxDoAppFileEditor(
    private val project: Project,
    val appFile: VirtualFile
) : UserDataHolderBase(), FileEditor {

    private val viewerPanel = AppViewerPanel(
        project = project,
        initialUrl = LinuxDoAppVirtualFile.url(appFile),
        virtualFile = appFile
    )

    init {
        Disposer.register(this, viewerPanel)
    }

    override fun getComponent(): JComponent = viewerPanel

    override fun getPreferredFocusedComponent(): JComponent = viewerPanel.preferredFocusedComponent()

    override fun getName(): String = LinuxDoAppVirtualFile.title(appFile)

    override fun setState(state: FileEditorState) {}

    override fun isModified(): Boolean = false

    override fun isValid(): Boolean = true

    override fun addPropertyChangeListener(listener: PropertyChangeListener) {}

    override fun removePropertyChangeListener(listener: PropertyChangeListener) {}

    override fun getFile(): VirtualFile = appFile

    override fun dispose() {
        Disposer.dispose(viewerPanel)
    }
}
