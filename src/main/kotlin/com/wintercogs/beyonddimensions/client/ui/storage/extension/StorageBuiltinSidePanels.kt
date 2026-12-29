package com.wintercogs.beyonddimensions.client.ui.storage.extension

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.wintercogs.beyonddimensions.api.ui.storage.StorageSidePanel
import com.wintercogs.beyonddimensions.api.ui.storage.StorageSidePanelContext
import com.wintercogs.beyonddimensions.api.ui.storage.StorageSidePanelScope
import com.wintercogs.beyonddimensions.api.ui.storage.StorageSidePanels
import com.wintercogs.beyonddimensions.client.ui.storage.CategoryEditor
import com.wintercogs.beyonddimensions.client.ui.storage.StorageAct
import com.wintercogs.beyonddimensions.client.ui.storage.StorageScreen
import com.wintercogs.beyonddimensions.client.ui.storage.section.CategoryEditorPanel
import dev.compixel.host.gameState

/** BD built-in category editor side panel, registered in [com.wintercogs.beyonddimensions.client.init.BDSidePanels] */
internal object CategoryEditorSidePanel : StorageSidePanel {
    override fun width(context: StorageSidePanelContext): Int = StorageSidePanels.DEFAULT_WIDTH

    override fun onClose(context: StorageSidePanelContext) {
        (context.screen as? StorageScreen)?.onCategoryEditorPanelClosed()
    }

    @Composable
    override fun ColumnScope.Content(context: StorageSidePanelContext, scope: StorageSidePanelScope) {
        val screen = context.screen as? StorageScreen ?: return
        val controller = screen.controller
        val text = screen.layout.text
        val currentEditor by gameState { controller.editorState() }
        // Retain the last editor state during the closing animation to avoid abruptly empty content.
        val lastEditor = remember { arrayOfNulls<CategoryEditor>(1) }
        currentEditor?.let { lastEditor[0] = it }
        val editor = lastEditor[0] ?: return
        val act: StorageAct = { block -> scope.gameThread.post { controller.block() } }
        androidx.compose.runtime.key(editor.index) {
            CategoryEditorPanel(editor, act, text, enabled = scope.shown && currentEditor != null)
        }
    }
}
