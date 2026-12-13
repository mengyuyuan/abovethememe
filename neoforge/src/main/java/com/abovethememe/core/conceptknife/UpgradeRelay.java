package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID;

@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class UpgradeRelay {
    private UpgradeRelay() {}

    private static ServerPlayer actor(PlayerInteractEvent event) {
        if (event.getHand()!=InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isShiftKeyDown() || !player.mayBuild() || player.isSpectator()
                || !ConceptBladeAttachment.isConceptBlade(player.getOffhandItem())
                || player.getMainHandItem().getCount()!=1 || UpgradePart.has(player.getMainHandItem())
                || WorldConceptHandler.isInsideActiveTimeStop(player.serverLevel(),player)) return null;
        return player;
    }

    private static void finish(PlayerInteractEvent event,ServerPlayer actor,ItemStack result) {
        if (result.isEmpty()) return;
        actor.setItemInHand(InteractionHand.MAIN_HAND,result);
        actor.getInventory().setChanged();
        actor.containerMenu.broadcastChanges();
        ConceptSight.tell(actor, Component.literal("已移植 · ").append(UpgradePart.effective(result).getHoverName()),true);
        ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
        com.abovethememe.port.Port.interactionResult(event, InteractionResult.CONSUME);
    }

    // Stage on a detached copy. A source is removed only after a valid graft exists.
    static ItemStack prepare(ServerPlayer player,CompoundTag data) {
        if (!UpgradePart.paper(data)) return ItemStack.EMPTY;
        var paper=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        StackData.setTag(paper, UpgradePart.sanitize(data));
        var host=player.getMainHandItem().copy();
        return ConceptItemGrafting.canGraft(host,paper) && ConceptItemGrafting.graftTraitOntoItem(host,paper)
                && UpgradePart.has(host) ? host : ItemStack.EMPTY;
    }

    private static ItemStack take(ServerPlayer actor,LivingEntity donor) {
        var parts=UpgradePart.learned(donor);
        for (int i=0;i<parts.size();i++) {
            var data=parts.getCompound(i);
            var host=prepare(actor,data);
            if (!host.isEmpty() && !UpgradePart.take(donor,data.getString(TAG_KEY_ID)).isEmpty()) return host;
        }
        return ItemStack.EMPTY;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void self(PlayerInteractEvent.RightClickItem event) {
        var actor=actor(event);
        if (actor!=null) finish(event,actor,take(actor,actor));
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void block(PlayerInteractEvent.RightClickBlock event) {
        var actor=actor(event);
        if (actor==null || event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE || event.getUseItem()==net.neoforged.neoforge.common.util.TriState.FALSE
                || !actor.serverLevel().mayInteract(actor,event.getPos()) || !actor.canInteractWithBlock(event.getPos(),.5)) return;
        finish(event,actor,BlockSkillGrafts.transferPart(actor,event.getPos()));
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void entity(PlayerInteractEvent.EntityInteract event) { interact(event,event.getTarget()); }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void specific(PlayerInteractEvent.EntityInteractSpecific event) { interact(event,event.getTarget()); }

    private static void interact(PlayerInteractEvent event,Entity donor) {
        var actor=actor(event);
        if (actor==null || donor instanceof Player || !donor.isAlive() || donor.level()!=actor.level()
                || !actor.canInteractWithEntity(donor,.5) || !actor.serverLevel().mayInteract(actor,donor.blockPosition())
                || donor instanceof OwnableEntity pet && pet.getOwnerUUID()!=null && !pet.getOwnerUUID().equals(actor.getUUID())) return;
        finish(event,actor,donor instanceof LivingEntity living ? take(actor,living) : EntitySkillGrafts.transferPart(actor,donor));
    }
}
