package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.dayun.DayunHunt;
import com.abovethememe.core.dayun.DayunManager;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.world.DayunWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DayunHuntGameTest {
    private static final String BATCH="dayun_hunt";

    private record Road(ServerLevel level,BlockPos base,Vec3 start,Vec3 end) {
        Road(GameTestHelper h) {
            this(h.getLevel(),h.absolutePos(new BlockPos(5,3,1)),
                    Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,3,1))),
                    Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,3,10))));
            for (var p:BlockPos.betweenClosed(base.offset(-3,-1,-1),base.offset(3,-1,10)))
                level.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
        }
        boolean clear() { return DayunHunt.lane(level,start,end); }
    }

    @GameTest(template="arena",batch=BATCH)
    public static void laneChecksRoofSideAndMissingSupport(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var road=new Road(h);
            h.assertTrue(road.clear(),"A straight road was rejected");
            for (var obstruction:new BlockPos[]{road.base.offset(1,0,5),road.base.offset(0,2,5)}) {
                road.level.setBlockAndUpdate(obstruction,Blocks.STONE.defaultBlockState());
                h.assertFalse(road.clear(),"Truck body crossed "+obstruction);
                road.level.removeBlock(obstruction,false);
            }
            road.level.removeBlock(road.base.offset(0,-1,4),false);
            h.assertFalse(road.clear(),"A missing support tile was ignored");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void managerRefusesEnclosureThenProjectsBehindTarget(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var road=new Road(h);
            var target=KnifeRuleGameTest.actor(h);
            target.moveTo(road.end.x,road.end.y,road.end.z,0,0);
            var isolated=new DayunWorldData();
            isolated.setContained(true);
            var roof=road.base.offset(0,2,9);
            road.level.setBlockAndUpdate(roof,Blocks.STONE.defaultBlockState());
            h.assertTrue(!DayunManager.spawnBlindSpotTruck(road.level,target,isolated)
                    && isolated.isContained() && isolated.getActiveTruckUuid()==null,
                    "Blocked box release changed the saved truck or containment state");
            road.level.removeBlock(roof,false);
            h.assertTrue(DayunManager.spawnBlindSpotTruck(road.level,target,isolated)
                    && !isolated.isContained() && isolated.getActiveTruckUuid()!=null,"Open road refused a box release");
            var projected=road.level.getEntity(isolated.getActiveTruckUuid());
            try {
                h.assertTrue(projected instanceof DayunTruckEntity && projected.getZ()<target.getZ()
                        && DayunHunt.lane(road.level,projected.position(),target.position()),"Projection missed its blind-side lane");
            } finally {
                if (projected!=null) projected.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void distractedTurnReleasesStakeoutAfterWitnessLooksAway(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var road=new Road(h);
            var target=KnifeRuleGameTest.actor(h);
            var witness=KnifeRuleGameTest.actor(h);
            target.moveTo(road.end.x,road.end.y,road.end.z,0,0);
            witness.moveTo(road.end.x+1,road.end.y,road.end.z,180,0);
            var truck=ModEntities.DAYUN_TRUCK.get().create(road.level);
            truck.moveTo(road.start.x,road.start.y,road.start.z,0,0);
            truck.beginAmbush(target,0);
            truck.lieInWait();
            var state=DayunWorldData.get(road.level.getServer());
            boolean wasContained=state.isContained();
            UUID original=state.getActiveTruckUuid();
            try {
                state.setContained(false);
                state.setActiveTruckUuid(truck.getUUID());
                road.level.players().add(witness);
                h.assertTrue(DayunHunt.watched(road.level,road.start),"Missing rear guard");
                h.assertFalse(DayunHunt.distracted(target),"Idle target reported busy");
                target.setShiftKeyDown(true);
                target.setXRot(72);
                h.assertTrue(DayunHunt.distracted(target),"Bridge-building posture did not count");
                for(int i=0;i<55;i++) truck.tick();
                h.assertTrue(!truck.isRemoved() && truck.saveWithoutId(new CompoundTag()).getInt("stakeout")==125
                        && truck.getStateTicks()==0,"A watcher failed to hold back the charge");
                witness.setYRot(0);
                h.assertFalse(DayunHunt.watched(road.level,road.start),"Turning away did not open the lane");
                for(int i=0;i<6;i++) truck.tick();
                h.assertTrue(truck.getStateTicks()==1 && truck.getDayunState()==DayunTruckEntity.STATE_TELEGRAPH
                        && truck.position().distanceToSqr(road.start)<.001,"Skipped the stationary warning after release");
                for(int i=0;i<19;i++) truck.tick();
                h.assertTrue(truck.getDayunState()==DayunTruckEntity.STATE_TRUCK_CHARGE,"Did not charge after telegraph");
            } finally {
                road.level.players().remove(witness);
                truck.discard();
                state.setContained(wasContained);
                state.setActiveTruckUuid(original);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void occludedAndSpectatorViewsDontExposeTheTruck(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var road=new Road(h);
            var observer=KnifeRuleGameTest.actor(h);
            observer.moveTo(road.end.x,road.end.y,road.end.z,180,0);
            h.assertTrue(DayunHunt.seenBy(observer,road.start),"Missing direct view");
            var screen=road.base.offset(0,1,4);
            road.level.setBlockAndUpdate(screen,Blocks.STONE.defaultBlockState());
            h.assertFalse(DayunHunt.seenBy(observer,road.start),"Stone did not occlude the truck");
            road.level.removeBlock(screen,false);
            observer.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            h.assertFalse(DayunHunt.seenBy(observer,road.start),"A spectator prevented a hunt");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void wildBodyCanReturnButNotWhileBeingTrackedOrTamed(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var road=new Road(h);
            var state=new DayunWorldData();
            var flat=ModEntities.DAYUN_FLAT.get().create(road.level);
            flat.setPos(road.start);
            flat.attachToSurface(road.base.below(),Direction.UP,0,0,false);
            state.setActiveFlat(flat.getUUID(),road.level.dimension().location().toString(),flat.blockPosition());
            h.assertFalse(DayunHunt.protectedFlat(state,flat),"Unattended wild body cannot hunt again");
            var track=KnifeRuleGameTest.actor(h);
            track.moveTo(road.end);
            road.level.players().add(track);
            try {
                Flat2dCapabilityProvider.get(track).orElseThrow().set2d(true);
                h.assertTrue(DayunHunt.protectedFlat(state,flat),"2D searcher lost the body");
                Flat2dCapabilityProvider.get(track).orElseThrow().set2d(false);
                h.assertFalse(DayunHunt.protectedFlat(state,flat),"3D passer-by prevented recurrence");
                h.assertTrue(track.startRiding(flat,true) && DayunHunt.protectedFlat(state,flat),"Rider lost an untamed truck");
            } finally {
                track.stopRiding();
                road.level.players().remove(track);
            }
            flat.attachToSurface(road.base.below(),Direction.UP,0,1,false);
            h.assertTrue(DayunHunt.protectedFlat(state,flat),"Local taming progress ignored");
            state.setFlatTameProgress(1);
            h.assertTrue(DayunHunt.protectedFlat(state,null),"Unloaded partially tamed truck recycled");
            state.setFlatTamed(true);
            h.assertTrue(DayunHunt.protectedFlat(DayunWorldData.load(state.save(new CompoundTag(),com.abovethememe.port.Port.registries())),null),
                    "Restored tame truck recycled");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void obsoleteProjectionDoesNotChargeAfterReload(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var road=new Road(h);
            var truck=ModEntities.DAYUN_TRUCK.get().create(road.level);
            var target=EntityType.COW.create(road.level);
            target.moveTo(road.end);
            truck.moveTo(road.start.x,road.start.y,road.start.z,0,0);
            truck.beginAmbush(target,0);
            truck.lieInWait();
            var old=truck.saveWithoutId(new CompoundTag());
            var reloaded=ModEntities.DAYUN_TRUCK.get().create(road.level);
            reloaded.load(old);
            h.assertTrue(reloaded.saveWithoutId(new CompoundTag()).getInt("stakeout")==180,"Forgot stakeout on unload");
            reloaded.tick();
            h.assertTrue(reloaded.isRemoved(),"Obsolete natural projection charged after reload");
            h.succeed();
        });
    }
}
