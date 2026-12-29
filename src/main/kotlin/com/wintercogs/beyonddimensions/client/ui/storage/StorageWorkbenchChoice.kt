package com.wintercogs.beyonddimensions.client.ui.storage

import com.wintercogs.beyonddimensions.Config
import com.wintercogs.beyonddimensions.config.ClientConfigRuntime
import net.minecraft.resources.Identifier

/** Player-selected workstation and work area visibility, shared across storage screens and written to client config */
object StorageWorkbenchChoice {
    @JvmStatic
    fun select(id: String) {
        if (id == ClientConfigRuntime.storageWorkbench) return
        ClientConfigRuntime.storageWorkbench = id
        Config.INSTANCE.clientConfig.STORAGE_WORKBENCH.set(id)
        Config.INSTANCE.clientConfig.STORAGE_WORKBENCH.save()
    }

    @JvmStatic
    fun show(shown: Boolean) {
        if (shown == ClientConfigRuntime.storageWorkbenchShown) return
        ClientConfigRuntime.storageWorkbenchShown = shown
        Config.INSTANCE.clientConfig.STORAGE_WORKBENCH_SHOWN.set(shown)
        Config.INSTANCE.clientConfig.STORAGE_WORKBENCH_SHOWN.save()
    }

    /** Called after a recipe viewer fills a recipe into a workstation: select it and open the work area so the player can see the inputs. */
    @JvmStatic
    fun reveal(workbench: Identifier) {
        select(workbench.toString())
        show(true)
    }
}
