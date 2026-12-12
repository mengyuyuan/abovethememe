package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ItemCallbacks;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.extensions.IForgeItem;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemCallbackDetectionGameTest {
    // Class literals only. These types must never add synthetic items to the registry.
    private static class Overloads extends Item {
        Overloads() { super(new Item.Properties()); }
        public void inventoryTick(Level level, Entity holder, int slot, boolean selected) {}
        public void onArmorTick(ItemStack stack, Level level, ServerPlayer owner) {}
        public boolean hurtEnemy(ItemStack stack, Player target, LivingEntity actor) { return true; }
        public void useOn(Level level) {}
        public void onEntitySwing() {}
    }

    private static class InventoryParent extends Overloads {
        @Override public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {}
    }

    private interface CustomArmor extends IForgeItem {
        @Override default void onArmorTick(ItemStack stack, Level level, Player player) {}
    }

    private static class Child extends InventoryParent implements CustomArmor {}

    private static class ForgeOnly extends Overloads {
        @Override public void onInventoryTick(ItemStack stack, Level level, Player owner, int slot, int selected) {}
    }

    @GameTest(template="arena", batch="knife_item_callback_detection")
    public static void exactSignaturesAndInheritedDefaults(GameTestHelper h) {
        h.assertTrue(ItemCallbacks.describeClass(Overloads.class).isEmpty(), "A helper overload was mistaken for an item hook");
        h.assertTrue("背包被动".equals(ItemCallbacks.describeClass(InventoryParent.class)), "Five-argument vanilla tick missing");
        h.assertTrue("背包被动".equals(ItemCallbacks.describeClass(ForgeOnly.class)), "Forge tick missing");
        h.assertTrue("背包被动·穿戴被动".equals(ItemCallbacks.describeClass(Child.class)),
                "Superclass hook or inherited Forge default was lost");
        h.assertTrue(ItemCallbacks.describe(Items.STICK).isEmpty() && ItemCallbacks.describe(Items.STONE).isEmpty(),
                "Base item and ordinary block placement are not independent transferable powers");
        h.assertTrue(ItemCallbacks.inventory(Items.FILLED_MAP) && ItemCallbacks.vanillaInventory(Items.FILLED_MAP)
                && !ItemCallbacks.forgeInventory(Items.FILLED_MAP)
                && ItemMechanicInspector.overridesInventoryTick(Items.FILLED_MAP), "Filled map tick signature changed");
        h.assertTrue(ItemCallbacks.hit(Items.IRON_SWORD) && !ItemCallbacks.leftClick(Items.IRON_SWORD)
                && ItemCallbacks.mining(Items.IRON_SWORD) && ItemCallbacks.interact(Items.NAME_TAG)
                && ItemCallbacks.use(Items.BOW) && ItemCallbacks.useOn(Items.BONE_MEAL)
                && !ItemCallbacks.use(Items.BONE_MEAL), "Use, attack, interaction and tool dispatch must remain separate");
        h.succeed();
    }

    @GameTest(template="arena", batch="knife_item_callback_detection")
    public static void realRegisteredItemsAndVisibleCutAgree(GameTestHelper h) {
        int total=0, inv=0, armor=0, hit=0, swing=0, left=0, use=0;
        for (var item : ForgeRegistries.ITEMS.getValues()) {
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
            if (key == null || key.getNamespace().equals("minecraft") || key.getNamespace().equals(AboveTheMemeMod.MOD_ID))
                continue;
            total++;
            if (ItemCallbacks.inventory(item)) inv++;
            if (ItemCallbacks.armor(item)) armor++;
            if (ItemCallbacks.hit(item)) hit++;
            if (ItemCallbacks.swing(item)) swing++;
            if (ItemCallbacks.leftClick(item)) left++;
            if (ItemCallbacks.use(item)) use++;
            h.assertTrue(ItemCallbacks.inventory(item) == ItemMechanicInspector.overridesInventoryTick(item)
                    && ItemCallbacks.armor(item) == ItemMechanicInspector.overridesArmorTick(item),
                    "Inspector and actual passive dispatch disagree for " + key);
        }
        h.assertTrue(inv>0 && armor>0 && hit>0 && use>0, "Expected live third-party inventory, armor, hit and use overrides");
        var id = ResourceLocation.tryParse("iceandfire:lich_staff");
        var item = ForgeRegistries.ITEMS.getValue(id);
        h.assertTrue(ItemCallbacks.use(item) && !ItemCallbacks.describe(item).isEmpty(), "Lich staff use hook was missed");
        ItemStack staff = new ItemStack(item);
        var row = ItemMechanicInspector.collectItemEntries(staff).stream()
                .filter(e -> e.keyId().equals("item_power:"+id)).findFirst().orElseThrow();
        h.assertTrue(row.title().contains(ItemCallbacks.describe(item)) && !row.severed(), "Callback list missing from UI");
        var paper = ItemMechanicInspector.severItemTrait(staff,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,row.keyId());
        h.assertTrue(!paper.isEmpty() && ItemMechanicInspector.collectItemEntries(staff).stream()
                        .anyMatch(e -> e.keyId().equals(row.keyId()) && e.severed()),
                "Displayed native callback was not severed");
        AboveTheMemeMod.LOGGER.info("ITEM_CALLBACK_SCAN_PASS modItems={} inventory={} armor={} hit={} swing={} left={} use={}",
                total, inv, armor, hit, swing, left, use);
        h.succeed();
    }
}
