package com.abovethememe.entity;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.WirePath;
import com.abovethememe.core.conceptknife.WirePulsePower;
import com.abovethememe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.UUID;

/** A non-persistent, server-driven mount. The original player remains the sole rider. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class WirePulseEntity extends Entity {
    private static final EntityDataAccessor<Boolean> LIVE =
            SynchedEntityData.defineId(WirePulseEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Direction> HEADING =
            SynchedEntityData.defineId(WirePulseEntity.class,EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Integer> DELAY =
            SynchedEntityData.defineId(WirePulseEntity.class,EntityDataSerializers.INT);

    private BlockPos node, destination;
    private int progress, repeaterWait;
    private UUID owner;
    private Vec3 entrance;
    private float bodyWidth,bodyHeight;
    private final ArrayDeque<Vec3> safeStops=new ArrayDeque<>();
    private float strafe,forward;
    private boolean jumpHeld, toggleQueued;
    private int lastInput;
    private Direction lastIntent;
    private boolean disconnecting;

    public WirePulseEntity(EntityType<?> type,Level level) {
        super(type,level);
        noPhysics=true;
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        builder.define(LIVE,true);
        builder.define(HEADING,Direction.NORTH);
        builder.define(DELAY,0);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override protected boolean canAddPassenger(Entity rider) {
        return rider instanceof Player && !isVehicle() && rider.getUUID().equals(owner);
    }
    @Override public boolean shouldRiderSit() { return false; }
    @Override public Vec3 getPassengerRidingPosition(Entity passenger) { return position(); }
    @Override protected void positionRider(Entity rider,MoveFunction move) {
        if (hasPassenger(rider)) {
            move.accept(rider,getX(),getY(),getZ());
            rider.fallDistance=0;
        }
    }

    public boolean powered() { return entityData.get(LIVE); }
    public Direction heading() { return entityData.get(HEADING); }
    public int delayRemaining() { return entityData.get(DELAY); }

    @Nullable public static BlockPos neighbor(Level level,BlockPos pos,Direction direction) {
        return WirePath.neighbor(level,pos,direction);
    }

    private static boolean eligible(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping()
                && !player.isVehicle() && !player.isFallFlying()
                && EntityBlockMiningHandler.hasBlockSpecial(player,"redstone")
                && !PlayerBlockCaptivityManager.isPlayerCaptive(player)
                && !VoidPrisonManager.isImprisoned(player.getUUID())
                && !LivingLiquefactionHandler.isActivelyLiquefied(player)
                && !Flat2dCapabilityProvider.get(player).map(c->c.is2d()).orElse(false);
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void enter(PlayerInteractEvent.RightClickBlock event) {
        Player player=event.getEntity();
        if (event.getHand()!=InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()
                || player.isShiftKeyDown() || player.isPassenger() || !player.mayBuild()
                || event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE || event.getUseItem()==net.neoforged.neoforge.common.util.TriState.FALSE) return;
        BlockPos pos=event.getPos();
        Level level=player.level();
        if (!level.getBlockState(pos).is(Blocks.REDSTONE_WIRE)
                || !EntityBlockMiningHandler.hasBlockSpecial(player,"redstone")) return;
        // Suppress the vanilla dot/cross toggle while attempting to enter the wire.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) return;
        if (!eligible(player) || !WirePath.intact(level,pos) || !level.mayInteract(player,pos)
                || !player.canInteractWithBlock(pos,0) || !visible(player,pos)) {
            sp.displayClientMessage(Component.literal("线路不可进入，检查红石线、距离和当前形态"),true);
            return;
        }
        WirePulseEntity pulse=new WirePulseEntity(ModEntities.WIRE_PULSE.get(),sl);
        pulse.owner=sp.getUUID();
        pulse.node=pos.immutable();
        pulse.entrance=sp.position();
        pulse.bodyWidth=Math.max(.6f,sp.getBbWidth());
        pulse.bodyHeight=Math.max(1.8f,sp.getBbHeight());
        pulse.entityData.set(HEADING,sp.getDirection());
        pulse.moveTo(WirePath.point(pos,pos,0));
        if (!sl.addFreshEntity(pulse)) return;
        if (!sp.startRiding(pulse,true)) {
            pulse.discard();
            return;
        }
        pulse.positionRider(sp);
        pulse.rememberExit(sp);
        BlockMechanicManager.updateEntityDynamicRedstone(sl,sp,false);
        WirePulsePower.set(sl,pulse.getUUID(),pos);
        sp.displayClientMessage(Component.literal("化身电流 · 沿红石线移动，跳跃切换通断，潜行还原"),true);
    }

    private static boolean visible(Player player,BlockPos pos) {
        var hit=player.level().clip(new ClipContext(player.getEyePosition(),
                Vec3.atBottomCenterOf(pos).add(0,.075,0), ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        return hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(pos);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void pulseSize(EntityEvent.Size event) {
        if (event.getEntity() instanceof Player p && p.getVehicle() instanceof WirePulseEntity) {
            event.setNewSize(EntityDimensions.fixed(.24f,.20f));
            event.setNewSize(event.getNewSize().withEyeHeight(.165f));
        }
    }

    @Override protected void addPassenger(Entity rider) {
        super.addPassenger(rider);
        rider.refreshDimensions();
    }

    @Override protected void removePassenger(Entity rider) {
        super.removePassenger(rider);
        disconnect();
        rider.refreshDimensions();
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity().getVehicle() instanceof WirePulseEntity pulse) {
            event.getEntity().stopRiding();
            pulse.disconnect();
        }
    }

    @Override public void onRemovedFromLevel() {
        disconnect();
        super.onRemovedFromLevel();
    }

    private void disconnect() {
        if (disconnecting || !(level() instanceof ServerLevel sl)) return;
        disconnecting=true;
        WirePulsePower.set(sl,getUUID(),null);
    }

    /** Input comes exclusively from the vanilla passenger packet of the current rider. */
    public void drive(float sideways,float ahead,boolean jump) {
        if (level().isClientSide || disconnecting) return;
        if (!Float.isFinite(sideways) || !Float.isFinite(ahead)
                || Math.abs(sideways)>1 || Math.abs(ahead)>1) return;
        strafe=sideways;
        forward=ahead;
        lastInput=tickCount;
        if (jump && !jumpHeld) toggleQueued=true;
        jumpHeld=jump;
    }

    private boolean safe(LivingEntity player, Vec3 feet) {
        var level=level();
        BlockPos at=BlockPos.containing(feet);
        if (!level.hasChunkAt(at) || !level.getWorldBorder().isWithinBounds(at)
                || !level.getFluidState(at).isEmpty()) return false;
        double w=bodyWidth*.5;
        var box=new AABB(feet.x-w,feet.y,feet.z-w,feet.x+w,feet.y+bodyHeight,feet.z+w);
        return level.noCollision(player,box) && !level.noCollision(player,box.move(0,-.15,0));
    }

    private void rememberExit(Player rider) {
        Vec3 feet=Vec3.atBottomCenterOf(node);
        if (safe(rider,feet) && !feet.equals(safeStops.peekFirst())) {
            safeStops.addFirst(feet);
            if (safeStops.size()>16) safeStops.removeLast();
        }
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (node!=null) {
            Vec3 here=Vec3.atBottomCenterOf(node);
            if (safe(passenger,here)) return here;
            for (Vec3 candidate:safeStops) if (safe(passenger,candidate)) return candidate;
            if (entrance!=null && safe(passenger,entrance)) return entrance;
            for (BlockPos candidate:BlockPos.spiralAround(node,2,Direction.EAST,Direction.SOUTH)) {
                for (int h=0;h<=2;h++) {
                    Vec3 spot=Vec3.atBottomCenterOf(candidate.above(h));
                    if (safe(passenger,spot)) return spot;
                }
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    private void finish() {
        disconnect();
        ejectPassengers();
        if (!isVehicle()) discard();
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        if (disconnecting || node==null || !(getFirstPassenger() instanceof ServerPlayer player)
                || !player.getUUID().equals(owner) || !eligible(player) || player.isShiftKeyDown()
                || !WirePath.intact(sl,node) || powered() && !WirePulsePower.supplies(sl,node)) {
            finish();
            return;
        }
        if (tickCount-lastInput>10) { strafe=0; forward=0; }
        if (toggleQueued) {
            entityData.set(LIVE,!powered());
            toggleQueued=false;
            WirePulsePower.set(sl,getUUID(),powered()?node:null);
        }
        Direction requested=WirePath.intent(player.getYRot(),strafe,forward);
        if (requested==null) lastIntent=null;
        if (destination==null && requested!=null) {
            int mask=0;
            for (Direction d:Direction.Plane.HORIZONTAL) {
                BlockPos next=neighbor(sl,node,d);
                if (next!=null && sl.mayInteract(player,next)
                        && (!WirePath.bridge(node,next) || sl.mayInteract(player,node.relative(d))))
                    mask|=WirePath.bit(d);
            }
            Direction direction=WirePath.choose(requested,heading(),lastIntent==requested,mask);
            if (direction!=null) {
                entityData.set(HEADING,direction);
                destination=neighbor(sl,node,direction);
                repeaterWait=destination!=null && WirePath.bridge(node,destination)
                        ? 2*sl.getBlockState(node.relative(direction)).getValue(RepeaterBlock.DELAY) : 0;
                lastIntent=requested;
            }
        }
        if (destination==null) return;
        if (!destination.equals(neighbor(sl,node,heading())) || !sl.mayInteract(player,destination)) {
            destination=null;
            progress=0;
            lastIntent=null;
            setPos(WirePath.point(node,node,0));
            entityData.set(DELAY,0);
            return;
        }
        progress++;
        setPos(WirePath.travel(node,destination,progress,repeaterWait));
        if (repeaterWait>0 && progress>=WirePath.STEP_TICKS)
            entityData.set(DELAY,Math.max(0,WirePath.STEP_TICKS+repeaterWait-progress));
        int duration=repeaterWait>0 ? 2*WirePath.STEP_TICKS+repeaterWait : WirePath.STEP_TICKS;
        if (progress==duration) {
            node=destination;
            destination=null;
            progress=0;
            rememberExit(player);
            if (powered()) WirePulsePower.set(sl,getUUID(),node);
        }
    }
}
