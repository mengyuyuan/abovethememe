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
    @GameTest(template="arena",batch="dragon_spine", timeoutTicks=420)
    public static void fuseRideStrikeAndRecoverOriginalSpine(GameTestHelper h) {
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
        actor.setHealth(12);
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
        h.assertTrue(blade.isEmpty() && SpineBody.active(actor) && SpineBody.visible(actor),"not fused");
        h.assertTrue(actor.getMaxHealth()==30 && Math.abs(actor.getHealth()-18)<.01f,"base or health fraction");
        var spare=new ItemStack(ModItems.DRAGON_SPINE.get());
        h.assertTrue(!SpineBody.fuse(actor,spare) && !spare.isEmpty(),"consumed a second spine");
        String seal=SpineBody.seal(actor).toString();
        h.assertTrue(active(h,pos,FUSE),"missing implant");
        h.runAfterDelay(FUSE.duration+2,()->{
            h.assertTrue(DragonSpine.cast(actor,NINE,aim) && active(h,pos,NINE),"missing seat");
            h.assertTrue(actor.getVehicle() instanceof SpineProjection,"player did not board");
            h.assertTrue(!DragonSpine.cast(actor,DRAGON,aim),"overlapping attacks");
            for(int i=0;i<COUNT;i++) {
                int rank=i+1;
                h.runAfterDelay(reveal(i)+2,()->{
                    h.assertTrue(actor.getMaxHealth()==30+rank*2,"wrong health at stage "+rank);
                    h.assertTrue(actor.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)==4+rank,
                            "wrong attack at stage "+rank);
                });
            }
            h.runAfterDelay(PULL-2,()->h.assertTrue(pig.isAlive() && drop.distanceToSqr(at)>30,"pull started early"));
            h.runAfterDelay(SLAM+3,()->{
                h.assertTrue(!pig.isAlive() && actor.isAlive(),"slam or caster exemption");
                h.assertTrue(drop.position().distanceTo(at)<3,"the chain did not collect loose items");
                h.assertTrue(sl.getBlockState(wall).is(Blocks.BRICKS),"placed block changed");
            });
            h.runAfterDelay(NINE.duration+2,()->{
                h.assertTrue(!active(h,pos,NINE) && !actor.isPassenger(),"expired seat remains");
                h.assertTrue(SpineBody.charged(actor) && actor.getMaxHealth()==48,"missing afterglow");
                drop.discard();
                sl.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
                var victim=pig(h,pos.add(aim.scale(5)).add(0,1,0));
                victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(31);
                victim.setHealth(31);
                h.assertTrue(DragonSpine.cast(actor,DRAGON,aim) && active(h,pos,DRAGON),"missing dragon");
                h.runAfterDelay(DRAGON.duration+2,()->{
                    h.assertTrue(!victim.isAlive() && !active(h,pos,DRAGON),"dragon sweep or cleanup");
                    var other=pig(h,pos.add(aim.scale(2)).add(0,1,0));
                    h.assertTrue(DragonSpine.stomp(actor,8) && !other.isAlive(),"missing landing wave");
                    actor.setHealth(40);
                    var focus=new com.abovethememe.core.conceptknife.RuleLayer.Focus(actor,
                            com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_SELF,actor,null,ItemStack.EMPTY);
                    var graft=new SpineGraft();
                    var rows=new java.util.ArrayList<com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry>();
                    graft.list(focus,rows);
                    h.assertTrue(rows.size()==1,"missing knife entry");
                    var recovered=graft.cut(focus,seal);
                    h.assertTrue(!SpineBody.active(actor) && actor.getMaxHealth()==20 && Math.abs(actor.getHealth()-40*20f/48)<.01f,
                            "retained extra health after sever");
                    h.assertTrue(graft.cut(focus,seal).isEmpty() && !DragonSpine.cast(actor,DRAGON,aim),"stale implant");
                    ItemStack box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
                    actor.setItemInHand(InteractionHand.MAIN_HAND,box);
                    actor.setYRot(-45);
                    Vec3 ground=actor.getEyePosition().add(aim.scale(2));
                    var relic=new ItemEntity(sl,ground.x,ground.y,ground.z,recovered);
                    relic.setNoPickUpDelay();
                    sl.addFreshEntity(relic);
                    box.use(sl,actor,InteractionHand.MAIN_HAND);
                    h.assertTrue(ContainmentBoxItem.isSealed(box) && relic.isRemoved(),"failed to seal");
                    box.use(sl,actor,InteractionHand.MAIN_HAND);
                    h.assertTrue(!ContainmentBoxItem.isSealed(box) && actor.getInventory().items.stream()
                            .anyMatch(s->s.is(ModItems.DRAGON_SPINE.get()) && s.getHoverName().getString().equals("No. 9")
                                    && s.getOrCreateTag().getInt("testTrait")==209),"lost original stack");
                    var friend=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"Recipient"));
                    friend.moveTo(pos);
                    friend.setGameMode(GameType.SURVIVAL);
                    var gift=new ItemStack(ModItems.DRAGON_SPINE.get());
                    h.assertTrue(gift.interactLivingEntity(actor,friend,InteractionHand.MAIN_HAND).consumesAction()
                            && gift.isEmpty() && SpineBody.active(friend) && !SpineBody.active(actor),"recipient mismatch");
                    h.assertTrue(DragonSpine.cast(friend,NINE,aim),"second passenger");
                    h.runAfterDelay(FIRST+3,()->{
                        h.assertTrue(friend.getMaxHealth()==32,"missing first rank");
                        friend.stopRiding();
                        h.runAfterDelay(2,()->{
                            SpineBody.update(friend);
                            h.assertTrue(friend.getMaxHealth()==30 && !SpineBody.charged(friend)
                                    && !active(h,pos,NINE),"dismount must not grant full power");
                            h.succeed();
                        });
                    });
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
