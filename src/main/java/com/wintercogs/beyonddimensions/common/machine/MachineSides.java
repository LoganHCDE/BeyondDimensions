package com.wintercogs.beyonddimensions.common.machine;

import com.wintercogs.beyonddimensions.api.machine.Machine;
import com.wintercogs.beyonddimensions.api.machine.MachineSetting;
import com.wintercogs.beyonddimensions.api.machine.MachineSettings;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.common.block.orientation.FacingRule;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.machine.setting.SideMode;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Machine side configuration: one {@link SideMode} setting for each of six sides relative to the front, plus active ejection ({@link BDMachineSettings#POP}).
 * A machine has side configuration only if its type lists all six sides. The settings page shows a diagram; sides follow block orientation, see {@link FacingRule}.
 */
public final class MachineSides
{
    private static final RelativeSide[] SIDES = RelativeSide.values();

    private MachineSides()
    {
    }

    public static MachineSetting<SideMode> face(RelativeSide side)
    {
        return BDMachineSettings.side(side).get();
    }

    public static boolean isFace(MachineSetting<?> setting)
    {
        for (RelativeSide side : SIDES)
            if (face(side) == setting)
                return true;
        return false;
    }

    public static boolean hasSides(MachineType type)
    {
        for (RelativeSide side : SIDES)
            if (!type.has(face(side)))
                return false;
        return true;
    }

    /**
     * Whether this setting belongs to side configuration: six sides and active ejection for machines with side configuration
     */
    public static boolean isSideSetting(MachineType type, MachineSetting<?> setting)
    {
        return (isFace(setting) || setting == BDMachineSettings.POP.get()) && hasSides(type);
    }

    /**
     * Input and output for the side facing side; access without a side (side is null) is unrestricted
     */
    public static <T extends BlockEntity & Machine> SideMode mode(T machine, @Nullable Direction side)
    {
        if (side == null)
            return SideMode.BOTH;
        return machine.setting(face(RelativeSide.of(FacingRule.orientation(machine.getBlockState()), side)));
    }

    /**
     * A structure placed this block mirrored. Its block state only stores the new front and top, so swap the left and right settings here.
     */
    public static void structurePlaced(BlockEntity placed, Mirror mirror)
    {
        if (mirror != Mirror.NONE && placed instanceof Machine machine && hasSides(machine.machineType()))
            machine.setSettings(mirrored(machine));
    }

    /**
     * Settings after mirroring a machine: left and right swap and remain connected to the original neighboring blocks
     */
    public static MachineSettings mirrored(Machine machine)
    {
        SideMode left = machine.setting(face(RelativeSide.LEFT));
        SideMode right = machine.setting(face(RelativeSide.RIGHT));
        return machine.settings().with(face(RelativeSide.LEFT), right).with(face(RelativeSide.RIGHT), left);
    }
}
