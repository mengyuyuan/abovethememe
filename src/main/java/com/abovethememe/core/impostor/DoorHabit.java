package com.abovethememe.core.impostor;

import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.entity.ImpostorEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.WeakHashMap;

/** Session-only observations. A single witness must see a passage from entry through departure. */
final class DoorHabit {
    private enum Scene { DOOR, GATE }
    private record Site(ResourceKey<Level> level, BlockPos at, Direction facing, Scene scene) {}
    private record Rhythm(int turn, int close, int waitTicks) {}
    private record Lesson(Site site, Rhythm rhythm, long observed) {}
    private static final class History {
        Lesson first, learned;
        void add(Lesson sample) {
            if (fresh(first, sample.observed) && first.rhythm.equals(sample.rhythm)) learned = sample;
            first = sample;
        }
    }
    private static final class Passage {
        final Site site;
        final UUID witness;
        final int entry;
        final long start;
        long last, passed = -1, turned = -1, click = -1, closed = -1;
        Vec3 stop;
        Passage(Site site, UUID witness, int entry, long now) {
            this.site = site;
            this.witness = witness;
            this.entry = entry;
            last = start = now;
        }
    }
    private static final class Profile {
        final EnumMap<Scene,History> rhythms = new EnumMap<>(Scene.class);
        Passage passage;
    }

    private static final LinkedHashMap<UUID,Profile> PROFILES = new LinkedHashMap<>(128,.75f,true);
    private static final WeakHashMap<ImpostorEntity,DoorHabit> ACTORS = new WeakHashMap<>();

    static void clear() {
        PROFILES.clear();
        ACTORS.clear();
    }

    static void interrupt(UUID id) {
        Profile profile = PROFILES.get(id);
        if (profile != null) profile.passage = null;
    }

    private static boolean fresh(Lesson lesson, long now) {
        return lesson != null && now >= lesson.observed && now-lesson.observed <= ImpostorMemory.LIFETIME;
    }

    private static Scene scene(BlockState state) {
        var block = state.getBlock();
        if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft")) return null;
        if (block.getClass()==FenceGateBlock.class && !state.getValue(FenceGateBlock.POWERED)) return Scene.GATE;
        if (block.getClass()==DoorBlock.class && ((DoorBlock)block).type().canOpenByHand()
                && !state.getValue(DoorBlock.POWERED) && state.getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER)
            return Scene.DOOR;
        return null;
    }

    private static boolean open(BlockState state) {
        return state.getValue(BlockStateProperties.OPEN);
    }

    private static double offset(Site site, ServerPlayer player) {
        var at = site.at;
        return site.facing.getAxis()==Direction.Axis.X ? player.getX()-at.getX()-.5 : player.getZ()-at.getZ()-.5;
    }

    static boolean witness(LivingEntity observer, ServerPlayer player, BlockPos at, double range) {
        if (observer instanceof ImpostorEntity imp) {
            if (imp.isExposed() || imp.isMelting()) return false;
        } else if (!MimicryCapabilityProvider.get(observer).map(cap -> cap.isShell() && !cap.isExposed()).orElse(false)) {
            return false;
        }
        return ImpostorMemory.sees(observer,player,range,.2) && ImpostorMemory.seesBlock(observer,at,range);
    }

    static void observe(ServerPlayer player) {
        UUID id = player.getUUID();
        Profile profile = PROFILES.get(id);
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (!player.isAlive() || player.isSpectator() || player.isInvisible() || player.isPassenger()) {
            interrupt(id);
            return;
        }
        Passage p = profile == null ? null : profile.passage;
        if (p != null) {
            if (!advance(level,player,profile,p,now)) profile.passage = null;
            return;
        }
        BlockPos at = player.blockPosition();
        if (!level.isLoaded(at)) return;
        BlockState state = level.getBlockState(at);
        Scene kind = scene(state);
        if (kind == null || !open(state)) return;
        Site site = new Site(level.dimension(),at,state.getValue(BlockStateProperties.HORIZONTAL_FACING),kind);
        double side = offset(site,player);
        if (Math.abs(side)<.045) return;
        for (var observer : ImpostorManager.collectActiveSwarmWithin(level,player.position(),16)) {
            if (!witness(observer,player,at,16)) continue;
            if (profile == null) {
                profile = new Profile();
                PROFILES.put(id,profile);
                if (PROFILES.size()>128) PROFILES.remove(PROFILES.keySet().iterator().next());
            }
            profile.passage = new Passage(site,observer.getUUID(),side>0 ? 1 : -1,now);
            break;
        }
    }

