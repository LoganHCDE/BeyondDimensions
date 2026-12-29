package com.wintercogs.beyonddimensions.common.machine.setting;

/**
 * Destination of collected items: one place only, or a second place for what does not fit in the first
 */
public enum PickupTarget
{
    NETWORK_ONLY,
    NETWORK_FIRST,
    INVENTORY_FIRST,
    INVENTORY_ONLY;

    /**
     * Whether to send to the network first
     */
    public boolean prefersNetwork()
    {
        return this == NETWORK_ONLY || this == NETWORK_FIRST;
    }

    /**
     * Destination after swapping network and inventory while retaining only or first; the magnet sends exception items here
     */
    public PickupTarget opposite()
    {
        return switch (this)
        {
            case NETWORK_ONLY -> INVENTORY_ONLY;
            case NETWORK_FIRST -> INVENTORY_FIRST;
            case INVENTORY_FIRST -> NETWORK_FIRST;
            case INVENTORY_ONLY -> NETWORK_ONLY;
        };
    }
}
