package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;

import java.util.List;
import java.util.Optional;

public final class BDAttachments
{
    // 玩家留在工作台里的物品与工作台的偏好，死亡后随玩家保留。早先只有合成格，存档里沿用这个 ID
    public static final AttachmentType<PlayerWorkbenches> WORKBENCHES = AttachmentRegistry.create(
            BeyondDimensions.makeId("crafting_grid"),
            builder -> builder.persistent(PlayerWorkbenches.CODEC).initializer(PlayerWorkbenches::new).copyOnDeath()
    );

    private BDAttachments()
    {
    }

    /**
     * Fabric 自己的数据里还没有工作台时，从 NeoForge 或 Forge 存下的数据里读取
     */
    public static void readOtherLoaders(ServerPlayer player, ValueInput input)
    {
        if (player.hasAttached(WORKBENCHES))
            return;
        for (String loader : List.of("neoforge:attachments", "ForgeCaps"))
        {
            Optional<ValueInput> saved = input.child(loader).flatMap(data -> data.child(WORKBENCHES.identifier().toString()));
            if (saved.isPresent())
            {
                player.getAttachedOrCreate(WORKBENCHES).deserialize(saved.get());
                return;
            }
        }
    }

    /**
     * 载入这个类即完成注册
     */
    public static void init()
    {
    }
}
