package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class WearRouteGameTest {
    static void wear(ItemStack stack,ServerPlayer owner,InteractionHand hand,int amount) {
        stack.hurtAndBreak(amount,owner,hand==InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }

    @GameTest(template="arena",batch="wear_route",timeoutTicks=100)
    public static void moveWearThroughFiveCarriers(GameTestHelper h) {
        ready(h,()->new WearRouteGameTestCases(h).carriers());
    }

    @GameTest(template="arena",batch="wear_route",timeoutTicks=100)
    public static void directWearAndBrokenHost(GameTestHelper h) {
        ready(h,()->new WearRouteGameTestCases(h).directAndBreak());
    }

    @GameTest(template="arena",batch="wear_route",timeoutTicks=100)
    public static void flipAndReturnOneWearWave(GameTestHelper h) {
        ready(h,()->new WearRouteGameTestCases(h).waves());
    }
}
