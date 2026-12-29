package com.wintercogs.beyonddimensions.config;

import com.wintercogs.beyonddimensions.common.menu.widget.StorageSort;

public final class ClientConfigRuntime
{
    private ClientConfigRuntime()
    {
    }

    public static volatile boolean disableMultiNetworkSwitching = false;
    public static volatile boolean screenTransitions = true;

    // Storage screen
    public static volatile StorageSort storageSort = StorageSort.NAME;
    public static volatile boolean storageUseSecondarySort = true;
    public static volatile StorageSort storageSecondarySort = StorageSort.INSERTED_TIME;
    public static volatile boolean storageReverse = false;
    public static volatile int storageRows = 5;
    public static volatile int storageColumns = 9;
    public static volatile int storageUiScale = 0;
    public static volatile int storageAutoMinRows = 3;
    public static volatile boolean storageKeepSearch = false;
    public static volatile String storageSearch = "";
    public static volatile boolean storageRightClickMenu = false;
    public static volatile boolean storageDropKey = true;
    public static volatile String storageWorkbench = "beyonddimensions:crafting";
    public static volatile boolean storageWorkbenchShown = true;

    // Crafting area
    public static volatile boolean craftingReturnToStorage = false;
    public static volatile boolean craftingKeepGrid = false;

    // Recipe viewer
    public static volatile boolean recipeViewerSyncSearch = true;
}
