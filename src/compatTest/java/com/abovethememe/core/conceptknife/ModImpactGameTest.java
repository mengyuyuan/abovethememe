package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ModImpactGameTest {
    private static void press(GameTestHelper h,ServerPlayer p,ItemStack item,int wear) {
        p.setItemInHand(MAIN_HAND,item);
        p.setDeltaMovement(Vec3.ZERO);
        p.setOnGround(false);
        p.getCooldowns().removeCooldown(item.getItem());
        int before=item.getDamageValue();
        item.use(h.getLevel(),p,MAIN_HAND);
        h.assertTrue(item.getDamageValue()==before+wear,"Unexpected wear on "+item);
        boolean cooldownExpected=!item.is(Items.STICK);
        h.assertTrue(p.getCooldowns().isOnCooldown(item.getItem())==cooldownExpected,"Unexpected cooldown on "+item);
    }

    @GameTest(template="arena",batch="mod_impact",timeoutTicks=160)
    public static void sporeSaberLeap(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(4,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(3));
            var saber=tool("spore:saber");
            var from=held(p,saber);
            press(h,p,saber,1);
            var forward=new Vec3(0,0,2.5);
            expect(h,p,forward,"Saber baseline");
            var sheet=take(h,from,"use_push/item","user/push");
            press(h,p,saber,1);
            expect(h,p,Vec3.ZERO,"Saber after cut");
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),reload(sheet));
            q.setYRot(-90);
            q.setYHeadRot(-90);
            press(h,q,stick,0);
            expect(h,q,new Vec3(2.5,0,0),"Rotated saber leap");
            give(h,from,take(h,held(p,stick),"take/use_push",""));
            press(h,q,stick,0);
            expect(h,q,Vec3.ZERO,"Stale leap");
            press(h,p,saber,1);
            expect(h,p,forward,"Restored saber");
            h.assertTrue(!ToolRatings.altered(saber),"Saber cut lingered");
            System.out.println("MOD_IMPACT_SABER spore:saber native=2.5/0/2.5 stick=east/0 cooldown=kept wear="+saber.getDamageValue());
            h.succeed();
        });
    }

    private static LivingEntity target(GameTestHelper h,ServerPlayer p) {
        var cow=h.spawn(EntityType.COW,h.relativePos(p.blockPosition().south(2)));
        cow.moveTo(p.getX(),p.getEyeY()-cow.getEyeHeight(),p.getZ()+2,180,0);
        return cow;
    }

    private static void jaw(GameTestHelper h,ServerPlayer p,ItemStack item,LivingEntity cow,boolean cut) {
        cow.clearFire();
        cow.setDeltaMovement(Vec3.ZERO);
        press(h,p,item,0);
        h.assertTrue(cow.getRemainingFireTicks()==(cut ? 0 : 80),"Jaw fire ticks "+cow.getRemainingFireTicks());
        // The original right click also propels nearby entities. This stays on the jaw.
        expect(h,cow,new Vec3(0,0,1),"Jaw's separate motion");
    }

    @GameTest(template="arena",batch="mod_impact",timeoutTicks=160)
    public static void fieryJawIgnition(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(3,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(5));
            var original=target(h,p);
            var other=target(h,q);
            var item=tool("legendary_monsters:fiery_jaw");
            var from=held(p,item);
            jaw(h,p,item,original,false);
            var sheet=take(h,from,"use_fire/item","target/fire");
            jaw(h,p,item,original,true);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),reload(sheet));
            press(h,q,stick,0);
            h.assertTrue(other.getRemainingFireTicks()==80 && !original.isOnFire() && !q.isOnFire(),"Wrong fire target");
            expect(h,other,Vec3.ZERO,"Stick copied the jaw's motion");
            give(h,from,take(h,held(p,stick),"take/use_fire",""));
            other.clearFire();
            press(h,q,stick,0);
            h.assertTrue(!other.isOnFire() && !ToolRatings.altered(item),"Ignition lingered");
            jaw(h,p,item,original,false);
            System.out.println("MOD_IMPACT_JAW legendary_monsters:fiery_jaw native=80/0/80 stick=80/0 motion=kept cooldown=kept");
            h.succeed();
        });
    }
}
