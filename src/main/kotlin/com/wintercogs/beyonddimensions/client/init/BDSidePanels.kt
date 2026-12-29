package com.wintercogs.beyonddimensions.client.init

import com.wintercogs.beyonddimensions.api.ui.storage.StorageSidePanels
import com.wintercogs.beyonddimensions.client.ui.storage.extension.CategoryEditorSidePanel

/** BD built-in expandable panels on the right of the storage screen, registered during client initialization */
object BDSidePanels {
    @JvmStatic
    fun register() {
        StorageSidePanels.register(StorageSidePanels.CATEGORY_EDITOR, CategoryEditorSidePanel)
    }
}
