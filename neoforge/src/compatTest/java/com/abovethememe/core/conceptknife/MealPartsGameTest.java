package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class MealPartsGameTest {
    @GameTest(template="arena",batch="meal_parts",timeoutTicks=160)
    public static void actualDragonMealMovesThroughFiveHosts(GameTestHelper h) {
        MealPartsGameTestCases.actualDragonMealMovesThroughFiveHosts(h);
    }
    @GameTest(template="arena",batch="meal_parts",timeoutTicks=160)
    public static void fireMovesInsideTheWholeServing(GameTestHelper h) {
        MealPartsGameTestCases.fireMovesInsideTheWholeServing(h);
    }
    @GameTest(template="arena",batch="meal_parts",timeoutTicks=160)
    public static void slowVisitorAndPreserveDataDoses(GameTestHelper h) {
        MealPartsGameTestCases.slowVisitorAndPreserveDataDoses(h);
    }
    @GameTest(template="arena",batch="meal_parts",timeoutTicks=160)
    public static void controlledMealEffectsAreIndependent(GameTestHelper h) {
        MealPartsGameTestCases.controlledMealEffectsAreIndependent(h);
    }
}
