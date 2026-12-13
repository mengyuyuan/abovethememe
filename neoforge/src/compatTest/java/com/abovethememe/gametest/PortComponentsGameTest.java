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
public final class PortComponentsGameTest {
    @GameTest(template = "arena", batch = "port_components")
    public static void independentNestedDataAfterSplitAndReload(GameTestHelper h) {
        var stack = new ItemStack(Items.APPLE, 2);
        var first = StackData.getOrCreateTag(stack);
        var child = StackData.getOrCreateTagElement(stack, "test");
        first.putInt("oldRef", 17);
        child.putInt("value", 1);
        var split = stack.split(1);
        child.putInt("value", 2);
        var saved = StackData.load(StackData.serializeNBT(split));
        h.assertTrue(StackData.getTag(saved).getInt("oldRef") == 17, "Nested access detached its parent");
        h.assertTrue(StackData.getTag(saved).getCompound("test").getInt("value") == 1, "Split changed with source");
        StackData.getTag(split).getCompound("test").putInt("value", 3);
        h.assertTrue(StackData.getTag(stack).getCompound("test").getInt("value") == 2, "Child is shared");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "port_components")
    public static void migrateOnlyOurLegacyFieldsAndKeepNewerValues(GameTestHelper h) {
        var old = new CompoundTag();
        var caps = new CompoundTag();
        var flat = new CompoundTag();
        flat.putBoolean("is2d", true);
        caps.put("abovethememe:flat2d", flat);
        caps.put("anothermod:test", flat.copy());
        old.put("ForgeCaps", caps);
        var legacy = new CompoundTag();
        legacy.putInt("abovethememe:one", 1);
        legacy.putInt("abovethememe:two", 2);
        legacy.putInt("anothermod:test", 3);
        old.put("ForgeData", legacy);
        var newer = new CompoundTag();
        newer.putInt("abovethememe:two", 20);
        old.put("NeoForgeData", newer);
        var saved = Attachments.upgradeEntity(old);
        var imported = saved.getCompound("neoforge:attachments");
        var data = saved.getCompound("NeoForgeData");
        h.assertTrue(imported.getCompound("abovethememe:flat2d").getBoolean("is2d")
                && !imported.contains("anothermod:test") && !data.contains("anothermod:test"), "Foreign data imported");
        h.assertTrue(data.getInt("abovethememe:one") == 1 && data.getInt("abovethememe:two") == 20
                && !old.contains("neoforge:attachments") && Attachments.upgradeEntity(saved).equals(saved),
                "Migration changed source or overwrote new state");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "port_components")
    public static void nativeEnchantMovesThroughPaperAndStealthView(GameTestHelper h) {
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        var id = Port.enchantments().getHolderOrThrow(Enchantments.SHARPNESS);
        sword.enchant(id, 3);
        var row = ItemMechanicInspector.collectItemEntries(sword).stream()
                .filter(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_ITEM_ENCHANT).findFirst().orElseThrow();
        var paper = ItemMechanicInspector.severItemTrait(sword, row.kind(), row.traitBit(), row.keyId());
        h.assertTrue(!paper.isEmpty() && sword.getEnchantmentLevel(id) == 0, "Native enchantment stayed");
        var target = new ItemStack(Items.APPLE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(target, StackData.load(StackData.serializeNBT(paper))), "Graft failed");
        var saved = StackData.load(StackData.serializeNBT(target));
        h.assertTrue(ConceptItemGrafting.createStealthTooltipCopy(saved).getEnchantmentLevel(id) == 0
                && saved.getEnchantmentLevel(id) == 3, "Stealth view exposed or removed graft");
        h.assertTrue(ConceptItemGrafting.createStealthTooltipCopy(sword).getEnchantmentLevel(id) == 3,
                "Source tooltip reveals cutting");
        h.succeed();
    }
}
