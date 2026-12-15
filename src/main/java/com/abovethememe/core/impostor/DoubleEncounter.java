package com.abovethememe.core.impostor;

import com.abovethememe.entity.ImpostorEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Keep two copies of a name out of an ordinary travelling party's view.
 * Use positions, not just eye rays: a nametag can be read through a wall. */
public final class DoubleEncounter {
    private DoubleEncounter() {}
    private static final int NAME = 64;
    private static final int WARNING = NAME + 16;

    private static ServerPlayer sharedViewer(ServerLevel level, Vec3 at, ServerPlayer real) {
        ServerPlayer nearest = null;
        double closest = NAME * NAME;
        for (var viewer : level.players()) {
            if (viewer == real || !viewer.isAlive() || viewer.isSpectator()) continue;
            double distance = viewer.position().distanceToSqr(at);
            if (distance <= closest && viewer.distanceToSqr(real) <= WARNING * WARNING) {
                closest = distance;
                nearest = viewer;
            }
        }
        return nearest;
    }

    public static boolean risk(ServerLevel level, Vec3 at, ServerPlayer real) {
        if (real == null || real.level() != level || !real.isAlive() || real.isSpectator()) return false;
        double distance = real.position().distanceToSqr(at);
        if (distance <= WARNING * WARNING) return true;
        return distance <= (NAME + WARNING) * (NAME + WARNING) && sharedViewer(level, at, real) != null;
    }

    static boolean unsafeReturn(ServerLevel level, ImpostorEntity imp) {
        if (!imp.isPlayerDisguise() || imp.isMelting()
                || imp.getBehaviorMode() == ImpostorEntity.BehaviorMode.SELF_CONTAINING) return false;
        var id = imp.getMimicProfileUuid();
        return id != null && risk(level, imp.position(), level.getServer().getPlayerList().getPlayer(id));
    }

    public static boolean retreat(ServerLevel level, ImpostorEntity imp, ServerPlayer real) {
        if (risk(level, imp.position(), real)) return true;
        // A remembered errand may already be taking the double back towards its original.
        var nav = imp.getNavigation();
        if (nav.isDone()) return false;
        var end = nav.getTargetPos();
        return end != null && risk(level, Vec3.atBottomCenterOf(end), real);
    }

    private static boolean hidden(ServerLevel level, ServerPlayer viewer, Vec3 eye) {
        return level.clip(new ClipContext(viewer.getEyePosition(), eye, ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.BLOCK;
    }

    /** Pick a real walking destination. A corner that breaks the common sightline
     * is better than walking in front of both people for another ten blocks. */
    public static void walkAway(ServerLevel level, ImpostorEntity imp, ServerPlayer real) {
        var viewer = sharedViewer(level, imp.position(), real);
        // A straight exit also works in a narrow corridor where random samples tend to hit walls.
        var delta = imp.position().subtract(real.position());
        var straight = imp.position().add(new Vec3(delta.x, 0, delta.z).normalize().scale(6));
        var foot = BlockPos.containing(straight);
        var nav = imp.getNavigation();
        boolean clear = delta.horizontalDistanceSqr() > .01 && level.isLoaded(foot)
                && level.getBlockState(foot.below()).isFaceSturdy(level,foot.below(),net.minecraft.core.Direction.UP)
                && level.noCollision(imp, imp.getBoundingBox().move(straight.subtract(imp.position())));
        Vec3 best = null;
        double highest = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; i++) {
            Vec3 away = viewer != null && i % 2 == 1 ? viewer.position() : real.position();
            var exit = DefaultRandomPos.getPosAway(imp, 12, 3, away);
            if (exit == null || !level.isLoaded(BlockPos.containing(exit))) continue;
            double gain = exit.distanceTo(real.position()) - imp.distanceTo(real);
            if (gain < -1) continue;
            var eye = exit.add(0, imp.getEyeHeight(), 0);
            double score = gain;
            if (viewer != null) {
                score += exit.distanceTo(viewer.position()) - imp.distanceTo(viewer);
                if (hidden(level, viewer, eye)) score += 40;
            }
            if (hidden(level, real, eye)) score += 22;
            if (score > highest) {
                highest = score;
                best = exit;
            }
        }
        if (best != null) {
            var path = nav.createPath(BlockPos.containing(best), 0);
            if (path != null && path.canReach() && nav.moveTo(path, 1.08)) return;
        }
        if (clear) nav.moveTo(straight.x, straight.y, straight.z, 1.08);
    }
}