    // An open-to-closed state change alone cannot identify who used the door.
    static void clicked(ServerPlayer player, BlockPos pos, BlockState state) {
        Profile profile = PROFILES.get(player.getUUID());
        if (profile == null || profile.passage == null) return;
        Passage p = profile.passage;
        if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF)==DoubleBlockHalf.UPPER)
            pos = pos.below();
        ServerLevel level = player.serverLevel();
        if (!pos.equals(p.site.at) || level.dimension()!=p.site.level || p.passed<0 || p.closed>=0
                || !lookingBack(player,pos) || scene(level.getBlockState(pos))!=p.site.scene || !open(level.getBlockState(pos))) return;
        if (level.getEntity(p.witness) instanceof LivingEntity eye && witness(eye,player,pos,16))
            p.click = level.getGameTime();
    }

    private static boolean lookingBack(ServerPlayer player, BlockPos at) {
        Vec3 toDoor = Vec3.atCenterOf(at).add(0,.35,0).subtract(player.getEyePosition());
        return player.getLookAngle().dot(toDoor.normalize()) > .59;
    }

    private static boolean advance(ServerLevel level, ServerPlayer player, Profile profile, Passage p, long now) {
        Site site = p.site;
        if (now != p.last+1 || now-p.start>110 || level.dimension()!=site.level || !level.isLoaded(site.at)
                || site.at.distToCenterSqr(player.position())>25
                || !(level.getEntity(p.witness) instanceof LivingEntity eye) || !witness(eye,player,site.at,16))
            return false;
        p.last = now;
        BlockState state = level.getBlockState(site.at);
        if (scene(state)!=site.scene || level.hasNeighborSignal(site.at)) return false;
        double distance = -p.entry * offset(site,player);
        if (p.passed<0) {
            if (distance < -.55 || !open(state) || now-p.start>22) return false;
            if (distance >= .55) p.passed = now;
            return true;
        }
        if (distance<.42) return false;
        if (p.turned<0 && (lookingBack(player,site.at) || p.click==now)) p.turned = now;
        if (p.closed<0) {
            if (open(state)) return now-p.passed<=48;
            if (p.turned<0 || p.click<0 || now-p.click>1) return false;
            p.closed = now;
            p.stop = player.position();
        }
        if (open(state)) return false;
        long pause = now-p.closed;
        if (pause<36 && player.position().distanceToSqr(p.stop)<.36) return true;
        // Keep coarse intervals only. A pause before closing and a pause afterwards are distinct.
        Rhythm rhythm = new Rhythm(p.turned-p.passed<9 ? 4 : 13, p.closed-p.turned<12 ? 5 : 17,
                pause<8 ? 0 : pause<23 ? 12 : 32);
        profile.rhythms.computeIfAbsent(site.scene,k -> new History()).add(new Lesson(site,rhythm,now));
        return false;
    }

    // The original one-off gate gesture also belongs to the live encounter, never the saved trail.
    private final CompoundTag gate = new CompoundTag();
    private final ResourceKey<Level> dimension;
    private final UUID identity;
    private long lastSeen, retry;
    private Site destination;
    private Rhythm rhythm;
    private BlockPos entry, exit;
    private long started, arrived = -1;
    private boolean aligned, crossed, tried;

    private DoorHabit(ServerLevel level, UUID id) {
        dimension = level.dimension();
        identity = id;
    }

    static DoorHabit of(ServerLevel level, ImpostorEntity imp) {
        DoorHabit actor = ACTORS.get(imp);
        long now = level.getGameTime();
        if (actor == null || level.dimension()!=actor.dimension || now-actor.lastSeen>ImpostorMemory.LIFETIME
                || !java.util.Objects.equals(imp.getMimicProfileUuid(),actor.identity)) {
            actor = new DoorHabit(level,imp.getMimicProfileUuid());
            ACTORS.put(imp,actor);
        }
        if (actor.lastSeen+2<now) actor.destination = null;
        actor.lastSeen = now;
        return actor;
    }

    static void forget(ImpostorEntity imp) { ACTORS.remove(imp); }

    CompoundTag legacy(long now) {
        if (gate.contains("Gate") && now-gate.getCompound("Gate").getLong("After")>ImpostorMemory.LIFETIME)
            gate.remove("Gate");
        return gate;
    }

    private boolean choose(ServerLevel level, ImpostorEntity imp, ServerPlayer companion, long now) {
        Profile profile = PROFILES.get(identity);
        if (profile==null || now<retry || !ImpostorMemory.sees(imp,companion,16,-1)) return false;
        BlockPos feet = companion.blockPosition();
        BlockState nearby = level.getBlockState(feet);
        Scene similar = scene(nearby);
        if (similar != null && open(nearby) && ImpostorMemory.sees(imp,companion,16,.2)
                && ImpostorMemory.seesBlock(imp,feet,16)) {
            History history = profile.rhythms.get(similar);
            if (history!=null && fresh(history.learned,now)) {
                destination = new Site(dimension,feet,nearby.getValue(BlockStateProperties.HORIZONTAL_FACING),similar);
                rhythm = history.learned.rhythm;
            }
        }
        if (destination==null) {
            for (History history : profile.rhythms.values()) {
                Lesson lesson = history.learned;
                if (!fresh(lesson,now) || lesson.site.level!=dimension) continue;
                BlockPos at = lesson.site.at;
                if (!level.isLoaded(at) || at.distToCenterSqr(companion.position())>49
                        || at.distToCenterSqr(imp.position())>100) continue;
                BlockState state = level.getBlockState(at);
                if (!state.isAir() && (scene(state)!=lesson.site.scene || !open(state))) continue;
                destination = lesson.site;
                rhythm = lesson.rhythm;
                break;
            }
        }
        if (destination==null) return false;
        Direction forward = destination.facing;
        BlockPos at = destination.at;
        if (at.relative(forward).distToCenterSqr(imp.position()) < at.relative(forward.getOpposite()).distToCenterSqr(imp.position()))
            forward = forward.getOpposite();
        entry = at.relative(forward.getOpposite());
        exit = at.relative(forward);
        started = now;
        arrived = -1;
        aligned = crossed = tried = false;
        gate.remove("Gate");
        return true;
    }

    private boolean stop(ImpostorEntity imp, long now) {
        imp.getNavigation().stop();
        destination = null;
        retry = now+100;
        return false;
    }

    boolean replay(ServerLevel level, ImpostorEntity imp, ServerPlayer companion) {
        long now = level.getGameTime();
        if (destination==null && !choose(level,imp,companion,now)) return false;
        BlockPos at = destination.at;
        if (!level.isLoaded(at) || now-started>160 || at.distToCenterSqr(companion.position())>16*16)
            return stop(imp,now);
        BlockState state = level.getBlockState(at);
        if (!state.isAir() && scene(state)!=destination.scene) return stop(imp,now);
        if (arrived<0) {
            if (!state.isAir() && !open(state)) return stop(imp,now);
            if (!ImpostorRoute.safe(level,imp,at) || !ImpostorRoute.safe(level,imp,exit))
                return stop(imp,now);
            var nav = imp.getNavigation();
            if (imp.blockPosition().equals(at)) aligned = crossed = true;
            Vec3 approach = Vec3.atBottomCenterOf(entry), goal = Vec3.atBottomCenterOf(exit);
            if (!aligned && imp.position().distanceToSqr(approach)<.23) aligned = true;
            if (!aligned) {
                // An open fence gate can still be classified as a fence by the path evaluator.
                // Navigate to the approach tile, then walk the last two blocks with normal collision.
                if (!ImpostorRoute.safe(level,imp,entry)) return stop(imp,now);
                if (!imp.onGround()) return true;
                if (nav.isDone() || (now-started)%10==0 || !entry.equals(nav.getTargetPos())) {
                    var path = nav.createPath(entry,0);
                    if (path==null || !path.canReach() || !nav.moveTo(path,1.02)) return stop(imp,now);
                }
                return true;
            }
            nav.stop();
            if (!crossed || imp.position().distanceToSqr(goal)>.12) {
                Vec3 point = crossed ? goal : Vec3.atBottomCenterOf(at);
                if (imp.position().distanceToSqr(point)>3) return stop(imp,now);
                imp.getMoveControl().setWantedPosition(point.x,point.y,point.z,1.02);
                return true;
            }
            arrived = now;
        }
        if (imp.position().distanceToSqr(Vec3.atBottomCenterOf(exit))>1) return stop(imp,now);
        long t = now-arrived;
        if (t<rhythm.turn) return true;
        var look = Vec3.atCenterOf(at);
        float facing = (float)Math.toDegrees(Math.atan2(imp.getX()-look.x,look.z-imp.getZ()));
        imp.setYRot(net.minecraft.util.Mth.approachDegrees(imp.getYRot(),facing,46));
        imp.getLookControl().setLookAt(look.x,look.y+.32,look.z,65,40);
        if (t<rhythm.turn+rhythm.close) return true;
        if (!tried) {
            tried = true;
            if (!ImpostorMemory.seesBlock(imp,at,4)) return stop(imp,now);
            if (state.isAir()) {
                imp.swing(InteractionHand.MAIN_HAND);
                for (ServerPlayer watcher : level.players())
                    if (ImpostorMemory.seesBlock(watcher,at,20)) imp.oldHabitWitnessedBy(watcher);
            } else if (open(state)) {
                ImpostorRoute.toggle(level,imp,companion,at,state);
            }
        }
        if (t>=rhythm.turn+rhythm.close+rhythm.waitTicks+(state.isAir()?10:0)) return stop(imp,now);
        if (t>rhythm.turn+rhythm.close+3) imp.getLookControl().setLookAt(companion,25,15);
        return true;
    }
}
