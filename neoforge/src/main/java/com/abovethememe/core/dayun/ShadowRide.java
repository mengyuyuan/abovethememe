package com.abovethememe.core.dayun;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.impostor.ImpostorMemory;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.ShadowRidePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.SURFACE_CLING;

/** Live, revocable link between two footprints. The real rider stays on the ground in
 * SURFACE_CLING, so tracking, rendering and collision keep working on both sides. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ShadowRide {
    private static final Map<ServerPlayer, Ride> RIDES = new IdentityHashMap<>();
    private static final Set<RelativeMovement> KEEP_LOOK = EnumSet.of(RelativeMovement.Y_ROT, RelativeMovement.X_ROT);
    private static final double CONTACT = 1.55;

    private ShadowRide() {}

    private static final class Ride {
        final LivingEntity host;
        final Vec3 offset;
        Vec3 previous;
        Vec3 direction = Vec3.ZERO;
        double stride;
        int still, echo;
        Vec3 oldDirection, turn;
        boolean witnessed;

        Ride(ServerPlayer rider, LivingEntity host) {
            this.host = host;
            previous = host.position();
            Vec3 away = rider.position().subtract(previous).multiply(1,0,1);
            if (away.lengthSqr() < .01) away = new Vec3(0,0,-1);
            // Keep the paper out of the host's normal push box, even on a diagonal.
            offset = away.scale(.81 / Math.max(Math.abs(away.x),Math.abs(away.z)));
        }
    }

    public static boolean active(ServerPlayer rider) {
        return RIDES.containsKey(rider);
    }

    public static void leave(ServerPlayer rider) {
        if (RIDES.remove(rider)==null) return;
        signal(rider,-1,null,0);
        if (rider.isAlive()) hint(rider, "已离开影子，可以自由贴地移动。");
    }

    private static void signal(ServerPlayer rider,int host,Vec3 print,float heading) {
        if (!(rider instanceof FakePlayer) && rider.connection!=null && !rider.isRemoved())
            ModNetwork.sendToTracking(rider,new ShadowRidePacket(rider.getId(),host,print,heading));
    }

    @SubscribeEvent
    public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer rider && event.getEntity() instanceof ServerPlayer viewer) {
            Ride ride=RIDES.get(rider);
            if (ride!=null) ModNetwork.sendToPlayer(viewer,new ShadowRidePacket(rider.getId(),ride.host.getId(),null,0));
        }
    }

    private static void hint(ServerPlayer rider, String text) {
        rider.displayClientMessage(Component.literal(text), true);
    }

    private static boolean ink(ItemStack item) {
        return item.is(Items.INK_SAC) && !StackData.hasTag(item);
    }

    private static boolean flatOnFloor(Player player) {
        var cap = Flat2dCapabilityProvider.get(player).orElse(null);
        return cap != null && cap.is2d() && cap.getSurfaceMode()==SURFACE_CLING && cap.getAttachedFace()==Direction.UP;
    }

    private static boolean free(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping()
                && !player.isPassenger() && !player.isVehicle() && !player.getAbilities().flying
                && !PlayerBlockCaptivityManager.isPlayerCaptive(player)
                && LivingLiquefactionHandler.getLiquidForm(player)==LivingLiquefactionHandler.LIQUID_NONE
                && !VoidPrisonManager.isImprisoned(player.getUUID())
                && !WorldConceptHandler.isInsideActiveTimeStop(player.serverLevel(),player);
    }

    private static boolean canHost(ServerPlayer rider, LivingEntity host) {
        if (host==rider || host.level()!=rider.level() || !host.isAlive() || host.isInvisible()
                || host.isPassenger() || host.isVehicle() || host.isSleeping()
                || Flat2dCapabilityProvider.get(host).map(IFlat2dCapability::is2d).orElse(false)) return false;
        if (host instanceof ServerPlayer peer)
            return free(peer) && !active(peer);
        return host instanceof ImpostorEntity imp && imp.isPlayerDisguise() && !imp.isExposed() && !imp.isMelting()
                && imp.getBehaviorMode()!=ImpostorEntity.BehaviorMode.SELF_CONTAINING;
    }

    /** Check the full swept paper body, plus a continuous, dry, load-bearing floor.
     * Inputs are always short and restricted to the same horizontal plane. */
    private static boolean path(ServerPlayer rider, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to)>10 || Math.abs(from.y-to.y)>.08 || Math.abs(to.y-Math.rint(to.y))>.04) return false;
        var level = rider.serverLevel();
        int y = (int)Math.rint(to.y);
        if (!SurfaceMotion.intact(level,BlockPos.containing(from.x,y-1,from.z),Direction.UP,from,to.subtract(from))) return false;
        var bounds = new AABB(Math.min(from.x,to.x)-.275,y+.001,Math.min(from.z,to.z)-.275,
                Math.max(from.x,to.x)+.275,y+.36,Math.max(from.z,to.z)+.275);
        var first = BlockPos.containing(bounds.minX,y-1,bounds.minZ);
        var last = BlockPos.containing(bounds.maxX,y,bounds.maxZ);
        if (!level.hasChunksAt(first,last) || !level.getWorldBorder().isWithinBounds(bounds)
                || !level.noCollision(rider,bounds) || level.containsAnyLiquid(bounds)) return false;
        for (BlockPos support:BlockPos.betweenClosed(first,last.below())) {
            var state = level.getBlockState(support);
            if (!state.isFaceSturdy(level,support,Direction.UP)
                    || !state.getFluidState().isEmpty() || VoidPrisonManager.isPosInsideAnyPrison(level,support.above())) return false;
            if (unsafe(support,state) || unsafe(support.above(),level.getBlockState(support.above()))) return false;
        }
        return true;
    }

    private static boolean unsafe(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        return switch (Flat2dSurfaceMatrix.classify(null,pos,state,Direction.UP)) {
            case SLIME, HOT_HAZARD, SHARP_CUTTER, POWDER_SNOW -> true;
            default -> false;
        };
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        var player = event.getEntity();
        if (event.getHand()!=InteractionHand.MAIN_HAND || !ink(event.getItemStack()) || !flatOnFloor(player)
                || !(event.getTarget() instanceof LivingEntity host)
                || !(host instanceof Player || host instanceof ImpostorEntity imp && imp.isPlayerDisguise())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
        if (!(player instanceof ServerPlayer rider) || !free(rider)) return;
        Ride old = RIDES.get(rider);
        if (old!=null && old.host==host) {
            leave(rider);
            return;
        }
        if (old!=null && (!canHost(rider,old.host) || !near(rider,old))) {
            leave(rider);
            return;
        }
        if (!canHost(rider,host) || RIDES.values().stream().anyMatch(link -> link.host==host)) {
            hint(rider,"这道影子暂时无法借入。");
            return;
        }
        if (old!=null && (old.host.distanceToSqr(host)>CONTACT*CONTACT || !path(rider,old.host.position(),host.position()))) {
            hint(rider,"等两人的影子相接，再右键另一人转借。");
            return;
        }
        if (rider.distanceToSqr(host)>9 || !rider.hasLineOfSight(host)
                || !path(rider,rider.position(),host.position())) {
            hint(rider,"请在三格内的同一片平地借影，中间不能隔墙或悬空。");
            return;
        }
        var ride = new Ride(rider,host);
        if (!follow(rider,ride)) {
            hint(rider,"脚边没有足够的平地容纳纸影。");
            return;
        }
        RIDES.put(rider,ride);
        signal(rider,host.getId(),null,0);
        hint(rider,(old==null ? "借入 " : "转入 ")+host.getName().getString()+" 的影子。跳跃或换下墨囊即可离开。");
        if (host instanceof ServerPlayer peer)
            hint(peer,rider.getName().getString()+" 借入了你的影子。");
    }

    private static boolean near(ServerPlayer rider,Ride ride) {
        return ride.host.position().distanceToSqr(ride.previous)<=1
                && rider.position().distanceToSqr(ride.previous.add(ride.offset))<.64;
    }

    private static boolean follow(ServerPlayer rider,Ride ride) {
        Vec3 feet = ride.host.position();
        Vec3 next = feet.add(ride.offset);
        if (!path(rider,rider.position(),next) || !path(rider,next,feet)) return false;
        var cap = Flat2dCapabilityProvider.get(rider).orElse(null);
        if (cap==null) return false;
        if (rider.position().distanceToSqr(next)>.0004) {
            if (rider instanceof FakePlayer) rider.setPos(next);
            else rider.connection.teleport(next.x,next.y,next.z,rider.getYRot(),rider.getXRot(),KEEP_LOOK);
            if (rider.position().distanceToSqr(next)>.0004) return false;
        }
        rider.setDeltaMovement(Vec3.ZERO);
        rider.fallDistance=0;
        // Movement also suppresses the ordinary standing-still painting camouflage.
        rider.getPersistentData().putLong("abovethememe:f2d_last_move_tick",rider.level().getGameTime());
        BlockPos support = BlockPos.containing(next.x,next.y-.1,next.z);
        if (!support.equals(cap.getAttachedBlockPos())) {
            cap.setAttachedBlockPos(support);
            Flat2dCapabilityEvents.syncToClient(rider);
        }
        return true;
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        if (!(Port.living(event) instanceof ServerPlayer rider)) return;
        Ride ride = RIDES.get(rider);
        if (ride==null) return;
        if (!flatOnFloor(rider) || !ink(rider.getMainHandItem()) || !free(rider) || !canHost(rider,ride.host)
                || !near(rider,ride) || !follow(rider,ride)) {
            leave(rider);
            return;
        }
        if (ride.host instanceof ImpostorEntity imp && ImpostorMemory.enabled()) echo(rider,ride,imp);
        if (rider.tickCount%30==0) signal(rider,ride.host.getId(),null,0);
        ride.previous=ride.host.position();
    }

    /** A turn or stop leaves a couple of footfalls travelling along the previous heading.
     * The rider has to look up at that particular host to gain evidence. */
    private static void echo(ServerPlayer rider,Ride ride,ImpostorEntity imp) {
        Vec3 delta = imp.position().subtract(ride.previous).multiply(1,0,1);
        boolean moving = delta.lengthSqr()>.0009;
        ride.still = moving ? 0 : ride.still+1;
        boolean turned = moving && ride.direction.dot(delta.normalize())<.45;
        if (ride.echo==0 && ride.stride>=.45 && (turned || ride.still==3)) {
            ride.turn = ride.previous;
            ride.oldDirection = ride.direction;
            ride.echo = 24;
            ride.stride=0;
            ride.witnessed=false;
        }
        if (moving) {
            ride.direction=delta.normalize();
            ride.stride+=delta.length();
        }
        if (ride.echo<=0) return;
        if (ride.echo==24 || ride.echo==18) {
            Vec3 d = ride.oldDirection;
            double side = ride.echo==24 ? -.12 : .12;
            Vec3 foot = ride.turn.add(d.scale(ride.echo==24 ? .33 : .72)).add(d.z*side,0,-d.x*side);
            if (!path(rider,ride.turn,foot)) {
                ride.echo=0;
                return;
            }
            var level = rider.serverLevel();
            var block = BlockPos.containing(foot.x,foot.y-.1,foot.z);
            var step = level.getBlockState(block).getSoundType(level,block,imp).getStepSound();
            level.playSound(null,foot.x,foot.y,foot.z,step,SoundSource.PLAYERS,.62f,.91f);
            signal(rider,imp.getId(),foot,(float)Math.atan2(d.z,d.x));
            if (ride.echo==24) hint(rider,"影子又沿原路走了一步……抬头看一眼。");
        }
        if (!ride.witnessed && ImpostorMemory.sees(rider,imp,3,.7)) {
            imp.oldHabitWitnessedBy(rider);
            ride.witnessed=true;
        }
        ride.echo--;
    }

    private static void unlink(Entity entity) {
        if (entity.level().isClientSide || RIDES.isEmpty()) return;
        RIDES.entrySet().removeIf(e -> {
            if (e.getKey()!=entity && e.getValue().host!=entity) return false;
            signal(e.getKey(),-1,null,0);
            return true;
        });
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { unlink(event.getEntity()); }
    @SubscribeEvent public static void changed(PlayerEvent.PlayerChangedDimensionEvent event) { unlink(event.getEntity()); }
    @SubscribeEvent public static void removed(EntityLeaveLevelEvent event) { unlink(event.getEntity()); }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void died(LivingDeathEvent event) { unlink(event.getEntity()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { RIDES.clear(); }
}
