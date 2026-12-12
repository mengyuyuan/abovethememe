package com.abovethememe.core.conceptknife;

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
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Alex's Mobs stores overflow loot in a ghostly pickaxe's nine internal slots.
 * A shared block can have multiple miners. Keep their queues separate and out of
 * transferable papers, stack projections and owner/client updates. The original
 * pickaxe still performs storage, overflow, broken-tool drops and delivery. */
@Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ToolCargo {
    private static final ResourceLocation GHOST = new ResourceLocation("alexsmobs","ghostly_pickaxe");
    private static final String KEY = "abovethememe:ghostly_pick_drops";
    private static final String ITEMS = "Items";
    private ToolCargo() {}

    static void mine(ItemStack tool, Level level, BlockState state, BlockPos pos, Player player) {
        if (!(player instanceof ServerPlayer) || !GHOST.equals(ForgeRegistries.ITEMS.getKey(tool.getItem()))) {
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
            tool.getOrCreateTag().put(ITEMS,data.getList(KEY,Tag.TAG_COMPOUND));
            data.remove(KEY);
        }
    }

    private static void detach(Player player, ItemStack tool) {
        if (tool.isEmpty() || !tool.hasTag()) return; // the real damageItem already dropped its cargo
        var tag = tool.getTag();
        var items = tag.getList(ITEMS,Tag.TAG_COMPOUND);
        tag.remove(ITEMS);
        if (items.isEmpty()) return;
        var root = player.getPersistentData();
        var data = root.getCompound(Player.PERSISTED_NBT_TAG);
        data.put(KEY,items);
        root.put(Player.PERSISTED_NBT_TAG,data);
    }

    @SubscribeEvent
    public static void returnDrops(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer owner) || owner.tickCount % 3 != 0 || !owner.isAlive()) return;
        var root = owner.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG) || !root.getCompound(Player.PERSISTED_NBT_TAG).contains(KEY)) return;
        if (!ForgeRegistries.ITEMS.containsKey(GHOST)) return;
        var tool = new ItemStack(ForgeRegistries.ITEMS.getValue(GHOST));
        attach(owner,tool);
        try {
            tool.inventoryTick(owner.level(),owner,owner.getInventory().selected,true);
        } finally {
            detach(owner,tool);
        }
    }
}
