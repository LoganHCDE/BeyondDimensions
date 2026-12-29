package com.wintercogs.beyonddimensions.integration.module.rs;


import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.wintercogs.beyonddimensions.integration.module.rs.storage.BD_RSExternalStorageProviderFactory;

public class BDRSPlugin
{
    private static final RefinedStorageApi api = RefinedStorageApi.INSTANCE;

    public static void register()
    {
        // For RS storage components, there appears to be no way to push changes not initiated by RS back to RS without modifying the mod itself
        // Therefore use external storage compatibility; RS periodically scans external storage to update items
        // Internal caching and incremental updates reduce key conversion costs where possible
        // The periodic RS scan still adds overhead
        // Even so, performance is many times better than directly scanning a normal container
        api.addExternalStorageProviderFactory(new BD_RSExternalStorageProviderFactory());
    }
}
