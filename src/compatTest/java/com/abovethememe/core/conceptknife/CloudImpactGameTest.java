package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class CloudImpactGameTest {
    static ItemStack poison() {
        return PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION),Potions.POISON);
    }

    static String legacyMode() {
        return "#"+java.util.UUID.nameUUIDFromBytes(
                "{Potion=minecraft:poison}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    static ItemStack custom(int duration) {
        var slow=new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,duration);
        return PotionUtils.setCustomEffects(poison(),java.util.List.of(slow));
    }

    @GameTest(template="arena",batch="cloud_impact",timeoutTicks=100)
    public static void mixtures(GameTestHelper h) {
        ready(h,()->{
            var stack=custom(240);
            h.assertTrue(InheritanceEngine.canTransfer(stack),"Blocked antidote reference "+stack.getTag());
            var dose=stack.getTag().getList("CustomPotionEffects",10).getCompound(0);
            var ref=dose.getList("CurativeItems",10).getCompound(0);
            ref.putString("owner","bound");
            h.assertTrue(!InheritanceEngine.canTransfer(stack),"Accepted nested item data");
            new CloudImpactGameTestCases(h).mixtures();
        });
    }

    static ItemStack slow() {
        return PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION),Potions.SLOWNESS);
    }

    @GameTest(template="arena",batch="cloud_impact",timeoutTicks=100)
    public static void transfer(GameTestHelper h) {
        ready(h,()->new CloudImpactGameTestCases(h).transfer());
    }

    @GameTest(template="arena",batch="cloud_impact",timeoutTicks=100)
    public static void snapshot(GameTestHelper h) {
        ready(h,()->new CloudImpactGameTestCases(h).snapshot());
    }

    @GameTest(template="arena",batch="cloud_impact",timeoutTicks=100)
    public static void owners(GameTestHelper h) {
        ready(h,()->new CloudImpactGameTestCases(h).owners());
    }
}
