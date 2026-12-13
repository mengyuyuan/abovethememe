package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** Alex's Mobs stores overflow loot in a ghostly pickaxe's nine internal slots.
 * A shared block can have multiple miners. Keep their queues separate and out of
 * transferable papers, stack projections and owner/client updates. The original
 * pickaxe still performs storage, overflow, broken-tool drops and delivery. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ToolCargo {
    private static final ResourceLocation GHOST = ResourceLocation.fromNamespaceAndPath("alexsmobs","ghostly_pickaxe");
    private static final String KEY = "abovethememe:ghostly_pick_drops";
    private static final String ITEMS = "Items";
    private ToolCargo() {}

    static void mine(ItemStack tool, Level level, BlockState state, BlockPos pos, Player player) {
        if (!(player instanceof ServerPlayer) || !GHOST.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(tool.getItem()))) {
            tool.mineBlock(level,state,pos,player);
            return;
        }
        attach(player,tool);
        try {
            tool.mineBlock(level,state,pos,player);
        } finally {
            detach(player,tool);
        }
    }

    private static void attach(Player player, ItemStack tool) {
        CompoundTag data = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (data.contains(KEY,Tag.TAG_LIST)) {
            StackData.getOrCreateTag(tool).put(ITEMS,data.getList(KEY,Tag.TAG_COMPOUND));
            data.remove(KEY);
        }
    }

    private static void detach(Player player, ItemStack tool) {
        if (tool.isEmpty() || !StackData.hasTag(tool)) return; // the real damageItem already dropped its cargo
        var tag = StackData.getTag(tool);
        var items = tag.getList(ITEMS,Tag.TAG_COMPOUND);
        tag.remove(ITEMS);
        if (items.isEmpty()) return;
        var root = player.getPersistentData();
        var data = root.getCompound(Player.PERSISTED_NBT_TAG);
        data.put(KEY,items);
        root.put(Player.PERSISTED_NBT_TAG,data);
    }

    @SubscribeEvent
    public static void returnDrops(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        if (!(Port.living(event) instanceof ServerPlayer owner) || owner.tickCount % 3 != 0 || !owner.isAlive()) return;
        var root = owner.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG) || !root.getCompound(Player.PERSISTED_NBT_TAG).contains(KEY)) return;
        if (!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(GHOST)) return;
        var tool = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(GHOST).orElse(null));
        attach(owner,tool);
        try {
            tool.inventoryTick(owner.level(),owner,owner.getInventory().selected,true);
        } finally {
            detach(owner,tool);
        }
    }
}
