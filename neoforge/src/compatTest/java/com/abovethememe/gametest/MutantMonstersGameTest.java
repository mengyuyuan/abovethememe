package com.abovethememe.gametest;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.port.Attachments;
import com.abovethememe.port.Port;
import com.abovethememe.port.StackData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class MutantMonstersGameTest {
    private static double attack(ItemStack stack) {
        return StackData.getAttributeModifiers(stack, EquipmentSlot.MAINHAND)
                .get(Attributes.ATTACK_DAMAGE.value()).stream().mapToDouble(m -> m.amount()).sum();
    }

    @GameTest(template = "arena", batch = "port_mutantmonsters")
    public static void moveRealHulkHammerModifierToApple(GameTestHelper h) {
        var hammer = new ItemStack(BuiltInRegistries.ITEM.getOptional(
                ResourceLocation.parse("mutantmonsters:hulk_hammer")).orElseThrow());
        var apple = new ItemStack(Items.APPLE);
        double nativeDamage = attack(hammer);
        h.assertTrue(nativeDamage > 0 && attack(apple) == 0, "Invalid controls");
        var row = ItemMechanicInspector.collectItemEntries(hammer).stream()
                .filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_ITEM_ATTR && e.keyId().contains("attack_damage"))
                .findFirst().orElseThrow();
        var paper = ItemMechanicInspector.severItemTrait(hammer, row.kind(), row.traitBit(), row.keyId());
        h.assertTrue(!paper.isEmpty() && attack(hammer) == 0, "Source retained its modifier");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple, StackData.load(StackData.serializeNBT(paper))), "Graft rejected");
        var loaded = StackData.load(StackData.serializeNBT(apple));
        h.assertTrue(attack(loaded) == nativeDamage, "Loaded apple has " + attack(loaded) + ", expected " + nativeDamage);
        h.assertTrue(ItemMechanicInspector.severItemTrait(hammer, row.kind(), row.traitBit(), row.keyId()).isEmpty(),
                "Same ability could be cut twice");
        h.succeed();
    }
}
