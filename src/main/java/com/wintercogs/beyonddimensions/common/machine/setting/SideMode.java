package com.wintercogs.beyonddimensions.common.machine.setting;

/**
 * Input and output of a machine side: whether neighbors can insert or extract; active ejection sends only to extractable sides.
 * Disabled sides allow neither insertion nor extraction and expose no capability to neighbors.
 */
public enum SideMode
{
    INPUT(true, false),
    OUTPUT(false, true),
    BOTH(true, true),
    NONE(false, false);

    private final boolean input;
    private final boolean output;

    SideMode(boolean input, boolean output)
    {
        this.input = input;
        this.output = output;
    }

    /**
     * Whether neighboring blocks can insert through this side
     */
    public boolean allowsInput()
    {
        return input;
    }

    /**
     * Whether neighboring blocks can extract through this side and whether active ejection can send to it
     */
    public boolean allowsOutput()
    {
        return output;
    }
}
