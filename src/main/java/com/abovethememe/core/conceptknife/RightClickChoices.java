package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Deferred graft. No stack, menu contents or authority to pick an arbitrary target crosses the wire. */
public final class RightClickChoices {
    private RightClickChoices() {}

    private record Offer(String token,WeakReference<AbstractContainerMenu> menu,int index,boolean reverse,int drop,int stored,
                         ItemStack host,ItemStack paper,String key,String label) {}
    private static final WeakHashMap<ServerPlayer,Offer> offers=new WeakHashMap<>();

    public static boolean preview(Player player,Slot slot,ItemStack host,ItemStack paper,boolean reverse) {
        return preview(player,slot,host,paper,reverse,-1);
    }

    static boolean previewDrop(ServerPlayer player,net.minecraft.world.entity.item.ItemEntity drop,ItemStack paper) {
        return preview(player,null,drop.getItem(),paper,false,drop.getId());
    }

    private static boolean preview(Player player,Slot slot,ItemStack host,ItemStack paper,boolean reverse,int drop) {
        String key=RightClickBinding.conflict(host,paper);
        if (key.isEmpty()) return false;
        if (!(player instanceof ServerPlayer sp)) return true;
        var menu=sp.containerMenu;
        String token=UUID.randomUUID().toString();
        boolean addingMenu=RightClickBinding.menuPaper(ConceptRules.data(paper));
        var action=addingMenu ? host : paper;
        String label=RightClickBinding.label(key,action);
        if ("relay".equals(key)) {
            var data=ConceptRules.data(action);
            if (!data.hasUUID(ActionRoutes.TICKET)) return true;
            var route=ActionRoutes.book(sp.serverLevel()).get(data.getUUID(ActionRoutes.TICKET),
                    addingMenu ? ActionBook.ITEM : ActionBook.PAPER);
            if (route==null) return true;
            if (!addingMenu && !route.piston() && host.getItem()==ItemPowerActivation.source(route.source)) return false;
            label=route.title();
        }
        var ui=addingMenu ? ConceptRules.data(paper) : ConceptItemGrafting.getGraftedBlockUiPaperTag(host);
        String title=ui==null ? "" : ui.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL);
        int index=slot==null ? -1 : slot.index;
        int stored=sp.isCreative() && slot!=null && !reverse && menu==sp.inventoryMenu && menu.getCarried()!=paper
                ? GraftSlot.slotOf(sp,paper) : -1;
        offers.put(sp,new Offer(token,new WeakReference<>(menu),index,reverse,drop,stored,host.copy(),paper.copy(),key,label));
        var entry=new TraitEntry(KIND_RULE,addingMenu ? 1 : 0,token,label,title.isBlank() ? "随身界面" : title,false);
        ModNetwork.sendToPlayer(sp,new OpenTraitSeverScreenPacket(MODE_CLICK_CHOICE,menu.containerId,BlockPos.ZERO,
                ItemStack.EMPTY,host.getHoverName().getString(),"abovethememe",0,0,0,0,List.of(entry)));
        return true;
    }

    static String pending(ServerPlayer who) {
        var offer=offers.get(who);
        return offer==null ? "" : offer.token;
    }

    static void respond(ServerPlayer who,SeverTraitRequestPacket request) {
        var offer=offers.get(who);
        if (offer==null || request.actionKind()!=KIND_RULE || !offer.token.equals(request.strParam())) return;
        offers.remove(who);
        int mode=request.intParam();
        if (mode<RightClickBinding.KEY || mode>RightClickBinding.BOTH) return;
        var menu=who.containerMenu;
        if (menu!=offer.menu.get() || menu.containerId!=request.entityId() || !menu.stillValid(who)
                || !who.isAlive() || who.isSpectator() || offer.index>=menu.slots.size()) return;
        if (offer.drop>=0) {
            var drop=PaperDrop.target(who,offer.drop);
            var paper=who.getMainHandItem();
            if (drop!=null && ItemStack.matches(drop.getItem(),offer.host) && ItemStack.matches(paper,offer.paper)
                    && offer.key.equals(RightClickBinding.conflict(drop.getItem(),paper)))
                PaperDrop.attach(who,drop,paper,offer.key,mode,offer.label);
            return;
        }
        var slot=offer.index<0 ? null : menu.getSlot(offer.index);
        if (slot!=null && !slot.allowModification(who)) return;
        var stored=offer.stored<0 ? null : menu.getSlot(offer.stored);
        if (stored!=null && (!who.isCreative() || !stored.allowModification(who))) return;
        var host=slot==null ? who.getOffhandItem() : offer.reverse ? menu.getCarried() : slot.getItem();
        var paper=stored!=null ? stored.getItem() : slot==null ? who.getMainHandItem() : offer.reverse ? slot.getItem() : menu.getCarried();
        int ink=GraftWeave.ink(paper);
        boolean valid=ItemStack.matches(host,offer.host) && ItemStack.matches(paper,offer.paper)
                && !BlockUiGraftManager.isPortableOpen(host) && offer.key.equals(RightClickBinding.conflict(host,paper));
        if (!valid || !commit(who,host,paper,slot==null ? MODE_OFFHAND_ITEM : MODE_CONTAINER_SLOT)) {
            who.displayClientMessage(Component.literal("接法已变化，请重新贴纸。"),true);
            return;
        }
        RightClickBinding.bind(host,offer.key,mode,offer.label);
        GraftWeave.inventory(who,offer.index,ink);
        if (paper.isEmpty()) {
            if (stored!=null) stored.set(ItemStack.EMPTY);
            else if (slot==null) who.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            else if (offer.reverse) slot.set(ItemStack.EMPTY);
            else menu.setCarried(ItemStack.EMPTY);
        }
        if (slot!=null) slot.setChanged();
        who.getInventory().setChanged();
        menu.broadcastChanges();
    }

    private static boolean commit(ServerPlayer who,ItemStack host,ItemStack paper,int mode) {
        if (ConceptRules.special(paper)) return ConceptRules.apply(ConceptRules.item(who,mode,host),paper);
        if (!ConceptItemGrafting.canGraft(host,paper) || !ConceptItemGrafting.graftTraitOntoItem(host,paper)) return false;
        com.abovethememe.photo.PhotoBlade.item(who,paper);
        if (!who.getAbilities().instabuild) paper.shrink(1);
        return true;
    }
}
