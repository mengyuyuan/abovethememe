package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.mixin.FlightFlagAccess;
import com.abovethememe.network.BorrowedFlightPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS;

/** A real flight callback is bound to exactly one installed item, including its
 * changing NBT. Launching grants no copy and never keeps the source chunk loaded. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class FlightInheritance {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.CHEST,EquipmentSlot.MAINHAND,
            EquipmentSlot.OFFHAND,EquipmentSlot.HEAD,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static final int WINDOW = 10;
    private record Launch(BlockPos platform, UUID vehicle, CompoundTag sheet, int age, long time, boolean flying) {}
    private static final Map<LivingEntity,Launch> LAUNCH = new WeakHashMap<>();
    private static final Map<LivingEntity,ItemStack> SENT = new WeakHashMap<>();
    private static final Map<LivingEntity,ItemStack> LOCAL = new WeakHashMap<>();
    private static final ThreadLocal<Boolean> CHECKING = new ThreadLocal<>();
    private final LivingEntity owner;
    private ItemStack source = ItemStack.EMPTY;
    private CompoundTag selected;
    private CompoundTag boundSheet;
    private boolean advancing, accepted, legacy;
    private int elapsed;

    private FlightInheritance(LivingEntity owner) { this.owner = owner; }
    boolean probing() { return !advancing; }
    boolean bound() { return boundSheet != null; }
    boolean accepts(CompoundTag sheet) {
        return (boundSheet == null || sheet == boundSheet) && (!advancing || selected == sheet);
    }

    private boolean usable(ItemStack wings) {
        if (wings.isEmpty() || ItemMechanicInspector.isSpecialSevered(wings)) return false;
        try (var chest = BorrowedEquipment.open(owner,BorrowedEquipment.index(owner,EquipmentSlot.CHEST),wings)) {
            return wings.canElytraFly(owner);
        }
    }

    boolean offer(CompoundTag sheet, ItemStack wings) {
        if (!usable(wings)) return false;
        source = wings;
        selected = sheet;
        return true;
    }

    void advance(ItemStack wings) {
        if (wings.is(source.getItem())) accepted = wings.elytraFlightTick(owner,elapsed);
    }

    private void visit(ServerLevel level) {
        var visit = BorrowedItemCallbacks.Session.wings(level,owner,this);
        InheritanceEngine.equipment(visit,SLOTS,CurioApiBridge.available() ? CurioQueries.equipped(owner) : java.util.List.of());
        if (!visit.stopped()) visit.learned();
        if (visit.stopped()) return;
        var launch = LAUNCH.get(owner);
        if (launch==null) return;
        boundSheet = launch.sheet;
        if (launch.platform != null) BlockSkillGrafts.lendItems(level,launch.platform,visit);
        else EntitySkillGrafts.lendItems(level.getEntity(launch.vehicle),visit);
        if (!visit.stopped() && !advancing) LAUNCH.remove(owner);
    }

    // Called once while standing on a supporter or riding a vehicle. Record the exact
    // sheet reference; reinstalling the same item in the same place is a different loan.
    private static void contact(ServerLevel level, LivingEntity owner) {
        if (owner.isPassenger() || owner.onGround()) {
            LAUNCH.remove(owner);
            if (!owner.isPassenger() && !hasAnyGraftInLevel(level,GRAFT_ABILITY)) return;
            var vehicle = owner.getVehicle();
            BlockPos pos = null;
            if (vehicle == null) {
                var feet = owner.blockPosition();
                pos = BlockPos.containing(owner.getX(),owner.getY()-.04,owner.getZ());
                if (!hasGraftFlag(level,pos,GRAFT_ABILITY)) {
                    if (!hasGraftFlag(level,feet,GRAFT_ABILITY)) return;
                    pos = feet;
                }
            }
            var loan = new FlightInheritance(owner);
            var query = BorrowedItemCallbacks.Session.wings(level,owner,loan);
            if (vehicle != null) EntitySkillGrafts.lendItems(vehicle,query);
            else BlockSkillGrafts.lendItems(level,pos,query);
            if (loan.selected!=null) LAUNCH.put(owner,new Launch(pos,vehicle == null ? null : vehicle.getUUID(),
                    loan.selected,owner.tickCount,level.getGameTime(),false));
        } else {
            var launch = LAUNCH.get(owner);
            if (launch == null) return;
            // A jump accepted on tick WINDOW is first advanced by the next entity tick.
            int limit = WINDOW + (owner.isFallFlying() && owner.getFallFlyingTicks()==0 ? 1 : 0);
            boolean expired = owner.tickCount-launch.age>limit || level.getGameTime()-launch.time>limit;
            if (owner.isInWater() || owner.hasEffect(MobEffects.LEVITATION)
                    || (launch.flying ? !owner.isFallFlying() : expired)) LAUNCH.remove(owner);
        }
    }

    private static boolean mayBorrow(LivingEntity owner) {
        if (LAUNCH.containsKey(owner) || owner.getPersistentData().contains(TAG_PLAYER_ITEM_POWERS)) return true;
        if (owner instanceof net.minecraft.world.entity.player.Player && CurioApiBridge.available()
                && CurioQueries.equipped(owner).iterator().hasNext()) return true;
        for (var slot : SLOTS) {
            var stack = owner.getItemBySlot(slot);
            if (StackData.hasTag(stack) && StackData.getTag(stack).contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS)) return true;
        }
        return false;
    }

    /** Called only after the real chest has declined flight. Vanilla's water,
     * levitation, input and spectator rules still apply at their normal call sites. */
    public static @Nullable FlightInheritance select(LivingEntity owner) {
        if (!owner.isAlive() || owner.isSpectator() || CHECKING.get()!=null ||
                BorrowedEquipment.current(owner,EquipmentSlot.CHEST)!=null) return null;
        CHECKING.set(Boolean.TRUE);
        try {
            var result = new FlightInheritance(owner);
            if (owner.level() instanceof ServerLevel level) {
                if (!level.getServer().isSameThread()) return null;
                if (mayBorrow(owner)) result.visit(level);
                if (result.selected!=null) return result;
            } else {
                var local = LOCAL.get(owner);
                if (local != null && result.usable(local)) {
                    result.source = local;
                    return result;
                }
            }
            // Only old saves can contain a source-less, unlimited skill.
            if (ModMechanicSeverHandler.hasActiveSkillOrGrafted(owner,"skill:elytra")) {
                result.legacy = true;
                result.source = new ItemStack(Items.ELYTRA);
                return result;
            }
            return null;
        } catch (RuntimeException | LinkageError error) {
            AboveTheMemeMod.LOGGER.warn("Flight eligibility unavailable for {}",owner.getType(),error);
            return null;
        } finally { CHECKING.remove(); }
    }

    public boolean tick(int flightTicks) {
        if (legacy) return true;
        if (CHECKING.get()!=null || advancing) return false;
        advancing = true;
        elapsed = flightTicks;
        CHECKING.set(Boolean.TRUE);
        try {
            if (owner.level() instanceof ServerLevel level) {
                visit(level);
                var launch = LAUNCH.get(owner);
                if (accepted && launch!=null && launch.sheet==selected && !launch.flying) {
                    LAUNCH.put(owner,new Launch(launch.platform,launch.vehicle,launch.sheet,launch.age,launch.time,true));
                }
            } else try (var chest = BorrowedEquipment.open(owner,BorrowedEquipment.index(owner,EquipmentSlot.CHEST),source)) {
                advance(source);
            }
            return accepted;
        } catch (RuntimeException | LinkageError error) {
            AboveTheMemeMod.LOGGER.warn("Flight callback unavailable for {}",source.getItem(),error);
            return false;
        } finally { CHECKING.remove(); }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void update(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var owner = Port.living(event);
        if (!(owner.level() instanceof ServerLevel level) || !owner.isAlive()) return;
        contact(level,owner);
        if (!mayBorrow(owner)) {
            if (SENT.containsKey(owner)) sync(owner,ItemStack.EMPTY);
            return;
        }
        var real = owner.getItemBySlot(EquipmentSlot.CHEST);
        boolean physical = !real.isEmpty() && real.canElytraFly(owner);
        var loan = physical ? null : select(owner);
        if (!(owner instanceof FakePlayer)) sync(owner,loan == null ? ItemStack.EMPTY : loan.source);
        if (loan!=null && owner instanceof Mob mob && !(owner instanceof FlyingMob)
                && !mob.isNoGravity() && !mob.isFallFlying() && !mob.onGround() && !mob.isPassenger()
                && !mob.isInWaterOrBubble() && !mob.isInLava() && !mob.hasEffect(MobEffects.LEVITATION)
                && mob.getDeltaMovement().y < -.08)
            ((FlightFlagAccess) mob).abovethememe$flightFlag(7,true);
    }

    private static void sync(LivingEntity owner, ItemStack next) {
        var before = SENT.get(owner);
        if (next.isEmpty()) {
            if (before==null) return;
            SENT.remove(owner);
        } else {
            if (before!=null && ItemStack.matches(before,next)) return;
            next = next.copy();
            SENT.put(owner,next);
        }
        ModNetwork.sendToTracking(owner,new BorrowedFlightPacket(owner,next));
    }

    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity entity) {
            var wings = SENT.get(entity);
            if (wings!=null) ModNetwork.sendToPlayer(player,new BorrowedFlightPacket(entity,wings));
        }
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (event.getLevel().isClientSide) LOCAL.remove(entity);
        else {
            SENT.remove(entity);
            LAUNCH.remove(entity);
        }
    }

    public static void receive(LivingEntity owner, ItemStack projection) {
        if (!owner.level().isClientSide) return;
        if (projection.isEmpty()) LOCAL.remove(owner);
        else if (ItemCallbacks.flight(projection.getItem())) LOCAL.put(owner,projection);
    }

    public static ItemStack visual(LivingEntity owner) {
        return owner.level().isClientSide ? LOCAL.getOrDefault(owner,ItemStack.EMPTY) : ItemStack.EMPTY;
    }
}
