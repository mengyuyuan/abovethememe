package com.abovethememe.core.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.SpineProjection;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.core.longji.SpineForm.*;

/** Run with gradlew -PspineTest runGameTestServer. Only loaded in the isolated test world. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonSpineGameTest {
    @GameTest(template="arena",batch="dragon_spine", timeoutTicks=280)
    public static void castAllThreeAndRecoverOriginalItem(GameTestHelper h) {
        ready(h);
    }

    private static void ready(GameTestHelper h) {
        var sl=h.getLevel();
        for(int i:new int[]{0,11}) for(int j:new int[]{0,11})
            if(!sl.isPositionEntityTicking(h.absolutePos(new BlockPos(i,2,j)))) {
                if(h.getTick()>40) h.fail("Arena not entity-ticking");
                else h.runAfterDelay(1,()->ready(h));
                return;
            }
        var actor=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"Longji"));
        actor.setGameMode(GameType.SURVIVAL);
        Vec3 pos=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1)));
        Vec3 aim=new Vec3(1,0,1).normalize();
        actor.moveTo(pos);
        actor.setYRot(-45);
        actor.setXRot(0);
        var blade=new ItemStack(ModItems.DRAGON_SPINE.get());
        blade.setHoverName(Component.literal("No. 9"));
        blade.getOrCreateTag().putInt("testTrait",209);
        actor.setItemInHand(InteractionHand.MAIN_HAND,blade);
        Vec3 at=pos.add(aim.scale(12)).add(0,1.46,0);
        var pig=pig(h,at);
        var drop=new ItemEntity(sl,at.x-7,at.y,at.z,new ItemStack(Items.DIAMOND));
        drop.setNoGravity(true);
        drop.setNeverPickUp();
        drop.setDeltaMovement(Vec3.ZERO);
        sl.addFreshEntity(drop);
        var wall=BlockPos.containing(at.add(-2,0,-3));
        sl.setBlockAndUpdate(wall,Blocks.BRICKS.defaultBlockState());
        blade.use(sl,actor,InteractionHand.MAIN_HAND);
        h.assertTrue(active(h,pos,NINE),"missing one synced cast");
        h.runAfterDelay(PULL-2,()->h.assertTrue(pig.isAlive() && drop.distanceToSqr(at)>30,"pull started early"));
        h.runAfterDelay(SLAM+3,()->{
            h.assertTrue(!pig.isAlive() && actor.isAlive(),"slam or caster exemption");
            h.assertTrue(drop.position().distanceTo(at)<3,"the chain did not collect loose items");
            h.assertTrue(sl.getBlockState(wall).is(Blocks.BRICKS),"placed block changed");
        });
        h.runAfterDelay(NINE.duration+2,()->{
            h.assertTrue(!active(h,pos,NINE),"expired cast remains");
            drop.discard();
            sl.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
            var victim=pig(h,pos.add(aim.scale(5)).add(0,1,0));
            actor.setShiftKeyDown(true);
            blade.use(sl,actor,InteractionHand.MAIN_HAND);
            h.assertTrue(active(h,pos,DRAGON),"missing dragon");
            h.runAfterDelay(DRAGON.duration+2,()->{
                h.assertTrue(!victim.isAlive() && !active(h,pos,DRAGON),"dragon sweep or cleanup");
                var other=pig(h,pos.add(aim.scale(7)).add(0,1,0));
                actor.setShiftKeyDown(false);
                actor.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                actor.setItemInHand(InteractionHand.OFF_HAND,blade);
                blade.use(sl,actor,InteractionHand.OFF_HAND);
                h.assertTrue(active(h,pos,FROG),"missing frog");
                h.runAfterDelay(FROG.duration+2,()->{
                    h.assertTrue(!other.isAlive() && !active(h,pos,FROG),"frog sweep or cleanup");
                    actor.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                    ItemStack box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
                    actor.setItemInHand(InteractionHand.MAIN_HAND,box);
                    Vec3 ground=actor.getEyePosition().add(aim.scale(2));
                    var relic=new ItemEntity(sl,ground.x,ground.y,ground.z,blade);
                    relic.setNoPickUpDelay();
                    sl.addFreshEntity(relic);
                    box.use(sl,actor,InteractionHand.MAIN_HAND);
                    h.assertTrue(ContainmentBoxItem.isSealed(box) && relic.isRemoved(),"failed to seal");
                    box.use(sl,actor,InteractionHand.MAIN_HAND);
                    h.assertTrue(!ContainmentBoxItem.isSealed(box) && actor.getInventory().items.stream()
                            .anyMatch(s->s.is(ModItems.DRAGON_SPINE.get()) && s.getHoverName().getString().equals("No. 9")
                                    && s.getOrCreateTag().getInt("testTrait")==209),"lost original stack");
                    h.succeed();
                });
            });
        });
    }

    private static boolean active(GameTestHelper h,Vec3 pos,SpineForm form) {
        var live=h.getLevel().getEntitiesOfClass(SpineProjection.class,new AABB(pos,pos).inflate(15));
        return live.size()==1 && live.get(0).form()==form;
    }

    private static Pig pig(GameTestHelper h,Vec3 at) {
        var mob=EntityType.PIG.create(h.getLevel());
        if(mob==null) throw new AssertionError("create pig");
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.moveTo(at);
        h.getLevel().addFreshEntity(mob);
        return mob;
    }
}
