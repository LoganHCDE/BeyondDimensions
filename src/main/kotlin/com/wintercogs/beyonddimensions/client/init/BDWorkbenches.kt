package com.wintercogs.beyonddimensions.client.init

import com.wintercogs.beyonddimensions.api.ui.storage.StorageWorkbenches
import com.wintercogs.beyonddimensions.client.ui.storage.extension.AnvilWorkbench
import com.wintercogs.beyonddimensions.client.ui.storage.extension.CraftingWorkbench
import com.wintercogs.beyonddimensions.client.ui.storage.extension.SmithingWorkbench
import com.wintercogs.beyonddimensions.client.ui.storage.extension.StonecutterWorkbench

/**
 * BD built-in workstation UIs in the storage screen work area, registered in dropdown order: crafting table, anvil, smithing table, stonecutter.
 * Their menu widgets are registered in the common BDWorkbenchWidgets.
 */
object BDWorkbenches {
    @JvmStatic
    fun register() {
        StorageWorkbenches.register(StorageWorkbenches.CRAFTING, CraftingWorkbench)
        StorageWorkbenches.register(StorageWorkbenches.ANVIL, AnvilWorkbench)
        StorageWorkbenches.register(StorageWorkbenches.SMITHING, SmithingWorkbench)
        StorageWorkbenches.register(StorageWorkbenches.STONECUTTER, StonecutterWorkbench)
    }
}
