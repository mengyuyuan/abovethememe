package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class DoseMealGameTest {
    static ItemStack potion() {
        return PotionUtils.setCustomEffects(new ItemStack(Items.POTION),java.util.List.of(
                new MobEffectInstance(MobEffects.POISON,137,1,true,false,false),
                new MobEffectInstance(MobEffects.WITHER,100)));
    }

    @GameTest(template="arena",batch="dose_meal",timeoutTicks=100)
    public static void redirectPoisonFromApple(GameTestHelper h) {
        ready(h,()->new DoseMealGameTestCases(h).transfer(true));
    }

    @GameTest(template="arena",batch="dose_meal",timeoutTicks=100)
    public static void zeroChanceOnFeed(GameTestHelper h) {
        ready(h,()->new DoseMealGameTestCases(h).transfer(false));
    }

    @GameTest(template="arena",batch="dose_meal",timeoutTicks=100)
    public static void batchAfterRedirect(GameTestHelper h) {
        ready(h,()->new DoseMealGameTestCases(h).batch());
    }

    @GameTest(template="arena",batch="dose_meal",timeoutTicks=100)
    public static void cakeBiteOrStep(GameTestHelper h) {
        ready(h,()->new DoseMealGameTestCases(h).cake());
    }
}
