package com.wintercogs.beyonddimensions.integration.module.mekanism.storage;

import com.wintercogs.beyonddimensions.api.capability.helper.unordered.ResourceUnifiedStorageHandler;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import mekanism.api.chemical.ChemicalResource;
import mekanism.api.chemical.ChemicalStack;

/**
 * Chemical view of {@link UnifiedStorage}; see {@link ResourceUnifiedStorageHandler} for rules
 */
public class ChemicalUnifiedStorageHandler extends ResourceUnifiedStorageHandler<ChemicalResource>
{
    public ChemicalUnifiedStorageHandler(UnifiedStorage storage)
    {
        super(storage, ChemicalStackKey.ID, ChemicalResource.EMPTY);
    }

    @Override
    protected ChemicalStackKey toKey(ChemicalResource resource)
    {
        return new ChemicalStackKey(resource.toStack(1));
    }

    @Override
    protected ChemicalResource toResource(Object stack)
    {
        return stack instanceof ChemicalStack chemical && !chemical.isEmpty() ? ChemicalResource.of(chemical) : ChemicalResource.EMPTY;
    }
}
