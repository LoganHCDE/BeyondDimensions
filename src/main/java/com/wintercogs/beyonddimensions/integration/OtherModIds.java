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
     * 26.4 上可用的内置联动模块的 modid 列表，用于生成启动配置中的独立开关；其余模组有 26.4 版本后再加回来。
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
