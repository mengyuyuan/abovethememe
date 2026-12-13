package com.abovethememe.core.impostor;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.ImpostorEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Comparator;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A witness can bring back a public drop. Its original ItemEntity stays in the world,
 * with normal gravity, pickup, despawn and saving. There is no inventory or cosmetic
 * copy to reconcile if the witness vanishes, loses sight or unloads mid-delivery.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ImpostorCourier {
    private ImpostorCourier() {}

    private static final Set<Item> ORDINARY = Set.of(Items.COBBLESTONE, Items.TORCH, Items.BREAD,
            Items.APPLE, Items.IRON_INGOT, Items.IRON_PICKAXE, Items.STONE_PICKAXE, Items.WOODEN_PICKAXE);
    // Server thread only. Neither value holds a reference to an entity or world.
    private static final WeakHashMap<ImpostorEntity,Errand> TASKS = new WeakHashMap<>();
    private static final WeakHashMap<ImpostorEntity,Long> REST_UNTIL = new WeakHashMap<>();

    private static final class Errand {
        final UUID player, item;
        final Item type;
        final int count;
        final long deadline;
        int carrying;
        long lastStep;

        Errand(ServerPlayer owner, ItemEntity drop) {
            player = owner.getUUID();
            item = drop.getUUID();
            type = drop.getItem().getItem();
            count = drop.getItem().getCount();
            lastStep = owner.level().getGameTime();
            deadline = lastStep + 140;
        }
    }

    private static boolean eligible(ServerPlayer player) {
        return !(player instanceof FakePlayer) && player.isAlive() && !player.hasDisconnected()
                && !player.isSpectator() && !player.isCreative() && !player.isInvisible();
    }

    private static boolean available(ImpostorEntity witness) {
        return witness.isAlive() && witness.isPlayerDisguise() && !witness.isMelting()
                && !witness.isExposed() && !witness.isDecoyLure()
                && (witness.getBehaviorMode() == ImpostorEntity.BehaviorMode.MIMIC_PLAYER
                        || witness.getBehaviorMode() == ImpostorEntity.BehaviorMode.STALK_PEEK);
    }

    private static boolean publicDrop(ItemEntity drop, UUID player) {
        ItemStack stack = drop.getItem();
        if (stack.isEmpty() || !ORDINARY.contains(stack.getItem()) || drop.isInvisible()
                || drop.isPassenger() || drop.isOnFire() || drop.isInLava() || !drop.isAlive()) return false;
        if (StackData.hasTag(stack) && !(stack.isDamageableItem() && StackData.getTag(stack).size() == 1
                && StackData.getTag(stack).contains("Damage"))) return false;
        // In 1.20.1 getOwner() resolves Thrower, NOT the pickup restriction (NBT Owner).
        // This server version exposes no public getter for that restriction.
        CompoundTag data = new CompoundTag();
        drop.addAdditionalSaveData(data);
        return !data.contains("Owner") && data.hasUUID("Thrower") && player.equals(data.getUUID("Thrower"));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !eligible(player) || !ImpostorMemory.enabled()) return;
        ServerLevel level = player.serverLevel();
        ItemEntity drop = event.getEntity();
        if (drop.level() != level || drop.distanceToSqr(player) > 4 || !ORDINARY.contains(drop.getItem().getItem())) return;
        var witnesses = level.getEntitiesOfClass(ImpostorEntity.class, player.getBoundingBox().inflate(8),
                w -> available(w) && !TASKS.containsKey(w)
                        && REST_UNTIL.getOrDefault(w,0L) <= level.getGameTime()
                        && !player.getUUID().equals(w.getMimicProfileUuid())
                        && ImpostorMemory.sees(w,player,8,0.15) && w.hasLineOfSight(drop));
        if (witnesses.isEmpty() || !publicDrop(drop,player.getUUID())) return;
        // One witness, even in a crowd. The event runs before the item enters the level.
        witnesses.stream().min(Comparator.comparingDouble(w -> w.distanceToSqr(player)))
                .filter(w -> EventHooks.canEntityGrief(level,w))
                .ifPresent(w -> TASKS.put(w,new Errand(player,drop)));
    }

    public static void release(ImpostorEntity imp) {
        if (TASKS.remove(imp) != null) imp.getNavigation().stop();
    }

    public static boolean tick(ServerLevel level, ImpostorEntity imp, ServerPlayer nearest) {
        Errand task = TASKS.get(imp);
        if (task == null) return false;
        long now = level.getGameTime();
        ServerPlayer owner = nearest != null && nearest.getUUID().equals(task.player) ? nearest
                : level.getPlayerByUUID(task.player) instanceof ServerPlayer p ? p : null;
        if (!ImpostorMemory.enabled() || !available(imp) || now > task.deadline || now - task.lastStep > 5
                || owner == null || owner.level() != level || !eligible(owner) || imp.distanceToSqr(owner) > 12*12
                || !imp.hasLineOfSight(owner) || imp.isOnFire() || imp.isInLava()
                || !(level.getEntity(task.item) instanceof ItemEntity drop)
                || !drop.getItem().is(task.type) || drop.getItem().getCount() != task.count
                || !publicDrop(drop,task.player) || imp.distanceToSqr(drop) > 10*10 || !imp.hasLineOfSight(drop)) {
            release(imp);
            return false;
        }
        task.lastStep = now;
        if (task.carrying == 0) {
            approach(imp,drop,1.35);
            if (drop.hasPickUpDelay() || imp.distanceToSqr(drop) > 1.35*1.35) return true;
            if (!EventHooks.canEntityGrief(level,imp)) {
                release(imp);
                return false;
            }
            imp.swing(InteractionHand.MAIN_HAND);
        } else if (drop.hasPickUpDelay() || imp.distanceToSqr(drop) > 2*2) {
            release(imp);
            return false;
        }

        // Keep it visible near the hand. Collision-aware motion cannot pull a drop through a wall.
        Vec3 toward = owner.position().subtract(imp.position()).multiply(1,0,1).normalize();
        Vec3 hand = imp.position().add(toward.scale(0.38)).add(0,1,0);
        Vec3 delta = hand.subtract(drop.position());
        drop.setDeltaMovement(Vec3.ZERO);
        drop.move(MoverType.SELF,delta.lengthSqr() > 0.16 ? delta.normalize().scale(0.4) : delta);
        drop.hasImpulse = true;
        approach(imp,owner,1.95);
        if (++task.carrying >= 7 && imp.distanceToSqr(owner) <= 1.95*1.95) {
            Vec3 aim = owner.position().subtract(drop.position()).multiply(0.12,0,0.12);
            drop.setDeltaMovement(aim.add(0,0.08,0));
            imp.swing(InteractionHand.MAIN_HAND);
            REST_UNTIL.put(imp,now+400);
            release(imp);
        }
        return true;
    }

    private static void approach(ImpostorEntity imp, Entity destination, double reach) {
        imp.getLookControl().setLookAt(destination,35,28);
        if (imp.distanceToSqr(destination) <= reach*reach) imp.getNavigation().stop();
        else if (imp.tickCount % 8 == 0 || imp.getNavigation().isDone())
            imp.getNavigation().moveTo(destination,0.98);
    }
}
