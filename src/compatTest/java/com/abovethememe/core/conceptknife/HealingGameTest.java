package com.abovethememe.core.conceptknife;

import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class HealingGameTest {
    static ItemStack bottle(Item item) {
        return PotionUtils.setPotion(new ItemStack(item),Potions.HEALING);
    }

    @GameTest(template="arena",batch="healing",timeoutTicks=100)
    public static void hydra(GameTestHelper h) {
        ready(h,()->HydraImpactGameTestCases.healing(h));
    }

    @GameTest(template="arena",batch="healing",timeoutTicks=100)
    public static void splash(GameTestHelper h) {
        ready(h,()->new HealingPotionGameTestCases(h).transfer(false));
    }

    @GameTest(template="arena",batch="healing",timeoutTicks=100)
    public static void cloud(GameTestHelper h) {
        ready(h,()->new HealingPotionGameTestCases(h).transfer(true));
    }

    @GameTest(template="arena",batch="healing",timeoutTicks=100)
    public static void meal(GameTestHelper h) {
        ready(h,()->new HealingPotionGameTestCases(h).meal());
    }

    @GameTest(template="arena",batch="healing",timeoutTicks=100)
    public static void roles(GameTestHelper h) {
        ready(h,()->new HealingGameTestCases(h).roles());
    }

    @GameTest(template="arena",batch="healing",timeoutTicks=100)
    public static void carriers(GameTestHelper h) {
        ready(h,()->new HealingGameTestCases(h).carriers());
    }

    @GameTest(template="arena",batch="healing",timeoutTicks=100)
    public static void waves(GameTestHelper h) {
        ready(h,()->new HealingGameTestCases(h).waves());
    }

    @GameTest(template="arena",batch="healing",timeoutTicks=100)
    public static void release(GameTestHelper h) {
        ready(h,()->new HealingGameTestCases(h).release());
    }
}
