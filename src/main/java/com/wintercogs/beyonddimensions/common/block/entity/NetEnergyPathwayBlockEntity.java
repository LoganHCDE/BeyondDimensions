package com.wintercogs.beyonddimensions.common.block.entity;

import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.energy.EmptyEnergyStorage;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.Capability;
import com.wintercogs.beyonddimensions.api.capability.helper.unordered.EnergyUnifiedStorageHandler;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.common.init.BDBlockEntities;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.init.BDMachineTypes;
import com.wintercogs.beyonddimensions.common.machine.MachineSides;
import com.wintercogs.beyonddimensions.common.machine.setting.PopMode;
import com.wintercogs.beyonddimensions.common.machine.setting.SideMode;
import com.wintercogs.beyonddimensions.common.menu.NetEnergyMenu;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NetEnergyPathwayBlockEntity extends BaseMachineBlockEntity implements MenuProvider
{

    private final Direction[] directions = Direction.values();

    public NetEnergyPathwayBlockEntity(BlockPos pos, BlockState blockState)
    {
        super(BDBlockEntities.NET_ENERGY_PATHWAY_BLOCK_ENTITY.get(), pos, blockState);
    }

    @Override
    protected @Nullable Object createHandler(Capability<?> type, @Nullable Direction side)
    {
        return type == ForgeCapabilities.ENERGY ? energyFor(side) : null;
    }

    // 按面限制存取，禁用的面没有能力。开启主动弹出后，会被推送的面不再接收：推出去的能量不能从同一面流回网络
    private @Nullable IEnergyStorage energyFor(@Nullable Direction side)
    {
        SideMode mode = MachineSides.mode(this, side);
        if (mode == SideMode.NONE)
            return null;
        DimensionsNet net = getNetId() < 0 ? null : getNet();
        if (net == null)
            return EmptyEnergyStorage.INSTANCE;
        boolean receives = mode.allowsInput() && !(mode.allowsOutput() && getPopMode() == PopMode.OPEN);
        return new EnergyUnifiedStorageHandler(net.getUnifiedStorage(), receives, mode.allowsOutput());
    }

    @Override
    public MachineType machineType()
    {
        return BDMachineTypes.NET_ENERGY_PATHWAY.get();
    }

    public PopMode getPopMode()
    {
        return setting(BDMachineSettings.POP.get());
    }

    public void setPopMode(PopMode newMode)
    {
        setSetting(BDMachineSettings.POP.get(), newMode);
    }

    // 面配置与主动弹出决定对外暴露的能量能力
    @Override
    protected void onSettingsChanged()
    {
        super.onSettingsChanged();
        invalidateCapabilities();
    }

    @Override
    public boolean shouldWork()
    {
        return super.shouldWork() && getNet() != null;
    }

    @Override
    public int getTicksPerWork()
    {
        return 1;
    }

    @Override
    public void workContent()
    {
        super.workContent();
        if (getPopMode() == PopMode.OPEN)
        {
            popEnergy();
        }
    }

    // 向 target 送入能量，返回它接收的数量
    private static int send(IEnergyStorage target, long amount, boolean simulate)
    {
        return target.receiveEnergy(BDMath.clampLongToInt(amount), simulate);
    }

    private void popEnergy()
    {
        DimensionsNet net = getNet();

        if (net == null || level == null)
        {
            return;
        }


        for (Direction dir : directions)
        {
            // 只送往允许输出的面
            if (!MachineSides.mode(this, dir).allowsOutput())
                continue;
            BlockPos targetPos = this.getBlockPos().relative(dir);
            BlockEntity neighbor = level.getBlockEntity(targetPos);
            if (neighbor != null && !(neighbor instanceof NetedBlockEntity))
            {
                IEnergyStorage otherStorage = CapabilityHelper.find(level, targetPos, ForgeCapabilities.ENERGY, dir.getOpposite());
                if (otherStorage != null)
                {
                    // 先模拟网络能给多少、对方能收多少，再只取出收得下的能量
                    net.getUnifiedStorage().extractInto(EnergyStackKey.INSTANCE, Integer.MAX_VALUE, false,
                            offer -> send(otherStorage, offer.amount(), true),
                            taken -> taken.amount() - send(otherStorage, taken.amount(), false));
                }
            }
        }
    }

    @Override
    public @NotNull Component getDisplayName()
    {
        return Component.translatable("menu.title.beyonddimensions.net_energy_menu");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, Player player)
    {
        return new NetEnergyMenu(containerId, player.getInventory(), this);
    }

}
