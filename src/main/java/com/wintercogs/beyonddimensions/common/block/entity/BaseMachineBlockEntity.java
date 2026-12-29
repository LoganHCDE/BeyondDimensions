package com.wintercogs.beyonddimensions.common.block.entity;

import com.wintercogs.beyonddimensions.api.machine.Machine;
import com.wintercogs.beyonddimensions.api.machine.MachineSetting;
import com.wintercogs.beyonddimensions.api.machine.MachineSettings;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.item.MatterCompressionBall;
import com.wintercogs.beyonddimensions.common.machine.BaseMachine;
import com.wintercogs.beyonddimensions.common.machine.setting.RedStoneControlMode;
import com.wintercogs.beyonddimensions.util.BDSaveData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.NotNull;

/**
 * Machine block: step timing and redstone control. Settings are saved by machine type ({@link Machine}) and accessed through it by cards and the settings page.
 */
public abstract class BaseMachineBlockEntity extends NetedBlockEntity implements BaseMachine, Machine
{
    public BaseMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState)
    {
        super(type, pos, blockState);
    }

    private MachineSettings settings = MachineSettings.EMPTY;
    public int stepTick = 0;

    public static void tick(Level level, BlockPos pos, BlockState state, BaseMachineBlockEntity blockEntity)
    {
        if (level.isClientSide())
            return;

        blockEntity.working();
    }

    @Override
    public MachineSettings settings()
    {
        return settings;
    }

    @Override
    public void setSettings(MachineSettings settings)
    {
        if (this.settings.equals(settings))
            return;
        this.settings = settings;
        onSettingsChanged();
    }

    /**
     * Return resources rejected by the other side to the original slot, then other slots and the network in turn; drop them in place if none can hold them.
     */
    protected final void giveBack(StackHandler slots, int from, IStackKey<?> key, long amount)
    {
        KeyAmount left = slots.insert(from, key, amount, false);
        if (!left.isEmpty())
            left = slots.insert(key, left.amount(), false);
        if (!left.isEmpty() && getNet() != null)
            left = getNet().getUnifiedStorage().insert(key, left.amount(), false);
        dropLeftover(key, left.amount());
    }

    /**
     * During transfer, resources neither side can accept must be dropped at the block in a matter orb, not discarded
     */
    protected final void dropLeftover(IStackKey<?> key, long amount)
    {
        if (!(level instanceof ServerLevel serverLevel) || amount <= 0L)
            return;
        // Do not use Block.popResource: it drops nothing when the block drops game rule is disabled
        ItemEntity dropped = new ItemEntity(serverLevel, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, MatterCompressionBall.holding(key, amount));
        dropped.setDefaultPickUpDelay();
        serverLevel.addFreshEntity(dropped);
    }

    /**
     * Mark for saving after settings change; subclasses can add work such as refreshing capabilities
     */
    protected void onSettingsChanged()
    {
        setChanged();
    }

    @Override
    public RedStoneControlMode getControlMode()
    {
        return machineType().has(BDMachineSettings.REDSTONE.get()) ? setting(BDMachineSettings.REDSTONE.get()) : RedStoneControlMode.IGNORE;
    }

    public void setControlMode(RedStoneControlMode controlMode)
    {
        setSetting(BDMachineSettings.REDSTONE.get(), controlMode);
    }

    @Override
    public boolean hasRedStoneSignal()
    {
        return level.getBestNeighborSignal(worldPosition) > 0;
    }

    @Override
    public int getStepTick()
    {
        return stepTick;
    }

    @Override
    public void setStepTick(int newTick)
    {
        this.stepTick = newTick;
    }

    @Override
    protected void loadAdditional(@NotNull ValueInput input)
    {
        super.loadAdditional(input);
        this.settings = readSettings(machineType(), BDSaveData.whole(input));
        dropCapabilities(); // Side configuration may have changed.
        this.stepTick = input.getIntOr("step_tick", 0);
    }

    @Override
    protected void saveAdditional(@NotNull ValueOutput output)
    {
        super.saveAdditional(output);
        output.store(SETTINGS, CompoundTag.CODEC, settings.toTag());
        output.putInt("step_tick", stepTick);
    }

    /**
     * Read machine settings: new saves use settings; legacy saves use the legacy formats registered for each setting
     */
    public static MachineSettings readSettings(MachineType type, CompoundTag tag)
    {
        if (tag.get(SETTINGS) instanceof CompoundTag)
            return MachineSettings.fromTag(tag.getCompoundOrEmpty(SETTINGS));
        MachineSettings legacy = MachineSettings.EMPTY;
        for (MachineType.Entry<?> entry : type.settings())
            legacy = readLegacy(entry.setting(), tag, legacy);
        return legacy;
    }

    private static <T> MachineSettings readLegacy(MachineSetting<T> setting, CompoundTag tag, MachineSettings into)
    {
        return setting.readLegacy(tag).map(value -> into.with(setting, value)).orElse(into);
    }
}
