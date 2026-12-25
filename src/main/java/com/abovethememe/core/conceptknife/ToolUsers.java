package com.abovethememe.core.conceptknife;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Automatic harvest ticks lack a player. Remember the last operator only while the machine is loaded. */
public final class ToolUsers {
    private static final Map<BlockEntity, UUID> OPERATORS = new WeakHashMap<>();

    private ToolUsers() {}

    static void use(Level level, BlockPos pos, Player user) {
        if (!(level instanceof ServerLevel) || !(user instanceof ServerPlayer)
                || !level.getBlockState(pos).getBlock().getClass().getName().startsWith("net.darkhax.botanypots.")) return;
        BlockEntity pot = level.getBlockEntity(pos);
        if (pot != null) OPERATORS.put(pot, user.getUUID());
    }

    /** Only the calculation sees a copy. Do not change the pot slot, hand, loot tool or durability. */
    public static ItemStack harvest(Object context, Level level, ItemStack tool) {
        if (!(level instanceof ServerLevel server) || !server.getServer().isSameThread()) return tool;
        try {
            if (context.getClass().getMethod("getPlayer").invoke(context) instanceof ServerPlayer player)
                return LivingAttributes.tool(player,tool);
            if (!OPERATORS.isEmpty() && context.getClass().getMethod("pot").invoke(context) instanceof BlockEntity pot) {
                var id = OPERATORS.get(pot);
                if (id != null && server.getPlayerByUUID(id) instanceof ServerPlayer player)
                    return LivingAttributes.tool(player,tool);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError incompatible) {
            // Display-only and older contexts may not have a pot.
        }
        return tool;
    }
}
