package com.wintercogs.beyonddimensions.integration;

import java.util.List;

public final class OtherModIds
{
    public static final String AE2 = "ae2";
    public static final String JEI = "jei";
    public static final String JADE = "jade";
    public static final String TRINKETS = "trinkets";
    public static final String JE_CHARACTERS = "jecharacters";

    /**
     * modid list of built-in integration modules available on 26.4, used to generate individual startup switches; add other mods back when they have 26.4 versions.
     */
    public static final List<String> ALL_MODULES = List.of(
            TRINKETS,
            JEI,
            JADE
    );

    private OtherModIds()
    {
    }
}
