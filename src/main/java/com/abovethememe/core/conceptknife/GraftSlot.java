package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Creative's item picker has a local cursor. Resolve both real player slots on the server. */
public record GraftSlot(int source,int target) {
    public static void encode(GraftSlot msg,FriendlyByteBuf out) {
        out.writeByte(msg.source).writeByte(msg.target);
    }

    public static GraftSlot decode(FriendlyByteBuf in) {
        return new GraftSlot(in.readUnsignedByte(),in.readUnsignedByte());
    }

    // A creative tab's visible hotbar slots and the inventory menu have different indices.
    public static int slotOf(Player player,ItemStack stack) {
        if (!stack.isEmpty()) for (Slot slot:player.inventoryMenu.slots)
            if (slot.container==player.getInventory() && slot.getItem()==stack) return slot.index;
        return -1;
    }

    // Client-only hint. A retained creative paper should go back where it came from.
    private static int preferred=-1;
    public static int pickupSlot() { return preferred; }

    public static void rememberPickup(Player player,Slot slot) {
        if (!player.level().isClientSide || !player.isCreative() || player.containerMenu==player.inventoryMenu) return;
        preferred=slotOf(player,slot.getItem());
    }

    public static boolean stage(Player player,Slot clicked,ClickAction action,ItemStack paper,ItemStack host,boolean reverse) {
        if (action!=ClickAction.SECONDARY || !player.level().isClientSide || !player.isCreative()
                || player.containerMenu==player.inventoryMenu || player.containerMenu.containerId!=0
                || !clicked.allowModification(player) || !GraftWeave.sheet(paper) || host.isEmpty()) return false;
        var cursor=player.inventoryMenu.getCarried();
        if (cursor!=(reverse ? host : paper) || clicked.getItem()!=(reverse ? paper : host)) return false;
        int fixed=slotOf(player,clicked.getItem());
        if (fixed<0) return false;
        if (!ConceptRules.special(paper) && !ConceptItemGrafting.canGraft(host,paper)
                && !(host.getItem() instanceof JsonTraitPaperItem)) return false;
        // Return the cursor to a free cell through the vanilla creative inventory listener
        // before sending slot numbers. No NBT or client-supplied crafting result on this channel.
        int original=preferred>=0 && preferred<player.inventoryMenu.slots.size()
                ? player.inventoryMenu.getSlot(preferred).getContainerSlot() : -1;
        preferred=-1;
        int free=original>=0 && original<36 && player.getInventory().getItem(original).isEmpty()
                ? original : player.getInventory().getFreeSlot();
        if (free<0) {
            player.displayClientMessage(Component.literal("背包已满，手中物品已保留。"),true);
            return true;
        }
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        player.getInventory().setItem(free,cursor);
        player.inventoryMenu.broadcastChanges();
        int placed=slotOf(player,cursor);
        if (placed>=0) ModNetwork.sendToServer(reverse ? new GraftSlot(fixed,placed) : new GraftSlot(placed,fixed));
        return true;
    }

    public void apply(ServerPlayer player) {
        var menu=player.inventoryMenu;
        if (!player.isCreative() || !player.isAlive() || player.isSpectator() || player.containerMenu!=menu
                || source==target || source<0 || target<0 || source>=menu.slots.size() || target>=menu.slots.size()) return;
        var from=menu.getSlot(source);
        var to=menu.getSlot(target);
        if (from.container!=player.getInventory() || to.container!=player.getInventory()
                || !from.allowModification(player) || !to.allowModification(player) || !to.hasItem()) return;
        var paper=from.getItem();
        if (!GraftWeave.sheet(paper)) return;
        var item=(JsonTraitPaperItem)paper.getItem();
        if (item.overrideStackedOnOther(paper,to,ClickAction.SECONDARY,player)) {
            if (paper.isEmpty()) from.set(ItemStack.EMPTY);
            menu.broadcastChanges();
        }
    }
}
