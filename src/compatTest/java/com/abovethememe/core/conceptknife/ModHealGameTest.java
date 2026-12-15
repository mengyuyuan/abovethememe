package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
public final class ModHealGameTest {
    private static void hp(GameTestHelper h,ServerPlayer who,float expected,String step) {
        h.assertTrue(Math.abs(who.getHealth()-expected)<.0001f,step+" expected "+expected+" got "+who.getHealth());
    }

    private static void useStick(GameTestHelper h,ServerPlayer q,ItemStack stick,float amount) {
        q.setItemInHand(MAIN_HAND,stick);
        q.setHealth(6);
        stick.use(h.getLevel(),q,MAIN_HAND);
        hp(h,q,6+amount,"Moved healing");
        h.assertTrue(q.getActiveEffects().isEmpty(),"Copied a secondary effect");
    }

    private static void hit(GameTestHelper h,ServerPlayer p,ItemStack item,float amount) {
        p.setItemInHand(MAIN_HAND,item);
        p.setHealth(8);
        var cow=EntityType.COW.create(h.getLevel());
        cow.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
        if (item.is(Items.STICK)) {
            item.use(h.getLevel(),p,MAIN_HAND);
            hp(h,p,8,"Melee healing fired on right click");
            p.attack(cow);
            h.assertTrue(cow.getHealth()<cow.getMaxHealth(),"Stick missed");
        } else {
            int before=item.getDamageValue();
            item.hurtEnemy(cow,p);
            h.assertTrue(item.getDamageValue()==before+1,"Keres wear changed");
        }
        hp(h,p,8+amount,"Melee healing");
    }

    @GameTest(template="arena",batch="mod_heal",timeoutTicks=160)
    public static void keresLeech(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(4,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(3));
            var blade=tool("celestisynth:keres");
            var from=held(p,blade);
            hit(h,p,blade,.35f);
            var paper=take(h,from,"hit_heal/item","user/heal");
            hit(h,p,blade,0);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),reload(paper));
            hit(h,q,stick,.35f);
            hp(h,p,8,"Melee healing returned to old owner");
            give(h,from,take(h,held(p,stick),"take/hit_heal",""));
            hit(h,q,stick,0);
            hit(h,p,blade,.35f);
            h.assertTrue(!ToolRatings.altered(blade),"Keres healing hole lingered");
            System.out.println("MOD_HEAL_KERES celestisynth:keres user=.35/0/.35 melee_stick=.35/0 right_click=0 wear=3");
            h.succeed();
        });
    }

    private static void inject(GameTestHelper h,ServerPlayer p,ItemStack stack,boolean heal) {
        p.removeAllEffects();
        p.setHealth(8);
        p.setItemInHand(MAIN_HAND,stack);
        int before=stack.getCount();
        stack.use(h.getLevel(),p,MAIN_HAND);
        stack.releaseUsing(h.getLevel(),p,stack.getUseDuration()-12);
        p.stopUsingItem();
        hp(h,p,heal ? 12 : 8,"Syringe release");
        var regen=p.getEffect(MobEffects.REGENERATION);
        h.assertTrue(stack.getCount()==before-1 && regen!=null && regen.getAmplifier()==1 && regen.getDuration()==400,
                "Lost native syringe cost or regeneration");
    }

    @GameTest(template="arena",batch="mod_heal",timeoutTicks=160)
    public static void syringeRelease(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(4,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(3));
            var stack=tool("spore:vampiric_syringe");
            stack.setCount(2);
            inject(h,p,stack,true);
            var from=held(p,stack);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),take(h,from,"release_heal/item","user/heal"));
            useStick(h,q,stick,4);
            give(h,from,take(h,held(p,stick),"take/release_heal",""));
            useStick(h,q,stick,0);
            h.assertTrue(!ToolRatings.altered(stack),"Syringe healing hole lingered");
            inject(h,p,stack,true);
            // A syringe is consumed on release. Check the severed use on a fresh single dose.
            var last=tool("spore:vampiric_syringe");
            give(h,held(p,stick),take(h,held(p,last),"release_heal/item","user/heal"));
            inject(h,p,last,false);
            useStick(h,q,stick,4);
            hp(h,p,8,"Consumed syringe retained healing");
            System.out.println("MOD_HEAL_SYRINGE spore:vampiric_syringe base=4 restored=4 cut=0 stick=4/0/4 regen=400xII cost=1");
            h.succeed();
        });
    }
}
