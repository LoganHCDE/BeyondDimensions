package com.wintercogs.beyonddimensions.common.menu.machine;

import com.wintercogs.beyonddimensions.api.machine.Machine;
import org.jetbrains.annotations.Nullable;

/**
 * Menu with a machine settings page: {@link MachineSettingsSync} handles settings synchronization and changes
 */
public interface MachineMenu
{
    /**
     * Server: machine operated by the menu, or null if the machine no longer exists
     */
    @Nullable Machine machine();

    /**
     * Client: synchronized settings
     */
    MachineSettingsSync.Mirror machineSettings();
}
