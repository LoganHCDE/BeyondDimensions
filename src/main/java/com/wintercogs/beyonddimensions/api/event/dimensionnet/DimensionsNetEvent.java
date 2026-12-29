package com.wintercogs.beyonddimensions.api.event.dimensionnet;

import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.data.NetDataType;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;

import java.util.*;

/**
 * Dimensional network events
 */
public abstract class DimensionsNetEvent extends MutableEvent
{
    private final DimensionsNet net;

    public DimensionsNetEvent(DimensionsNet net)
    {
        this.net = net;
    }

    public DimensionsNet getNet()
    {
        return net;
    }

    /**
     * Dimensional network creation event, sent after the network is created and initialized
     * <p>
     * For example, add initial resources or adjust initial network capacity here...
     */
    public static class Created extends DimensionsNetEvent
    {
        public static final EventBus<Created> BUS = EventBus.create(Created.class);

        public Created(DimensionsNet net)
        {
            super(net);
        }
    }

    /**
     * Dimensional network destruction event, sent after the network is destroyed
     * <p>
     * For example, compensate players with resources here...
     */
    public static class Destroyed extends MutableEvent
    {
        public static final EventBus<Destroyed> BUS = EventBus.create(Destroyed.class);

        /**
         * Original id of the destroyed network, which cannot subsequently be obtained by this id
         */
        private final int destroyedId;

        /**
         * Custom name of the destroyed network, empty if unnamed and never null
         */
        private final String netName;

        /**
         * Storage contents of the destroyed network
         */
        private final List<KeyAmount> destroyedStorage;

        /**
         * Owner of the destroyed network
         */
        private final UUID owner;

        /**
         * Administrators of the destroyed network, including the owner
         */
        private final Set<UUID> managers;

        /**
         * Members of the destroyed network, including administrators and the owner
         */
        private final Set<UUID> members;

        /**
         * Attached data of the destroyed network
         */
        private final Map<NetDataType<?>, Object> data;

        public Destroyed(int destroyedId, String netName, List<KeyAmount> destroyedStorage, UUID owner, Set<UUID> managers, Set<UUID> members)
        {
            this(destroyedId, netName, destroyedStorage, owner, managers, members, Map.of());
        }

        public Destroyed(int destroyedId, String netName, List<KeyAmount> destroyedStorage, UUID owner, Set<UUID> managers, Set<UUID> members,
                         Map<NetDataType<?>, Object> data)
        {
            this.destroyedId = destroyedId;
            this.netName = netName;
            this.destroyedStorage = destroyedStorage;
            this.owner = owner;
            this.managers = managers;
            this.members = members;
            this.data = data;
        }

        /**
         * Value of this attached data type on the destroyed network, for example to return items in it
         */
        @SuppressWarnings("unchecked")
        public <T> Optional<T> getData(NetDataType<T> type)
        {
            return Optional.ofNullable((T) data.get(type));
        }

        public int getDestroyedId()
        {
            return destroyedId;
        }

        public String getNetName()
        {
            return netName;
        }

        public List<KeyAmount> getDestroyedStorage()
        {
            return destroyedStorage;
        }

        public UUID getOwner()
        {
            return owner;
        }

        public Set<UUID> getManagers()
        {
            return managers;
        }

        public Set<UUID> getMembers()
        {
            return members;
        }
    }

    /**
     * Event describing a change of network ownership
     * <p>
     * Only describes changes within one network. A network merge destroys a network; check the {@link Destroyed} event
     */
    public static class OwnerChanged extends DimensionsNetEvent
    {
        public static final EventBus<OwnerChanged> BUS = EventBus.create(OwnerChanged.class);

        private final UUID beforeOwner;
        private final UUID afterOwner;

        public OwnerChanged(DimensionsNet net, UUID beforeOwner, UUID afterOwner)
        {
            super(net);
            this.beforeOwner = beforeOwner;
            this.afterOwner = afterOwner;
        }

        public UUID getBeforeOwner()
        {
            return beforeOwner;
        }

        public UUID getAfterOwner()
        {
            return afterOwner;
        }
    }

    /**
     * States describing changes other than ownership
     */
    public enum MemberChangeState
    {
        // Join, leave, kick
        JOINED_AS_MEMBER,
        JOINED_AS_MANAGER,
        LEFT_AS_MEMBER,
        LEFT_AS_MANAGER,
        KICKED_AS_MEMBER,
        KICKED_AS_MANAGER,

        // Permission change
        PROMOTED_TO_MANAGER,
        DEMOTED_TO_MEMBER,
    }

    /**
     * Event describing a change other than ownership
     */
    public static class MemberChanged extends DimensionsNetEvent
    {
        public static final EventBus<MemberChanged> BUS = EventBus.create(MemberChanged.class);

        private final UUID changedPlayer;
        private final MemberChangeState changeState;

        public MemberChanged(DimensionsNet net, UUID changedPlayer, MemberChangeState changeState)
        {
            super(net);
            this.changedPlayer = changedPlayer;
            this.changeState = changeState;
        }

        public UUID getChangedPlayer()
        {
            return changedPlayer;
        }

        public MemberChangeState getChangeState()
        {
            return changeState;
        }
    }
}
