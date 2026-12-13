package com.abovethememe.core.dayun;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.network.FoldBridgePacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Parallel projection onto the horizontal axis of a spyglass sight.
 * Dropping the depth coordinate joins two top faces without editing the intervening blocks. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class FoldBridge {
    private FoldBridge() {}
    private static final int RANGE = 40;
    private static final int LIFE = 600;
    private static final String MARK_TICK = "abovethememe:bridge_mark_at";
    private static final Map<ServerLevel,Map<UUID,Pair>> PAIRS = new WeakHashMap<>();

    public static double offset(BlockPos a,BlockPos b,float yaw) {
        double r = Math.toRadians(yaw);
        return -(b.getX()-a.getX())*Math.cos(r) - (b.getZ()-a.getZ())*Math.sin(r);
    }

    public static float turn(BlockPos a,BlockPos b,float yaw) {
        float target=(float)Math.toDegrees(Math.atan2(a.getX()-b.getX(),b.getZ()-a.getZ()));
        float delta=Mth.wrapDegrees(target-yaw);
        return delta>90 ? delta-180 : delta< -90 ? delta+180 : delta;
    }

    private static final class Pair {
        final int ownerId;
        final BlockPos a;
        final Block first;
        BlockPos b;
        Block second;
        long expiry, lastTick=Long.MIN_VALUE;
        int progress, lastSent=-2;
        boolean open;
        Pair(ServerPlayer p,BlockPos start) {
            a=start.immutable();
            first=p.level().getBlockState(a).getBlock();
            ownerId=p.getId();
            expiry=p.level().getGameTime()+1200;
        }
        FoldBridgePacket make(int phase,int ticks) {
            return new FoldBridgePacket(ownerId,a,b==null?a:b,phase,ticks);
        }
        boolean near(ServerPlayer player) {
            return a.distToCenterSqr(player.position())<=64*64 || b!=null && b.distToCenterSqr(player.position())<=64*64;
        }
        void publish(ServerLevel level,boolean clear) {
            var packet=make(clear?0:3,clear?0:(int)(expiry-level.getGameTime()));
            for (var player : level.players())
                if (player.getId()==ownerId || ((clear || near(player)) && open))
                    ModNetwork.sendToPlayer(player,packet);
        }
        boolean valid(ServerLevel level) {
            return level.getGameTime()<expiry && surface(level,a) && level.getBlockState(a).is(first)
                    && (b==null || surface(level,b) && level.getBlockState(b).is(second));
        }
    }

    private static boolean equipped(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.getMainHandItem().is(Items.SPYGLASS)
                && p.getOffhandItem().is(Items.PAPER) && !StackData.hasTag(p.getOffhandItem());
    }

    private static boolean surface(ServerLevel level,BlockPos at) {
        if (!level.isLoaded(at) || !level.getWorldBorder().isWithinBounds(at)
                || level.isOutsideBuildHeight(at.above()) || VoidPrisonManager.isPosInsideAnyPrison(level,at)
                || VoidPrisonManager.isPosInsideAnyPrison(level,at.above())) return false;
        BlockState state=level.getBlockState(at), air=level.getBlockState(at.above());
        var category=Flat2dSurfaceMatrix.classify(null,at,state);
        return category!=Flat2dSurfaceMatrix.SurfaceCategory.HOT_HAZARD
                && category!=Flat2dSurfaceMatrix.SurfaceCategory.SHARP_CUTTER
                && category!=Flat2dSurfaceMatrix.SurfaceCategory.SLIME
                && state.isCollisionShapeFullBlock(level,at) && state.getFluidState().isEmpty()
                && !state.isBurning(level,at) && !air.isBurning(level,at.above())
                && air.getCollisionShape(level,at.above()).isEmpty() && air.getFluidState().isEmpty();
    }

    private static Vec3 top(BlockPos at) { return Vec3.atCenterOf(at).add(0,.62,0); }

    private static boolean clear(ServerPlayer p,Vec3 origin,Vec3 dest) {
        var sl=p.serverLevel();
        if (!sl.hasChunksAt(BlockPos.containing(origin),BlockPos.containing(dest))) return false;
        return sl.clip(new ClipContext(origin,dest,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS;
    }

    /** Same height, separate ends, clear passage above the gap. */
    private static boolean usable(ServerPlayer p,BlockPos a,BlockPos b) {
        return a.getY()==b.getY() && a.distSqr(b)>=4 && a.distSqr(b)<=24*24
                && surface(p.serverLevel(),a) && surface(p.serverLevel(),b)
                && p.serverLevel().mayInteract(p,a) && p.serverLevel().mayInteract(p,b)
                && clear(p,top(a),top(b));
    }

    private static void hint(ServerPlayer p,String message) {
        p.displayClientMessage(Component.literal(message),true);
    }

    public static void mark(ServerPlayer p) {
        if (!equipped(p) || !p.isScoping() || !Float.isFinite(p.getYRot()) || !Float.isFinite(p.getXRot())) return;
        var sl=p.serverLevel();
        long now=sl.getGameTime();
        var data=p.getPersistentData();
        long dt=now-data.getLong(MARK_TICK);
        if (data.contains(MARK_TICK) && dt>=0 && dt<3) return;
        data.putLong(MARK_TICK,now);
        var eye=p.getEyePosition();
        var end=eye.add(p.getLookAngle().scale(RANGE));
        // Limit the ray to already-loaded chunks, including when the view distance is small.
        for (int i=1;i<=RANGE;i++) {
            var point=eye.add(p.getLookAngle().scale(i));
            if (!sl.isLoaded(BlockPos.containing(point))) {
                end=eye.add(p.getLookAngle().scale(i-1));
                break;
            }
        }
        var hit=sl.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if (hit.getType()!=HitResult.Type.BLOCK) {
            cancel(p);
            hint(p,"折景桥 · 已收镜清除");
            return;
        }
        select(p,hit.getBlockPos());
    }

    private static void select(ServerPlayer p,BlockPos at) {
        ServerLevel level=p.serverLevel();
        if (!surface(level,at) || !level.mayInteract(p,at) || at.distToCenterSqr(p.position())>41*41) {
            hint(p,"请选择顶面露空的完整方块");
            return;
        }
        var all=PAIRS.computeIfAbsent(level,k->new LinkedHashMap<>());
        var id=p.getUUID();
        var pair=all.get(id);
        if (pair==null || pair.b!=null || !pair.valid(level)) {
            if (pair!=null) pair.publish(level,true);
            pair=new Pair(p,at);
            all.put(id,pair);
            ModNetwork.sendToPlayer(p,pair.make(1,0));
            hint(p,"已记住近端 · 举镜左键标记另一端");
        } else if (pair.a.equals(at)) {
            cancel(p);
            hint(p,"折景桥 · 已取消选点");
        } else if (usable(p,pair.a,at)) {
            pair.b=at.immutable();
            pair.second=level.getBlockState(at).getBlock();
            pair.expiry=level.getGameTime()+1200;
            ModNetwork.sendToPlayer(p,pair.make(2,0));
            hint(p,"站在桥头外侧 · 举镜让两端重合");
        } else {
            hint(p,"两端应等高，相距 2 到 24 格，中间无遮挡。已保留第一点");
        }
    }

    private static boolean framed(ServerPlayer p,Pair bridge) {
        Vec3 eye=p.getEyePosition(), a=top(bridge.a), b=top(bridge.b);
        Vec3 axis=p.getLookAngle().multiply(1,0,1).normalize();
        if (eye.y<a.y || axis.lengthSqr()<.9 || p.getXRot() > 65 || p.getXRot() < -10) return false;
        Vec3 distant=eye.distanceToSqr(a)>eye.distanceToSqr(b)?a:b;
        if (distant.subtract(eye).normalize().dot(p.getLookAngle())<.94) return false;
        for (Vec3 target : new Vec3[]{a,b}) {
            Vec3 line=target.subtract(eye);
            if (line.lengthSqr()>RANGE*RANGE || line.multiply(1,0,1).normalize().dot(axis)<.94
                    || !clear(p,eye,target)) return false;
        }
        return true;
    }

    @SubscribeEvent public static void playerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    public static void tick(ServerPlayer p) {
        ServerLevel level=p.serverLevel();
        var map=PAIRS.get(level);
        if (map==null) return;
        var bridge=map.get(p.getUUID());
        if (bridge==null) return;
        long now=level.getGameTime();
        if (bridge.lastTick==now) return;
        bridge.lastTick=now;
        if (!p.isAlive() || p.isSpectator() || !bridge.valid(level) || !bridge.near(p)
                || (bridge.open && now%5==0 && !usable(p,bridge.a,bridge.b))) {
            cancel(p);
            return;
        }
        if (bridge.b==null) {
            if (now%40==0) ModNetwork.sendToPlayer(p,bridge.make(1,0));
            return;
        }
        if (bridge.open) {
            if (now%20==0) bridge.publish(level,false);
            return;
        }
        boolean scoping=equipped(p) && p.isScoping();
        boolean visible=scoping && framed(p,bridge);
        boolean aligned=visible && Math.abs(offset(bridge.a,bridge.b,p.getYRot()))<=.70;
        bridge.progress=aligned ? bridge.progress+1 : 0;
        int feedback=scoping && !visible ? -1 : bridge.progress;
        if (feedback!=bridge.lastSent || now%10==0) {
            ModNetwork.sendToPlayer(p,bridge.make(2,feedback));
            bridge.lastSent=feedback;
        }
        if (bridge.progress<8) return;
        if (!usable(p,bridge.a,bridge.b)) {
            cancel(p);
            return;
        }
        for (var existing : map.values()) {
            if (!existing.open || !existing.valid(level)) continue;
            if (existing.a.equals(bridge.a) || existing.b.equals(bridge.a)
                    || existing.a.equals(bridge.b) || existing.b.equals(bridge.b)) {
                hint(p,"这里已有折景桥");
                cancel(p);
                return;
            }
        }
        bridge.open=true;
        bridge.expiry=now+LIFE;
        bridge.publish(level,false);
        level.playSound(null,bridge.a,SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.7f,.8f);
        hint(p,"两端已重合 · 二维贴地，朝另一端走过边缘");
    }

    public static boolean cross(ServerPlayer p,IFlat2dCapability cap,BlockPos support,Direction face,Vec3 step,Vec3 next) {
        if (face!=Direction.UP || VoidPrisonManager.isImprisoned(p.getUUID()) || !cap.is2d() || cap.getSurfaceMode()!=IFlat2dCapability.SurfaceMode.SURFACE_CLING
                || !support.equals(cap.getAttachedBlockPos()) || cap.getAttachedFace()!=face
                || support.distToCenterSqr(p.position())>2.25 || step.horizontalDistanceSqr()<.001
                || (next.x>=support.getX() && next.x<support.getX()+1 && next.z>=support.getZ() && next.z<support.getZ()+1))
            return false;
        ServerLevel sl=p.serverLevel();
        var map=PAIRS.get(sl);
        if (map==null) return false;
        for (var bridge : map.values()) {
            if (!bridge.open) continue;
            var target=support.equals(bridge.a)?bridge.b:support.equals(bridge.b)?bridge.a:null;
            if (target==null || !bridge.valid(sl) || !usable(p,support,target)
                    || step.normalize().dot(top(target).subtract(top(support)).normalize())<.76) continue;
            if (!Flat2dPhysicsHandler.landOnFace(p,cap,target,Direction.UP)) return false;
            sl.playSound(null,target,SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.55f,1.2f);
            return true;
        }
        return false;
    }

    public static void cancel(ServerPlayer p) {
        var map=PAIRS.get(p.serverLevel());
        if (map==null) return;
        var pair=map.remove(p.getUUID());
        if (pair!=null) pair.publish(p.serverLevel(),true);
    }

    @SubscribeEvent public static void removed(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel sl && event.getEntity() instanceof ServerPlayer p) {
            var map=PAIRS.get(sl);
            var old=map==null?null:map.remove(p.getUUID());
            if (old!=null) old.publish(sl,true);
        }
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel sl) PAIRS.remove(sl);
    }
}
