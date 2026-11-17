package com.lgguan.linuxdo.plugin.editor

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

class LinuxDoAppEditorProvider : FileEditorProvider, DumbAware {

    override fun accept(project: Project, file: VirtualFile): Boolean {
        return LinuxDoAppVirtualFile.accepts(file)
    }

    override fun createEditor(project: Project, file: VirtualFile): FileEditor {
        require(LinuxDoAppVirtualFile.accepts(file)) { "File not accepted by LinuxDoAppEditorProvider" }
        return LinuxDoAppFileEditor(project, file)
    }

    override fun getEditorTypeId(): String = "LinuxDoAppEditor"

    override fun getPolicy(): FileEditorPolicy = FileEditorPolicy.HIDE_DEFAULT_EDITOR
}
