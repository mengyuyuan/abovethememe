package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.MealDamageGameTestCases.diner;
import static com.abovethememe.core.conceptknife.MealDamageGameTestCases.flip;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ExtraMealsGameTest {
    private static final String SALAD="phayriosisreborn:thornweed_salad";
    private static final String CAUSE="phayriosisreborn:eatenbythehellscape";

    private static void checkHit(GameTestHelper h,ServerPlayer user,int delta) {
        h.assertTrue(user.getHealth()==10+delta,"Expected "+(10+delta)+" HP, got "+user.getHealth());
        var hit=user.getLastDamageSource();
        if (delta<0) h.assertTrue(hit!=null && hit.getEntity()==null && hit.getDirectEntity()==null
                && hit.typeHolder().unwrapKey().orElseThrow().location().toString().equals(CAUSE),
                "Changed custom salad damage type or invented attacker");
        else h.assertTrue(hit==null,"Unexpected damage before healing");
    }

    private static void checkEffect(GameTestHelper h,ServerPlayer user,String name,int ticks) {
        var effect=BuiltInRegistries.MOB_EFFECT.getOptional(ResourceLocation.tryParse("phayriosisreborn:"+name)).orElseThrow();
        var applied=user.getEffect(effect);
        h.assertTrue(applied!=null && applied.getDuration()==ticks && applied.getAmplifier()==0,
                "Changed "+name+" on salad: "+applied);
    }

    private static void eat(GameTestHelper h,ItemStack salad,int delta) {
        var user=diner(h,h.absolutePos(new BlockPos(5,4,4)));
        user.setHealth(10);
        finish(user,salad);
        checkHit(h,user,delta);
        h.assertTrue(salad.isEmpty() && user.getMainHandItem().is(Items.BOWL)
                && user.getInventory().countItem(Items.BOWL)==1 && user.getFoodData().getFoodLevel()==18,
                "Lost nutrition, changed serving size or bowl count");
        checkEffect(h,user,"foreign_blood",100);
        checkEffect(h,user,"phayriosis",600);
    }

    @GameTest(template="arena",batch="mod_meal_direct",timeoutTicks=110)
    public static void thornweedSalad(GameTestHelper h) {
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(5,4,2));
            var owner=player(h,at);
            var donor=tool(SALAD);
            var source=held(owner,donor);
            eat(h,donor.copy(),-3);
            var paper=take(h,source,"finish_damage/item","user/"+CAUSE);
            String ticket=ConceptRules.key(paper);
            eat(h,donor.copy(),0);

            var stick=new ItemStack(Items.STICK);
            give(h,held(owner,stick),reload(paper));
            stick=reload(stick);
            var user=diner(h,at.south(3));
            user.setItemInHand(MAIN_HAND,stick);
            user.setHealth(10);
            user.getFoodData().setFoodLevel(8);
            stick.use(h.getLevel(),user,MAIN_HAND);
            checkHit(h,user,-3);
            h.assertTrue(user.getFoodData().getFoodLevel()==8 && user.getActiveEffects().isEmpty()
                    && user.getMainHandItem().is(Items.STICK) && user.getInventory().countItem(Items.BOWL)==0,
                    "Stick copied an uncut part of the salad");

            var host=held(owner,stick);
            var back=take(h,host,"take/finish_damage","");
            h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.read(host)==null,"Lost or duplicated ticket");
            flip(h,held(owner,back),true);
            give(h,source,reload(back));
            eat(h,donor.copy(),3);
            var reversed=take(h,source,"finish_damage/item","user/"+CAUSE);
            flip(h,held(owner,reversed),false);
            give(h,source,reload(reversed));
            h.assertTrue(!ToolRatings.altered(donor),"Salad was not restored");
            eat(h,donor,-3);
            System.out.println("MOD_MEAL_DIRECT_SALAD "+SALAD+" native=-3/0/+3/-3 hunger=10 bowl=1 effects=100,600 stick=-3 cause="+CAUSE);
            h.succeed();
        });
    }
}
