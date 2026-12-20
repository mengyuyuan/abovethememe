package com.abovethememe.core.longji;

import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Exercise actual mob ticks on both loaders. The fake player is only an aiming point. */
final class CrosshairTest {
    private CrosshairTest() {}

    private static void aim(ServerPlayer p,LivingEntity target) {
        var d=target.getBoundingBox().getCenter().subtract(p.getEyePosition());
        p.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        p.setXRot((float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
        SpineDuel.sight(p);
    }

    static void begin(GameTestHelper h,ServerPlayer p) {
        var world=h.getLevel();
        var origin=h.absolutePos(new BlockPos(2,2,3));
        if(!world.isPositionEntityTicking(origin) || !world.isPositionEntityTicking(origin.offset(6,0,5))) {
            h.runAfterDelay(1,()->begin(h,p));
            return;
        }
        var original=world.getDifficulty();
        if(original==Difficulty.PEACEFUL) world.getServer().setDifficulty(Difficulty.NORMAL,true);
        for(int x=-1;x<=6;x++) for(int z=-1;z<=5;z++)
            world.setBlockAndUpdate(origin.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var start=Vec3.atBottomCenterOf(origin);
        p.moveTo(start);
        p.setGameMode(GameType.SURVIVAL);
        var normal=p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        h.assertTrue(SpineBody.fuse(p,new ItemStack(ModItems.DRAGON_SPINE.get())),"implant");
        SpineBody.complete(p);
        SpineBody.update(p);
        h.assertTrue(p.getAttributeValue(Attributes.MOVEMENT_SPEED)>normal+.059,"stride");
        p.setDeltaMovement(Vec3.ZERO);
        p.jumpFromGround();
        h.assertTrue(p.getDeltaMovement().y>.88,"jump impulse "+p.getDeltaMovement());
        p.setDeltaMovement(Vec3.ZERO);

        var boss=EntityType.WITHER.create(world);
        var bystander=EntityType.PIG.create(world);
        var pig=EntityType.PIG.create(world);
        boss.moveTo(start.add(6,7,0));
        bystander.moveTo(start.add(4,0,4));
        bystander.setNoAi(true);
        pig.moveTo(start.add(0,0,5));
        world.addFreshEntity(bystander);
        world.addFreshEntity(pig);
        world.addFreshEntity(boss);
        for(int i=2;i<9;i++) world.setBlockAndUpdate(origin.offset(3,i,0),Blocks.BRICKS.defaultBlockState());
        aim(p,boss);
        h.assertTrue(!SpineDuel.marked(boss),"through a wall");
        for(int i=2;i<9;i++) world.setBlockAndUpdate(origin.offset(3,i,0),Blocks.AIR.defaultBlockState());
        aim(p,boss);
        h.assertTrue(SpineDuel.marked(boss) && !SpineDuel.marked(pig) && !SpineDuel.marked(bystander),
                "gaze should select only the Wither");
        aim(p,pig);
        p.setXRot(-90);
        SpineDuel.sight(p);
        h.assertTrue(SpineDuel.marked(boss) && SpineDuel.marked(pig) && !SpineDuel.marked(bystander),
                "looking away or selecting a second opponent");
        // Select a primed creeper between the player and another, previously untouched pig.
        var creeper=EntityType.CREEPER.create(world);
        creeper.moveTo(start.add(2,0,2));
        world.addFreshEntity(creeper);
        creeper.setSwellDir(1);
        aim(p,bystander);
        creeper.ignite();
        h.assertTrue(SpineDuel.marked(creeper) && !SpineDuel.marked(bystander)
                && creeper.getSwellDir()<0 && !creeper.isIgnited(),"foreground or fuse");
        creeper.discard();
        h.assertTrue(!SpineDuel.engaged(creeper),"stale participant after removal");
        var zone=new AABB(start,start).inflate(12);
        boss.performRangedAttack(p,1);
        h.assertTrue(world.getEntitiesOfClass(WitherSkull.class,zone).isEmpty(),"Wither fired at distance");
        boolean[] swings={false,false};
        for(int i=1;i<46;i++) h.runAfterDelay(i,()->{
            if(boss.swinging && boss.getY()<start.y+2) swings[0]=true;
            if(pig.swinging && pig.distanceToSqr(p)<6) swings[1]=true;
            h.assertTrue(world.getEntitiesOfClass(WitherSkull.class,zone).isEmpty(),"side head fired");
        });
        h.runAfterDelay(46,()->{
            h.assertTrue(swings[0],"Wither did not descend and punch "+boss.position().subtract(start));
            h.assertTrue(swings[1],"passive animal did not pursue and punch "+pig.position().subtract(start));
            h.assertTrue(SpineBody.cancel(p) && !SpineDuel.marked(boss) && !SpineDuel.marked(pig)
                    && !SpineDuel.engaged(boss) && !SpineDuel.engaged(pig),"duel cleanup");
            h.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)-normal)<.00001,"speed cleanup");
            boss.performRangedAttack(p,1);
            var skulls=world.getEntitiesOfClass(WitherSkull.class,zone);
            h.assertTrue(skulls.size()==1,"Wither cannot shoot after toggle");
            skulls.get(0).discard();
            pig.discard();
            boss.discard();
            bystander.discard();
            if(original==Difficulty.PEACEFUL) world.getServer().setDifficulty(original,true);
            System.out.println("DRAGON-SPINE crosshair: wall / passive / Wither dive / restored skull OK");
            h.succeed();
        });
    }
}
