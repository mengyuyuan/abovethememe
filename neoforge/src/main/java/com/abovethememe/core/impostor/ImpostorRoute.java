package com.abovethememe.core.impostor;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/** The gate is a witnessed habit. Only the impostor's own footsteps may leave it on a paper. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ImpostorRoute implements RuleLayer {
    private static final String MEMORY="abovethememe:impostor_route";
    private static final String REPLAY="abovethememe:walking_home";
    private static final String TOKEN="abovethememe:route_ticket";
    private static final String HOME="home";
    private static final String HINT="在足迹末端 5 格内，右键能自行行走的地面生物。沿原路折返，路断即停。";
    private static final int MAX_STEPS=48;

    private static boolean adjacent(BlockPos a, BlockPos b) {
        return Math.abs(a.getX()-b.getX())<=1 && Math.abs(a.getY()-b.getY())<=1
                && Math.abs(a.getZ()-b.getZ())<=1;
    }

    private static void remember(ServerLevel level, ImpostorEntity imp, CompoundTag memory) {
        BlockPos feet=imp.blockPosition();
        if (imp.isPassenger() || !level.isLoaded(feet)
                || level.getBlockState(feet.below()).getCollisionShape(level,feet.below()).isEmpty()) return;
        long[] recent=memory.getLongArray("Trail");
        long next=feet.asLong();
        if (recent.length>0 && recent[recent.length-1]==next) return;
        // Discard disconnected segments after a blind-spot relocation or teleport.
        int count=recent.length>0 && adjacent(BlockPos.of(recent[recent.length-1]),feet)
                ? Math.min(MAX_STEPS-1,recent.length) : 0;
        long[] steps=new long[count+1];
        System.arraycopy(recent,recent.length-count,steps,0,count);
        steps[count]=next;
        memory.putLongArray("Trail",steps);
    }

    public static boolean tick(ServerLevel level, ImpostorEntity imp, @Nullable ServerPlayer nearest) {
        if (!imp.isAlive() || imp.level()!=level || imp.isExposed() || imp.isMelting()) return false;
        var data=imp.getPersistentData();
        String dim=level.dimension().location().toString();
        var memory=data.getCompound(MEMORY);
        if (!dim.equals(memory.getString("Dim"))) {
            memory=new CompoundTag();
            memory.putString("Dim",dim);
            data.put(MEMORY,memory);
        }
        memory.remove("Gate"); // Migrate the old persistent gate hint without losing the creature’s trail.
        remember(level,imp,memory);
        if (!imp.isPlayerDisguise() || nearest==null || nearest.level()!=level || !nearest.isAlive()
                || nearest.isSpectator() || nearest.isInvisible()) return false;
        DoorHabit habit = DoorHabit.of(level,imp);
        return habit.replay(level,imp,nearest) || gateHabit(level,imp,nearest,habit.legacy(level.getGameTime()));
    }

    private static boolean ordinary(BlockState state) {
        return state.getBlock().getClass()==FenceGateBlock.class && !state.getValue(FenceGateBlock.POWERED)
                && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft");
    }

    private static boolean gateHabit(ServerLevel level, ImpostorEntity imp, ServerPlayer viewer, CompoundTag memory) {
        long now=level.getGameTime();
        BlockPos feet=viewer.blockPosition();
        boolean visible=imp.distanceToSqr(viewer)<16*16 && imp.hasLineOfSight(viewer);
        if (visible && level.isLoaded(feet)) {
            BlockState state=level.getBlockState(feet);
            if (ordinary(state) && state.getValue(FenceGateBlock.OPEN)
                    && viewer.mayBuild() && level.mayInteract(viewer,feet) && ImpostorMemory.sees(imp,viewer,16,.2)) {
                var gate=new CompoundTag();
                gate.putLong("At",feet.asLong());
                gate.putString("Kind",BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
                gate.putLong("After",now+80);
                memory.put("Gate",gate);
                return false;
            }
        }
        if (!memory.contains("Gate",Tag.TAG_COMPOUND)) return false;
        CompoundTag gate=memory.getCompound("Gate");
        BlockPos at=BlockPos.of(gate.getLong("At"));
        if (at.distToCenterSqr(viewer.position())>25) gate.putBoolean("Left",true);
        if (!gate.getBoolean("Left") || now<gate.getLong("After") || !visible
                || at.distToCenterSqr(viewer.position())>49 || at.distToCenterSqr(imp.position())>100
                || !level.isLoaded(at)) return false;
        BlockState state=level.getBlockState(at);
        if (!ordinary(state) || !gate.getString("Kind").equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()))
            return false;
        if (!gate.contains("Until")) {
            Direction front=state.getValue(FenceGateBlock.FACING);
            if (at.relative(front).distToCenterSqr(imp.position())>at.relative(front.getOpposite()).distToCenterSqr(imp.position()))
                front=front.getOpposite();
            BlockPos first=at.relative(front).relative(front.getClockWise());
            BlockPos second=at.relative(front).relative(front.getCounterClockWise());
            BlockPos stand=safe(level,imp,first)?first:safe(level,imp,second)?second:null;
            if (stand==null) return false;
            gate.putLong("Stand",stand.asLong());
            gate.putLong("Until",now+95);
        }
        BlockPos stand=BlockPos.of(gate.getLong("Stand"));
        if (now>=gate.getLong("Until") || !safe(level,imp,stand)) {
            memory.remove("Gate");
            return false;
        }
        if (imp.position().distanceToSqr(Vec3.atBottomCenterOf(stand))>.8) {
            if (imp.getNavigation().isDone() || imp.tickCount%10==0)
                imp.getNavigation().moveTo(imp.getNavigation().createPath(stand,0),1.0);
            return true;
        }
        imp.getNavigation().stop();
        if (!gate.getBoolean("Tried")) {
            gate.putBoolean("Tried",true);
            gate.putLong("Until",now+60);
            if (!state.getValue(FenceGateBlock.OPEN)) toggle(level,imp,viewer,at,state);
        }
        imp.getLookControl().setLookAt(viewer,35f,25f);
        imp.oldHabitWitnessedBy(viewer);
        return true;
    }

    // A separate non-operator identity lets claim mods deny the interaction without borrowing a teammate's rights.
    private static final GameProfile GATE_USER=new GameProfile(
            UUID.fromString("2671bd16-5e63-471d-8e70-b9cb32e2d40c"),"[MemeGate]");
    static void toggle(ServerLevel level, ImpostorEntity imp, ServerPlayer viewer, BlockPos at, BlockState state) {
        if (!viewer.mayBuild() || !level.mayInteract(viewer,at) || !EventHooks.canEntityGrief(level,imp)
                || !level.getWorldBorder().isWithinBounds(at) || level.hasNeighborSignal(at)
                || !level.getEntities(imp,new AABB(at)).isEmpty()) return;
        var actor=new FakePlayer(level,GATE_USER);
        actor.moveTo(imp.getX(),imp.getY(),imp.getZ(),imp.getYRot(),0);
        var side=state.getValue(FenceGateBlock.FACING);
        if (!level.mayInteract(actor,at) || !actor.mayUseItemAt(at,side,ItemStack.EMPTY)) return;
        var hit=new BlockHitResult(Vec3.atCenterOf(at),side,at,false);
        var check=CommonHooks.onRightClickBlock(actor,InteractionHand.MAIN_HAND,at,hit);
        if (check.isCanceled() || check.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE || check.getUseItem()==net.neoforged.neoforge.common.util.TriState.FALSE
                || level.getBlockState(at)!=state) return;
        if (com.abovethememe.port.Port.use(state,level,actor,InteractionHand.MAIN_HAND,hit).consumesAction()) imp.swing(InteractionHand.MAIN_HAND);
    }

    @Override public String prefix() { return "route:"; }

    private static boolean local(Focus focus, Mob mob) {
        var player=focus.actor();
        return player.isAlive() && !player.isSpectator() && mob.level()==focus.level()
                && mob.distanceToSqr(player)<=100 && focus.level().mayInteract(player,mob.blockPosition())
                && ConceptKnifeDispatcher.canConceptKnifeCut(player,mob);
    }

    private static long[] route(Focus focus) {
        if (!(focus.target() instanceof ImpostorEntity imp) || !local(focus,imp)) return new long[0];
        var memory=imp.getPersistentData().getCompound(MEMORY);
        if (!focus.level().dimension().location().toString().equals(memory.getString("Dim"))) return new long[0];
        long[] trail=memory.getLongArray("Trail");
        return trail.length>=2 && trail.length<=MAX_STEPS && adjacent(BlockPos.of(trail[trail.length-1]),imp.blockPosition())
                ? trail : new long[0];
    }

    @Override public void list(Focus focus,List<TraitEntry> entries) {
        if (route(focus).length>0) row(entries,HOME,"[记忆] 它记得的归途",HINT);
    }

    @Override public ItemStack cut(Focus focus,String key) {
        if (!HOME.equals(key)) return ItemStack.EMPTY;
        long[] trail=route(focus);
        if (trail.length==0) return ItemStack.EMPTY;
        ItemStack paper=paper(HOME,"它记得的归途",HINT);
        StackData.getOrCreateTag(paper).putUUID(TOKEN,Routes.get(focus.level()).issue(trail));
        DoorHabit.forget((ImpostorEntity)focus.target());
        focus.target().getPersistentData().remove(MEMORY);
        return paper;
    }

    @Override public boolean apply(Focus focus,ItemStack paper,String key) {
        if (!HOME.equals(key) || !StackData.hasTag(paper) || !StackData.getTag(paper).hasUUID(TOKEN)
                || !(focus.target() instanceof PathfinderMob mob) || mob instanceof ImpostorEntity
                || !(mob.getNavigation() instanceof GroundPathNavigation) || !local(focus,mob)
                || mob.isNoAi() || mob.isVehicle() || mob.isPassenger() || mob.isLeashed() || mob.isInWaterOrBubble()
                || mob.getPersistentData().contains(REPLAY)
                || mob instanceof OwnableEntity pet && pet.getOwnerUUID()!=null && !pet.getOwnerUUID().equals(focus.actor().getUUID()))
            return false;
        var routes=Routes.get(focus.level());
        var token=StackData.getTag(paper).getUUID(TOKEN);
        var steps=routes.trails.get(token);
        if (steps==null || BlockPos.of(steps[steps.length-1]).distToCenterSqr(mob.position())>25) {
            focus.actor().displayClientMessage(Component.literal("请在切下归途的维度和足迹末端附近使用有效的纸。"),true);
            return false;
        }
        var tag=new CompoundTag();
        tag.putLongArray("Trail",steps);
        tag.putInt("Next",steps.length-1);
        tag.putString("Dim",focus.level().dimension().location().toString());
        tag.putUUID("Owner",focus.actor().getUUID());
        mob.getPersistentData().put(REPLAY,tag);
        ensureGoal(mob);
        routes.trails.remove(token);
        routes.setDirty();
        return true;
    }

    /** Opaque one-use tickets keep coordinates off the item and invalidate stale copies. */
    private static final class Routes extends SavedData {
        private static final int CAP=1024;
        final LinkedHashMap<UUID,long[]> trails=new LinkedHashMap<>();
        static Routes get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(Routes::new, (tag, provider) -> Routes.load(tag)), "abovethememe_impostor_routes");
        }
        UUID issue(long[] steps) {
            if (trails.size()>=CAP) trails.remove(trails.keySet().iterator().next());
            UUID id=UUID.randomUUID();
            trails.put(id,steps.clone());
            setDirty();
            return id;
        }
        @Override public CompoundTag save(CompoundTag out, net.minecraft.core.HolderLookup.Provider registries) {
            var rows=new net.minecraft.nbt.ListTag();
            trails.forEach((id,trail)->{
                CompoundTag row=new CompoundTag();
                row.putUUID("Id",id);
                row.putLongArray("Trail",trail);
                rows.add(row);
            });
            out.put("Routes",rows);
            return out;
        }
        static Routes load(CompoundTag tag) {
            var routes=new Routes();
            var rows=tag.getList("Routes",Tag.TAG_COMPOUND);
            for (int i=0;i<Math.min(rows.size(),CAP);i++) {
                var row=rows.getCompound(i);
                var trail=row.getLongArray("Trail");
                if (row.hasUUID("Id") && trail.length>=2 && trail.length<=MAX_STEPS)
                    routes.trails.put(row.getUUID("Id"),trail);
            }
            return routes;
        }
    }

    static boolean safe(ServerLevel level,Mob mob,BlockPos at) {
        if (!level.hasChunksAt(at.offset(-1,-1,-1),at.offset(1,2,1)) || !level.getWorldBorder().isWithinBounds(at)
                || !mob.isWithinRestriction(at)) return false;
        var feet=level.getBlockState(at);
        var floor=level.getBlockState(at.below());
        return feet.getFluidState().isEmpty() && floor.isFaceSturdy(level,at.below(),Direction.UP)
                && !feet.isBurning(level,at) && !floor.isBurning(level,at.below())
                && level.noCollision(mob,mob.getDimensions(mob.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(at)));
    }

    @SubscribeEvent public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof Mob mob
                && mob.getPersistentData().contains(REPLAY)) ensureGoal(mob);
    }

    private static void ensureGoal(Mob mob) {
        if (mob.goalSelector.getAvailableGoals().stream().noneMatch(w->w.getGoal() instanceof ReturnHome))
            mob.goalSelector.addGoal(0,new ReturnHome(mob));
    }

    private static final class ReturnHome extends Goal {
        private final Mob mob;
        ReturnHome(Mob mob) {
            this.mob=mob;
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        }
        @Override public boolean canUse() { return mob.getPersistentData().contains(REPLAY); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void start() { mob.getNavigation().stop(); }
        @Override public void stop() { mob.getNavigation().stop(); }
        private void finish() {
            mob.getPersistentData().remove(REPLAY);
            stop();
        }
        @Override public void tick() {
            var level=(ServerLevel)mob.level();
            var replay=mob.getPersistentData().getCompound(REPLAY);
            long[] trail=replay.getLongArray("Trail");
            int i=replay.getInt("Next");
            if (i<0 || i>=trail.length || trail.length>MAX_STEPS || mob.isVehicle() || mob.isPassenger()
                    || mob.isLeashed() || mob.isInWaterOrBubble() || mob.hurtTime>0 || mob.getTarget()!=null
                    || !level.dimension().location().toString().equals(replay.getString("Dim"))
                    || mob instanceof OwnableEntity pet && pet.getOwnerUUID()!=null
                            && !pet.getOwnerUUID().equals(replay.getUUID("Owner"))) {
                finish();
                return;
            }
            BlockPos next=BlockPos.of(trail[i]);
            Vec3 point=Vec3.atBottomCenterOf(next);
            double dist=mob.position().distanceToSqr(point);
            if (dist<.36) {
                if (i==0) {
                    finish();
                    return;
                }
                replay.putInt("Next",i-1);
                replay.putInt("Delay",0);
                return;
            }
            int delay=replay.getInt("Delay");
            if (delay>=60 || dist>36 || !safe(level,mob,next)) {
                finish();
                return;
            }
            replay.putInt("Delay",delay+1);
            mob.getLookControl().setLookAt(point.x,point.y+mob.getEyeHeight(),point.z,35,20);
            // Vanilla moveTo(x,y,z,...) stops one block short, which would skip adjacent footprints.
            if (dist<=3 && Math.abs(point.y-mob.getY())<.55) {
                mob.getNavigation().stop();
                mob.getMoveControl().setWantedPosition(point.x,point.y,point.z,1.0);
            } else if (delay%8==0) {
                var path=mob.getNavigation().createPath(next,0);
                if (path!=null && path.canReach() && path.getNodeCount()<= (i==trail.length-1 ? 9 : 4))
                    mob.getNavigation().moveTo(path,1.1);
            }
        }
    }
}
