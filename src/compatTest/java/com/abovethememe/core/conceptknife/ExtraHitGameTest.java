package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ExtraHitGameTest {
    @GameTest(template="arena",batch="extra_hit",timeoutTicks=120)
    public static void extraSweepDamage(GameTestHelper h) {
        ready(h,()->new ExtraHitGameTestCases(h).sweep());
    }

    private static void magic(GameTestHelper h,LivingEntity victim,float amount) {
        var cause=victim.getLastDamageSource();
        h.assertTrue(victim.getHealth()==victim.getMaxHealth()-amount && (amount==0 ? cause==null :
                cause!=null && cause.is(DamageTypes.MAGIC) && cause.getEntity()==null),
                "Wrong magic hit: expected "+amount+" got "+(victim.getMaxHealth()-victim.getHealth())+" "+cause);
    }

    // The original callback only triggers on undead. Isolate it from the
    // primary attack's damage cooldown so the exact magic amount is visible.
    private static void silver(GameTestHelper h,ServerPlayer p,ItemStack sword,float amount) {
        p.setItemInHand(MAIN_HAND,sword);
        var target=EntityType.SKELETON.create(h.getLevel());
        int wear=sword.getDamageValue();
        sword.hurtEnemy(target,p);
        magic(h,target,amount);
        h.assertTrue(sword.getDamageValue()==wear+1,"Silver sword lost native wear");
    }

    private static void borrowed(GameTestHelper h,ServerPlayer p,ItemStack stick,float amount) {
        p.setItemInHand(MAIN_HAND,stick);
        var target=EntityType.COW.create(h.getLevel());
        MiningGrants.hit(p,target);
        magic(h,target,amount);
    }

    @GameTest(template="arena",batch="extra_hit",timeoutTicks=120)
    public static void extraSilverDamage(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(3));
            var sword=tool("iceandfire:silver_sword");
            ConceptRules.write(sword).putString("mode","silver_"+p.getStringUUID());
            float amount=((SwordItem)sword.getItem()).getDamage()+3;
            silver(h,p,sword,amount);
            var source=held(p,sword);
            var extra=take(h,source,"hit_damage/item","target/minecraft:magic");
            silver(h,p,sword,0);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),reload(extra));
            stick=reload(stick);
            borrowed(h,q,stick,amount);
            give(h,source,reload(take(h,held(p,stick),"take/hit_damage","")));
            borrowed(h,q,stick,0);
            silver(h,p,sword,amount);
            h.assertTrue(!ToolRatings.altered(sword) && MiningGrants.on(stick)==null,"Residual silver damage");
            System.out.println("HIT_COST_SILVER iceandfire:silver_sword magic="+amount+"/0/"+amount+" stick="+amount+"/0 wear=3");
            h.succeed();
        });
    }
}
