package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.world.DayunWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class CrossroadGameTest {
    public enum Case { OPEN, WATCHED, BLOCKED, TAMED, PAPER, CUT, DETOUR }

    public static void run(GameTestHelper h, ServerPlayer witness, Case mode) {
        var level = h.getLevel();
        var base = h.absolutePos(new BlockPos(5,3,1));
        for (var p : BlockPos.betweenClosed(base.offset(-5,-1,-1),base.offset(6,-1,10)))
            level.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
        for (var p : BlockPos.betweenClosed(base.offset(-4,0,2),base.offset(-4,1,10)))
            level.setBlockAndUpdate(p,Blocks.STONE_BRICKS.defaultBlockState());
        var state = DayunWorldData.get(level.getServer());
        boolean held = state.isContained();
        h.assertTrue(state.getActiveFlatUuid()==null && state.getActiveTruckUuid()==null,"Occupied world");
        state.setContained(false);
        var target = EntityType.COW.create(level);
        Vec3 start = Vec3.atBottomCenterOf(base.offset(0,0,9));
        target.moveTo(start.x,start.y,start.z,0,0);
        target.setNoAi(true);
        h.assertTrue(level.addFreshEntity(target),"Missing target");
        witness.setGameMode(GameType.SURVIVAL);
        witness.moveTo(start.x+1,start.y,start.z,180,0);
        DayunFlatEntity flat = null;
        DayunFlatEntity pet = null;
        try {
            h.assertTrue(DayunAmbush.begin(level,target,state,null),"No approach on the open road");
            flat=(DayunFlatEntity)level.getEntity(state.getActiveFlatUuid());
            h.assertTrue(flat!=null && flat.isApproaching() && flat.getAttachedFace()==Direction.EAST,
                    "Wild body did not start on the visible facade");
            Vec3 entry = flat.position();
            for (int i=0; i<12; i++) flat.tick();
            h.assertTrue(flat.isApproaching() && state.getActiveTruckUuid()==null && flat.position().distanceTo(entry)>1,
                    "No moving reflection before the tire cue");
            switch (mode) {
                case WATCHED, PAPER -> {
                    Flat2dCapabilityProvider.get(witness).orElseThrow().set2d(mode==Case.PAPER);
                    level.players().add(witness);
                    h.assertTrue(DayunHunt.watched(level,Vec3.atBottomCenterOf(base)),"Missed the guard");
                }
                case BLOCKED -> level.setBlockAndUpdate(base.above(),Blocks.STONE.defaultBlockState());
                case TAMED -> {
                    pet=ModEntities.DAYUN_FLAT.get().create(level);
                    pet.attachToSurface(base.offset(3,-1,4),Direction.UP,0,100,true);
                    pet.setPos(Vec3.atBottomCenterOf(base.offset(3,0,4)));
                    h.assertTrue(level.addFreshEntity(pet),"Could not add protected flat");
                }
                case CUT -> {
                    // A one-block curb is traversable. Cut the entire exposed strip
                    // with fluid, including the facade and the underside of the road.
                    for (int x=-5; x<=6; x++) for (int y=-3; y<=22; y++)
                        level.setBlockAndUpdate(base.offset(x,y,4),Blocks.WATER.defaultBlockState());
                }
                case DETOUR -> {
                    // Remove the rest of the facade. The same body must descend
                    // to the pavement and re-plan, without changing the exit.
                    for (int z=2; z<=5; z++) level.removeBlock(base.offset(-4,1,z),false);
                }
                default -> {}
            }
            for (int i=0; i<240 && flat.isApproaching(); i++) {
                Vec3 before=flat.position();
                flat.tick();
                if (flat.isApproaching())
                    h.assertTrue(flat.position().distanceTo(before)<.25,"Skipped a section of the approach");
            }
            h.assertFalse(flat.isApproaching(),"Indefinite approach");
            if (mode==Case.OPEN || mode==Case.DETOUR) {
                h.assertTrue(state.getActiveTruckUuid()!=null && flat.isRemoved() && state.getActiveFlatUuid()==null,
                        "No handoff or duplicated flat");
                var truck=(DayunTruckEntity)level.getEntity(state.getActiveTruckUuid());
                h.assertTrue(truck.position().distanceTo(flat.position())<.1 && truck.distanceTo(target)>=6,
                        "Truck did not unfold on its last tile");
                var locked=truck.position();
                target.setPos(start.add(4,0,0));
                for (int i=0; i<19; i++) truck.tick();
                h.assertTrue(truck.position().equals(locked) && truck.getDayunState()==DayunTruckEntity.STATE_TELEGRAPH,
                        "Lost the original telegraph");
                for (int i=0; i<11; i++) truck.tick();
                h.assertTrue(truck.position().distanceTo(locked)>7 && !Flat2dCapabilityProvider.get(target).orElseThrow().is2d(),
                        "Late homing after sidestep");
            } else {
                h.assertTrue(state.getActiveTruckUuid()==null && flat.isAlive() && flat.getUUID().equals(state.getActiveFlatUuid()),
                        "Blocked projection replaced the flat");
                if (pet!=null) h.assertTrue(pet.isAlive() && pet.isTamed(),"Pet consumed");
                if (mode==Case.CUT) h.assertTrue(flat.getZ()>base.getZ()+4,"Crossed a severed path");
            }
        } finally {
            level.players().remove(witness);
            if (state.getActiveTruckUuid()!=null && level.getEntity(state.getActiveTruckUuid()) instanceof DayunTruckEntity truck)
                truck.discard();
            state.setActiveTruckUuid(null);
            state.clearActiveFlat();
            state.setContained(held);
            target.discard();
            if (flat!=null) flat.discard();
            if (pet!=null) pet.discard();
        }
        h.succeed();
    }
}
