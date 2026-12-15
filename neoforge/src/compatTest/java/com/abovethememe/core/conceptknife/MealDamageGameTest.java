package com.abovethememe.core.conceptknife;

import com.abovethememe.port.PotionUtils;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class MealDamageGameTest {
    static ItemStack bottle() {
        return PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.HARMING);
    }

    static ServerPlayer diner(GameTestHelper h,ServerPlayer stub) {
        var level=h.getLevel();
        return new ServerPlayer(level.getServer(),level,stub.getGameProfile(),net.minecraft.server.level.ClientInformation.createDefault());
    }

    @GameTest(template="arena",batch="meal_direct",timeoutTicks=100)
    public static void transferDirectMealDamage(GameTestHelper h) {
        ready(h,()->new MealDamageGameTestCases(h).route());
    }

    @GameTest(template="arena",batch="meal_direct",timeoutTicks=100)
    public static void preventDuplicatePotionDamage(GameTestHelper h) {
        ready(h,()->new MealDamageGameTestCases(h).potion());
    }
}
