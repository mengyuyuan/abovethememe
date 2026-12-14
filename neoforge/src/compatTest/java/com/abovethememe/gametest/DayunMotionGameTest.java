package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.dayun.PaperWater;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.network.Flat2dInputPacket;
import com.abovethememe.core.dayun.DayunMotion;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.entity.DayunTruckEntity.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DayunMotionGameTest {
    private record Site(ServerLevel level, BlockPos feet, DayunTruckEntity mech, Cow cow) {
        void tick(int n) { for (int i=0;i<n;i++) mech.tick(); }
        boolean flat(LivingEntity target) { return Flat2dCapabilityProvider.get(target).orElseThrow().is2d(); }
        Site reload() {
            var next = ModEntities.DAYUN_TRUCK.get().create(level);
            next.load(mech.saveWithoutId(new CompoundTag()));
            return new Site(level,feet,next,cow);
        }
    }

    private static Site site(GameTestHelper h, double distance) {
        var level=h.getLevel();
        var feet=h.absolutePos(new BlockPos(5,3,4));
        for (var block : BlockPos.betweenClosed(feet.offset(-3,-1,-2),feet.offset(3,-1,6)))
            level.setBlockAndUpdate(block,Blocks.STONE.defaultBlockState());
        var target=EntityType.COW.create(level);
        target.setNoAi(true);
        var at=Vec3.atBottomCenterOf(feet);
        target.moveTo(at.x,at.y,at.z+distance);
        h.assertTrue(level.addFreshEntity(target),"No primary target");
        var mech=ModEntities.DAYUN_TRUCK.get().create(level);
        mech.moveTo(at.x,at.y,at.z,0,0);
        mech.beginAmbush(target,0);
        var tag=mech.saveWithoutId(new CompoundTag());
        tag.putInt("state",STATE_MECH_CHASE_SMASH);
        tag.putFloat("mechProgress",1);
        mech.load(tag);
        return new Site(level,feet,mech,target);
    }

    @GameTest(template="arena",batch="dayun_motion",timeoutTicks=80)
    public static void boatClimbsOnlyClearBanks(GameTestHelper h) {
        var p=KnifeRuleGameTest.actor(h);
        var level=h.getLevel();
        var water=h.absolutePos(new BlockPos(4,4,4));
        var bank=water.east();
        var forward=new Vec3(1,0,0);
        level.setBlock(water,Blocks.WATER.defaultBlockState(),18);
        p.setPos(Vec3.atBottomCenterOf(water).add(.18,.81,0));
        p.setOnGround(false);
        h.assertTrue(PaperWater.bank(p,forward)==null,"Open water launched boat");
        level.setBlock(bank,Blocks.STONE.defaultBlockState(),18);
        var low=PaperWater.bank(p,forward);
        h.assertTrue(low!=null && low.advance(p,forward) && p.getDeltaMovement().y>0,"Waterline caught boat");
        h.assertTrue(PaperWater.bank(p,Vec3.ZERO)==null && !low.advance(p,forward.scale(-1)),"Drifting or reversing still climbed");
        level.setBlock(bank.above(),Blocks.STONE.defaultBlockState(),18);
        var high=PaperWater.bank(p,forward);
        h.assertTrue(high!=null && high.top()==bank.getY()+2,"One-block shore rejected");
        level.setBlock(bank.above(2),Blocks.STONE.defaultBlockState(),18);
        h.assertTrue(PaperWater.bank(p,forward)==null,"Climbed a wall");
        level.setBlock(bank.above(2),Blocks.AIR.defaultBlockState(),18);
        level.setBlock(water.above(3),Blocks.STONE.defaultBlockState(),18);
        h.assertTrue(PaperWater.bank(p,forward)==null,"Ignored overhead collision");
        h.succeed();
    }

    @GameTest(template="arena",batch="dayun_motion",timeoutTicks=80)
    public static void paperBoatStaysAfloatAcrossTheWaterline(GameTestHelper h) {
        var p=KnifeRuleGameTest.actor(h);
        var pos=h.absolutePos(new BlockPos(4,4,4));
        h.getLevel().setBlock(pos,Blocks.WATER.defaultBlockState(),18);
        Vec3 here=Vec3.atBottomCenterOf(pos);
        p.setPos(here.add(0,.79,0));
        p.setOnGround(false);
        var cap=Flat2dCapabilityProvider.get(p).orElseThrow();
        cap.set2d(true);
        cap.setWetTicks(240);
        p.setDeltaMovement(.24,-.1,0);
        Flat2dPhysicsHandler.floatPaperBoat(p);
        h.assertTrue(p.getDeltaMovement().y>0,"Soaked boat did not float");
        p.setPos(here.add(0,1.01,0));
        p.setDeltaMovement(.24,.07,0);
        h.assertTrue(Flat2dPhysicsHandler.onPaperWater(p),"Boat disappeared while bobbing");
        Flat2dPhysicsHandler.floatPaperBoat(p);
        Vec3 velocity=p.getDeltaMovement();
        h.assertTrue(velocity.y<0,"Buoyancy launched the boat");
        Flat2dPhysicsHandler.handleClientInput(p,new Flat2dInputPacket(
            Flat2dInputPacket.Action.PAPER_GLIDE_TICK,0,BlockPos.ZERO,0,0,1,0,1,0));
        h.assertTrue(p.getDeltaMovement().equals(velocity),"Glide took over at the waterline");
        p.setPos(here.add(0,1.4,0));
        h.assertTrue(!Flat2dPhysicsHandler.onPaperWater(p),"Boat persisted in midair");
        h.succeed();
    }

    @GameTest(template="arena",batch="dayun_motion",timeoutTicks=80)
    public static void creativeDriverTargetCanBeHitWithoutLosingHealth(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=site(h,5.25);
            var user=KnifeRuleGameTest.actor(h);
            user.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            user.setPos(Vec3.atBottomCenterOf(s.feet).add(0,0,4.5));
            user.setDeltaMovement(Vec3.ZERO);
            float health=user.getHealth();
            s.mech.beginAmbush(user,0);
            s.tick(20);
            h.assertTrue(user.isCreative() && !s.flat(user),"Hit before the truck moved");
            for(int i=0;i<8 && !s.flat(user);i++) s.tick(1);
            var cap=Flat2dCapabilityProvider.get(user).orElseThrow();
            h.assertTrue(cap.is2d() && !cap.isFlattenedByMech() && user.getDeltaMovement().z>0
                    && user.isCreative() && user.getHealth()==health,"Creative collision or damage immunity lost");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="dayun_motion",timeoutTicks=80)
    public static void blockedChargeUnfoldsAndWalksUsingDisplacement(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=site(h,5.25);
            s.mech.beginAmbush(s.cow,0);
            var wall=BlockPos.betweenClosed(s.feet.offset(-2,0,2),s.feet.offset(2,3,2));
            for (var pos:wall) s.level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            for (int i=0;i<32 && s.mech.getDayunState()!=STATE_MECH_TRANSFORM;i++) s.mech.tick();
            h.assertTrue(s.mech.getDayunState()==STATE_MECH_TRANSFORM && !s.flat(s.cow),
                    "A blocked truck did not brake and deploy");
            for (var pos:wall) s.level.removeBlock(pos,false);
            s.tick(DayunMotion.TRANSFORM_TICKS-1);
            h.assertTrue(s.mech.getDayunState()==STATE_MECH_TRANSFORM && s.mech.getMechProgress()<1,
                    "Deployment finished early");
            s.tick(1);
            h.assertTrue(s.mech.getDayunState()==STATE_MECH_CHASE_SMASH && s.mech.getMechProgress()==1,
                    "Deployment didn't finish after exactly 24 ticks");
            s.cow.moveTo(s.cow.getX()+1.8,s.cow.getY(),s.cow.getZ());
            s.mech.setYRot(70);
            double travel=0;
            for (int i=0;i<32 && s.mech.getSmashTicks()==0;i++) {
                var previous=s.mech.position();
                float yaw=s.mech.getYRot();
                s.mech.tick();
                var delta=s.mech.position().subtract(previous).horizontalDistance();
                h.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(s.mech.getYRot()-yaw))<=16.01
                        && delta<=DayunMotion.SPEED+.001,"Turn or walk snapped to target");
                travel+=delta;
            }
            h.assertTrue(s.mech.getSmashTicks()==1 && travel>1.9
                    && Math.abs(s.mech.stridePhase(1)-DayunMotion.advance(0,travel))<.02,
                    "Pursuit did not plant, or footsteps drifted from travelled distance");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="dayun_motion",timeoutTicks=80)
    public static void lockedSlamMatchesAnimationOnceAcrossReload(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=site(h,2.25);
            float health=s.cow.getHealth();
            s.tick(DayunMotion.LIFT_END);
            h.assertTrue(s.mech.getSmashTicks()==9 && s.mech.getSmashWindup()==1 && !s.flat(s.cow),
                    "Incorrect lift time or premature impact");
            s.tick(DayunMotion.IMPACT-DayunMotion.LIFT_END-1);
            var resumed=s.reload();
            h.assertTrue(!s.flat(s.cow) && s.cow.getHealth()==health &&
                    resumed.mech.smashCenter().distanceToSqr(s.mech.smashCenter())<1e-6,"Lost locked point");
            resumed.tick(1);
            var cap=Flat2dCapabilityProvider.get(s.cow).orElseThrow();
            h.assertTrue(cap.is2d() && cap.isFlattenedByMech() && s.cow.getHealth()<health
                            && DayunMotion.pose(resumed.mech.smashTime(0)).swing()==1,
                    "Fist contact, damage and projection didn't coincide");
            float after=s.cow.getHealth();
            var held=resumed.reload();
            held.tick(DayunMotion.END-DayunMotion.IMPACT);
            h.assertTrue(held.mech.getDayunState()==STATE_MECH_CHASE_SMASH && held.mech.getSmashTicks()==DayunMotion.END
                    && s.cow.getHealth()==after,"Repeated damage or missing recovery");
            Vec3 feet = held.mech.position();
            held.tick(1);
            h.assertTrue(held.mech.position().distanceToSqr(feet)<1e-8,"Paper fold lifted the chassis off the ground");
            h.assertTrue(held.mech.getDayunState()==STATE_FOLD_INTO_2D && held.mech.getBbHeight()<.3
                    && held.mech.getMechProgress()==1,"Fold lost deployed rig or hitbox");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="dayun_motion",timeoutTicks=80)
    public static void primaryCanDodgeAndBystanderCanEnterLockedPoint(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=site(h,2.25);
            s.tick(1);
            Vec3 locked=s.mech.smashCenter();
            s.cow.moveTo(s.cow.getX()+2.7,s.cow.getY(),s.cow.getZ());
            var bystander=EntityType.CHICKEN.create(s.level);
            bystander.moveTo(locked.x+.65,locked.y,locked.z);
            h.assertTrue(s.level.addFreshEntity(bystander),"No bystander");
            s.tick(DayunMotion.IMPACT-1);
            h.assertTrue(s.mech.smashCenter().distanceToSqr(locked)<1e-6 && s.flat(bystander)
                    && !s.flat(s.cow) && s.cow.getHealth()==s.cow.getMaxHealth(),"Attack followed target or ignored the fist");
            s.tick(DayunMotion.END-DayunMotion.IMPACT+1);
            h.assertTrue(s.mech.getSmashTicks()==0 && s.mech.getDayunState()==STATE_MECH_CHASE_SMASH,
                    "Miss incorrectly ended pursuit");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="dayun_motion",timeoutTicks=80)
    public static void coverBuiltAfterLiftStopsGroundStrike(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=site(h,2.25);
            s.tick(4);
            h.assertTrue(s.mech.getSmashTicks()==4,"Never planted");
            for (var p:BlockPos.betweenClosed(s.feet.offset(-2,0,1),s.feet.offset(2,3,1)))
                s.level.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
            s.tick(DayunMotion.IMPACT-4);
            h.assertTrue(!s.flat(s.cow) && s.cow.getHealth()==s.cow.getMaxHealth(),"Struck through new wall");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="dayun_motion",timeoutTicks=80)
    public static void armTargetsOneBlockStepButNotAnAirborneVictim(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=site(h,2.25);
            for (int x=-1;x<=1;x++) s.level.setBlockAndUpdate(s.feet.offset(x,0,2),Blocks.STONE.defaultBlockState());
            s.cow.moveTo(s.cow.getX(),s.cow.getY()+1,s.cow.getZ());
            s.tick(3);
            h.assertTrue(s.mech.getSmashTicks()==3 && Math.abs(s.mech.getSmashRise()-1)<.01,
                    "Fist did not lock to the raised surface");
            s.cow.moveTo(s.cow.getX(),s.cow.getY()+1.2,s.cow.getZ());
            s.tick(DayunMotion.IMPACT-3);
            h.assertTrue(!s.flat(s.cow),"An airborne target was flattened through empty space");
            h.succeed();
        });
    }
}
