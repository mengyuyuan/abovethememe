package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

import static com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI;

/** Uses the equipped stack at cast time. The skill list itself never contains machine inventory data. */
final class MachineActivation {
    static final String EQUIPPED = "equipped_machine", PERSONAL = "personal_machine", OPEN = "equipped_console";
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    private MachineActivation() {}

    static void append(Player player, Set<String> skills) {
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.getCount() != 1 || !StackData.hasTag(stack)) continue;
            var paper = ConceptItemGrafting.getGraftedBlockUiPaperTag(stack);
            if (paper == null) continue;
            String label = paper.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL).replace('|',' ');
            skills.add(OPEN + "|" + slot.getName() + "|打开·" + label + " (" + stack.getHoverName().getString() + ")");
            if (MachineDispenser.supports(paper)) skills.add(EQUIPPED + "|" + slot.getName() + "|触发·" + label);
        }
        if (player.getPersistentData().contains(TAG_PLAYER_GRAFTED_UI)) {
            CompoundTag paper = player.getPersistentData().getCompound(TAG_PLAYER_GRAFTED_UI);
            if (MachineDispenser.supports(paper)) skills.add(PERSONAL + "|" +
                    paper.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID) + "|触发·自身发射机构");
        }
    }

    static boolean cast(ServerPlayer player, String action, String param) {
        if (!player.isAlive() || player.isSpectator()) return false;
        if (PERSONAL.equals(action)) {
            var paper = player.getPersistentData().getCompound(TAG_PLAYER_GRAFTED_UI);
            if (!param.equals(paper.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID))
                    || BlockUiGraftManager.isPortableOpen(player) || !MachineDispenser.supports(paper)) return false;
            return MachineDispenser.firePortable(player,paper,nbt -> paper.put(JsonTraitPaperItem.TAG_UI_BE_NBT,nbt.copy()));
        }
        for (EquipmentSlot slot : SLOTS) {
            if (!slot.getName().equals(param)) continue;
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.getCount() != 1 || BlockUiGraftManager.isPortableOpen(stack)) return false;
            var paper = ConceptItemGrafting.getGraftedBlockUiPaperTag(stack);
            if (paper == null) return false;
            if (OPEN.equals(action))
                return BlockUiGraftManager.openPortableItemUi(player.serverLevel(),player,stack,paper);
            return EQUIPPED.equals(action) && MachineDispenser.supports(paper)
                    && MachineDispenser.firePortable(player,paper,nbt -> {
                        ConceptItemGrafting.updateGraftedBlockUiBeNbt(stack,nbt);
                        player.getInventory().setChanged();
                    });
        }
        return false;
    }
}
