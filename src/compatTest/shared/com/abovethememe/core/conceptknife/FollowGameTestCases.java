package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static net.minecraft.world.InteractionHand.*;

final class FollowGameTestCases {
    private static final BlockPos DONOR=new BlockPos(5,4,3);
    private static ItemStack take(GameTestHelper h,Focus f,String path) {
        var rows=ConceptRules.extend(f,List.of());
        String prefix=FollowRules.PREFIX+path;
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(prefix))
                .findFirst().orElseThrow(()->new AssertionError("Missing "+prefix));
        var index=new ConceptDirectory(rows);
        String key=row.keyId().substring(FollowRules.PREFIX.length());
        h.assertTrue(index.matches(row,"#07")==!key.contains("/sense/")
                && index.matches(row,"#10")==!key.contains("/step/"),"AI/sense category "+key);
        var rule=new FollowRules();
        var paper=rule.cut(f,key);
        h.assertTrue(!paper.isEmpty() && rule.cut(f,key).isEmpty(),"Lost or duplicate "+key);
        return reload(paper);
    }
    private static ItemStack again(GameTestHelper h,Focus f) { return take(h,f,"take/"); }
    private static ServerPlayer witness(GameTestHelper h) {
        var p=player(h,h.absolutePos(DONOR.south(6)));
        h.getLevel().addNewPlayer(p);
        return p;
    }
    private static void remove(GameTestHelper h,ServerPlayer player) {
        h.getLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
    }
    private static ItemEntity drop(GameTestHelper h,ItemStack item) {
        var pos=Vec3.atBottomCenterOf(h.absolutePos(DONOR));
        return new ItemEntity(h.getLevel(),pos.x,pos.y,pos.z,item,0,0,0);
    }
    private static WrappedGoal nativeGoal(Mob mob) { return FollowRules.find(mob,new FollowRules.Slot("bait",0)); }

    static void species(GameTestHelper h) {
        var level=h.getLevel();
        var id=ResourceLocation.tryParse("iceandfire:hippogryph");
        var source=(Mob)BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElseThrow().create(level);
        var p=player(h,h.absolutePos(DONOR));
        var f=ConceptRules.entity(p,source);
        var paper=take(h,f,"native/all/bait/");
        String key=ConceptRules.key(paper);
        var bait=witness(h);
        try {
            var bow=held(p,new ItemStack(Items.STICK));
            give(h,bow,paper);
            var item=drop(h,bow.stack());
            bait.setItemInHand(MAIN_HAND,new ItemStack(Items.WHEAT));
            FollowMotion.dropped(item);
            h.assertTrue(item.getDeltaMovement().lengthSqr()==0,"Accepted wheat");
            bait.setItemInHand(OFF_HAND,new ItemStack(Items.COOKED_RABBIT));
            FollowMotion.dropped(item);
            h.assertTrue(item.getDeltaMovement().z>0,"Rejected cooked rabbit in offhand");
            bait.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            bait.setItemInHand(MAIN_HAND,new ItemStack(Items.RABBIT));
            var back=again(h,bow);
            h.assertTrue(key.equals(ConceptRules.key(back)),"Item changed ticket");
            var self=ConceptRules.self(p);
            give(h,self,back);
            p.tickCount=6;
            p.setDeltaMovement(Vec3.ZERO);
            FollowMotion.living(p);
            h.assertTrue(p.getDeltaMovement().z>0,"No player motion");
            var apple=held(p,new ItemStack(Items.APPLE));
            give(h,apple,again(h,self));
            p.setDeltaMovement(Vec3.ZERO);
            FollowMotion.living(p);
            h.assertTrue(p.getDeltaMovement().lengthSqr()==0,"Detached player moved");
            apple.stack().finishUsingItem(level,p);
            h.assertTrue(apple.stack().isEmpty(),"Meal failed");
            FollowMotion.living(p);
            h.assertTrue(p.getDeltaMovement().z>0,"Meal did not pass on a goal");
            var cow=h.spawn(EntityType.COW,DONOR);
            var animal=ConceptRules.entity(p,cow);
            give(h,animal,again(h,self));
            h.assertTrue(cow.goalSelector.getAvailableGoals().stream()
                    .anyMatch(w->w.getGoal() instanceof FollowMotion.Pursue && w.canUse()),"No recipient AI");
            var site=ConceptRules.block(p,h.absolutePos(DONOR.below()));
            level.setBlockAndUpdate(site.pos(),Blocks.BRICKS.defaultBlockState());
            give(h,site,again(h,animal));
            h.assertTrue(cow.goalSelector.getAvailableGoals().stream()
                    .noneMatch(w->w.getGoal() instanceof FollowMotion.Pursue),"Old navigator remained");
            ActionSites.flush(level);
            h.assertTrue(level.getSignal(site.pos(),Direction.NORTH)==15,"Hippogryph signal");
            var finalPaper=again(h,site);
            h.assertTrue(key.equals(ConceptRules.key(finalPaper)),"Fifth host changed ticket");
            give(h,f,finalPaper);
            h.assertTrue(!FollowRules.blind(nativeGoal(source).getGoal()),"Native goal still disabled");
            System.out.println("FOLLOW_SPECIES "+id+" wheat=0 cooked_rabbit=1 rabbit=1 stick player apple cow brick donor");
        } finally { remove(h,bait); }
        h.succeed();
    }

    static void parts(GameTestHelper h) {
        var p=witness(h);
        try {
            p.setItemInHand(MAIN_HAND,new ItemStack(Items.WHEAT));
            var cow=h.spawn(EntityType.COW,DONOR);
            var f=ConceptRules.entity(p,cow);
            var goal=nativeGoal(cow);
            h.assertTrue(goal.canUse(),"No initial temptation");
            goal.start();
            var walk=take(h,f,"native/step/bait/");
            h.assertTrue(goal.isRunning() && goal.canContinueToUse(),"Lost senses");
            goal.tick();
            h.assertTrue(cow.getNavigation().isDone() && cow.getLookControl().isLookingAtTarget(),"Lost gaze or still walks");
            var sense=take(h,f,"native/sense/bait/");
            h.assertTrue(!goal.isRunning() && !goal.canUse(),"Active goal not stopped");
            var senseItem=held(p,new ItemStack(Items.STICK));
            var walkItem=held(p,new ItemStack(Items.STICK));
            give(h,senseItem,sense);
            give(h,walkItem,walk);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var a=drop(h,senseItem.stack());
            var b=drop(h,walkItem.stack());
            FollowMotion.dropped(a);
            FollowMotion.dropped(b);
            h.assertTrue(a.getDeltaMovement().lengthSqr()==0 && b.getDeltaMovement().z>0,"Parts coupled");
            give(h,f,again(h,walkItem));
            h.assertTrue(FollowRules.blind(goal.getGoal()),"Wrong part restored");
            give(h,f,again(h,senseItem));
            h.assertTrue(!FollowRules.blind(goal.getGoal()) && !FollowRules.lookOnly(goal.getGoal()),"Hole");
            System.out.println("FOLLOW_PARTS cow sense=look_only step=approach active=stopped restored=both");
        } finally { remove(h,p); }
        h.succeed();
    }

    static void pet(GameTestHelper h) {
        var owner=witness(h);
        var other=player(h,h.absolutePos(DONOR.east(2)));
        h.getLevel().addNewPlayer(other);
        try {
            var wolf=h.spawn(EntityType.WOLF,DONOR);
            wolf.tame(owner);
            var f=ConceptRules.entity(other,wolf);
            var paper=take(h,f,"native/all/owner/");
            var original=FollowRules.find(wolf,new FollowRules.Slot("owner",0));
            h.assertTrue(owner.getUUID().equals(wolf.getOwnerUUID()) && FollowRules.blind(original.getGoal()),"Owner relation");
            var loose=drop(h,new ItemStack(Items.APPLE));
            var apple=held(other,loose.getItem());
            give(h,apple,paper);
            loose.tick();
            h.assertTrue(loose.getDeltaMovement().z>.05 && Math.abs(loose.getDeltaMovement().x)<.01,"Chased the wrong player");
            give(h,f,again(h,apple));
            h.assertTrue(!FollowRules.blind(original.getGoal()) && owner.getUUID().equals(wolf.getOwnerUUID()),"Failed to restore");
            var toOwner=take(h,f,"native/all/owner/");
            var own=ConceptRules.self(owner);
            give(h,own,toOwner);
            owner.tickCount=6;
            owner.setDeltaMovement(0,0,0);
            FollowMotion.living(owner);
            h.assertTrue(owner.getDeltaMovement().dot(other.position().subtract(owner.position()))>0,
                    "own trail did not follow the other player");
            give(h,f,again(h,own));
            h.assertTrue(owner.getUUID().equals(wolf.getOwnerUUID()),"player graft changed pet owner");
            System.out.println("FOLLOW_PET wolf owner=kept dropped_apple=owner nearer_stranger=ignored");
        } finally { remove(h,owner); remove(h,other); }
        h.succeed();
    }

    static void circuit(GameTestHelper h) {
        var p=witness(h);
        var level=h.getLevel();
        try {
            var cow=h.spawn(EntityType.COW,DONOR);
            var source=ConceptRules.entity(p,cow);
            var pos=h.absolutePos(DONOR.east(2));
            level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
            level.setBlockAndUpdate(pos.east(),Blocks.REDSTONE_LAMP.defaultBlockState());
            var block=ConceptRules.block(p,pos);
            give(h,block,take(h,source,"native/sense/bait/"));
            var book=ActionSites.get(level).surfaces;
            var saved=new CompoundTag();
            book.save(saved);
            book.load(saved);
            p.setItemInHand(OFF_HAND,new ItemStack(Items.WHEAT));
            ActionSites.flush(level);
            h.assertTrue(level.getSignal(pos,Direction.WEST)==15
                    && level.getBlockState(pos.east()).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT),"Lamp did not light");
            give(h,source,again(h,block));
            h.assertTrue(level.getSignal(pos,Direction.WEST)==0,"Ghost signal");
            var paper=take(h,source,"native/all/bait/");
            give(h,block,paper);
            var loose=drop(h,new ItemStack(Items.STICK));
            level.addFreshEntity(loose);
            ActionSites.flush(level);
            h.assertTrue(loose.getDeltaMovement().z>0,"Block did not guide item");
            level.setBlockAndUpdate(pos,Blocks.IRON_BLOCK.defaultBlockState());
            h.assertTrue(level.getSignal(pos,Direction.WEST)==0,"Replacement still powered");
            var papers=level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(1),
                    e->ConceptRules.special(e.getItem()) && ConceptRules.key(e.getItem()).startsWith("follow:all/"));
            h.assertTrue(papers.size()==1,"Paper refund count "+papers.size());
            System.out.println("FOLLOW_CIRCUIT wheat=15 lamp=on recut=0 reread=ok guided=1 refund=1");
        } finally { remove(h,p); }
        h.succeed();
    }

    static void walk(GameTestHelper h) {
        var level=h.getLevel();
        var p=witness(h);
        var f=ConceptRules.entity(p,h.spawn(EntityType.COW,DONOR.west(3)));
        var pig=h.spawn(EntityType.PIG,DONOR);
        var to=ConceptRules.entity(p,pig);
        try {
            for (int z=0;z<=6;z++) for (int x=-1;x<=1;x++) {
                var at=h.absolutePos(DONOR.offset(x,0,z));
                level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(at.above(),Blocks.AIR.defaultBlockState());
            }
            p.setItemInHand(MAIN_HAND,new ItemStack(Items.WHEAT));
            give(h,to,take(h,f,"native/all/bait/"));
            var navigator=pig.goalSelector.getAvailableGoals().stream()
                    .filter(w->w.getGoal() instanceof FollowMotion.Pursue).findFirst().orElseThrow();
            // Do not start the goal by hand. The pig must land and win its own selector.
            double before=pig.distanceToSqr(p);
            h.runAfterDelay(12,()->{
                try {
                    double after=pig.distanceToSqr(p);
                    h.assertTrue(navigator.isRunning() && !pig.getNavigation().isDone()
                            && after<before-2,"No approach "+before+" -> "+after+" goal="+navigator.isRunning()
                            +" ground="+pig.onGround()+" path="+pig.getNavigation().getPath()+" pos="+pig.position());
                    give(h,f,again(h,to));
                    h.assertTrue(pig.getNavigation().isDone() && !navigator.isRunning(),"Stale path");
                    System.out.println("FOLLOW_WALK native_navigation=pig wheat start2="+before+" end2="+after+" detached=stopped");
                    h.succeed();
                } finally { remove(h,p); }
            });
        } catch (RuntimeException | Error failure) { remove(h,p); throw failure; }
    }
}
