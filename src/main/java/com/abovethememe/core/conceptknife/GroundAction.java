package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ItemPowerActivation.PowerUser;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Retarget a block-use callback. Keep the native result, resource state
 * and cooldown on the same action, even when a separate machine pays wear. */
final class GroundAction {
    private static final String CAPS="source_item_caps";
    private static final InteractionHand HAND=InteractionHand.MAIN_HAND;
    private GroundAction() {}

    static boolean fire(ServerLevel level,CompoundTag state,LivingEntity owner,BlockPos feet,Direction facing,boolean sponsored) {
        var at=feet.below();
        if (!level.isLoaded(at) || level.isEmptyBlock(at) || !level.getWorldBorder().isWithinBounds(at)
                || level.getGameTime()<state.getLong(ItemPowerActivation.READY)) return false;
        var source=ItemPowerActivation.source(state);
        if (!ItemPowerActivation.blockAction(source)) return false;
        var clean=ItemPowerActivation.sanitize(state);
        if (clean.isEmpty()) return false;
        var entry=new CompoundTag();
        String item=clean.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID);
        entry.putString("itemId",item);
        if (clean.contains(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT))
            entry.put("itemNbt",clean.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT));
        if (clean.contains(CAPS)) entry.put(CAPS,clean.getCompound(CAPS));
        ItemStack tool=PlayerUniversalTraitHandler.createProxyFromEntry(entry);
        if (tool.isEmpty() || !ItemPowerActivation.enterCallback(state)) return false;
        PowerUser proxy=null;
        try {
            ServerPlayer user;
            if (owner instanceof ServerPlayer player) user=player;
            else {
                if (owner==null) owner=new ArmorStand(level,feet.getX()+.5,feet.getY(),feet.getZ()+.5);
                var aim=Vec3.atLowerCornerOf(facing.getNormal());
                proxy=new PowerUser(level,owner,aim);
                proxy.setPos(feet.getX()+.5,feet.getY(),feet.getZ()+.5);
                proxy.getAbilities().mayBuild=true;
                user=proxy;
            }
            if (!user.mayBuild() || !level.mayInteract(user,at) || user.getCooldowns().isOnCooldown(source)) return false;
            var before=ConceptRules.snapshot(tool);
            var caps=ConceptItemGrafting.extractProxyCaps(tool);
            var held=user.getMainHandItem();
            var result=InteractionResult.PASS;
            boolean failed=false;
            var wear=sponsored ? new ActionPower.Wear(tool) : null;
            var cooldown=CooldownTransfer.watch(tool);
            try (wear; cooldown) {
                user.setItemInHand(HAND,tool);
                var hit=new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false);
                var context=new UseOnContext(user,HAND,hit);
                result=tool.onItemUseFirst(context);
                if (result==InteractionResult.PASS) result=tool.useOn(context);
            } catch (RuntimeException | LinkageError error) {
                failed=true;
                AboveTheMemeMod.LOGGER.warn("Ground action failed for {}",item,error);
            } finally {
                var after=user.getMainHandItem();
                user.setItemInHand(HAND,held);
                if (!user.isCreative() && (tool.isEmpty() || after.isEmpty() || after.getItem()!=source))
                    entry.putBoolean(ItemPowerActivation.SPENT,true);
                else {
                    PlayerUniversalTraitHandler.persistEntryItemPowerNbt(entry,after.is(source) ? after : tool,before,caps);
                    ItemPowerActivation.rememberCooldown(user,source,entry);
                }
                ItemPowerActivation.save(user,state,entry);
            }
            boolean used=!failed && (result.consumesAction() || result==InteractionResult.PASS
                    && (ItemPowerActivation.spent(state) || cooldown.blocked()
                            || user.getCooldowns().isOnCooldown(source) || wear!=null && wear.requested));
            if (used && proxy!=null && continueNative(level,proxy,item,state.getLong(ItemPowerActivation.READY))) proxy=null;
            return used;
        } finally {
            ItemPowerActivation.leaveCallback();
            if (proxy!=null) release(proxy);
        }
    }

    private static void release(PowerUser user) {
        user.getInventory().clearContent();
        user.discard();
    }

    // Mutant Monsters queues its waves on the player. A proxy does not enter
    // the player list. Advance only that mod's own registered end-tick callback.
    private record Continuation(PowerUser user,Method callback,long until) {}
    static final class FollowUps {
        private final List<Continuation> pending=new ArrayList<>();
    }

    private static boolean continueNative(ServerLevel level,PowerUser user,String item,long ready) {
        if (!"mutantmonsters:hulk_hammer".equals(item)) return false;
        try {
            var handler=Class.forName("fuzs.mutantmonsters.handler.PlayerEventsHandler");
            Method method;
            try { method=handler.getMethod("onEndPlayerTick",Player.class); }
            catch (NoSuchMethodException older) { method=handler.getMethod("onPlayerTick$End",Player.class); }
            long until=Math.max(level.getGameTime()+1,ready);
            ActionSites.get(level).followUps.pending.add(new Continuation(user,method,until));
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            AboveTheMemeMod.LOGGER.warn("No native wave continuation for {}",item,error);
            return false;
        }
    }

    static void tick(ServerLevel level) {
        var pending=ActionSites.get(level).followUps.pending;
        for (int i=pending.size()-1;i>=0;i--) {
            var next=pending.get(i);
            try {
                next.callback.invoke(null,next.user);
                if (level.getGameTime()<next.until) continue;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                AboveTheMemeMod.LOGGER.warn("Native wave continuation interrupted",error);
            }
            pending.remove(i);
            release(next.user);
        }
    }
}
