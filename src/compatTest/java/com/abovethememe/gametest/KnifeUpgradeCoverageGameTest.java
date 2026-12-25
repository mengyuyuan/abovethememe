package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.*;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeUpgradeCoverageGameTest {
    @GameTest(template="arena",batch="knife_upgrade_template_copy",timeoutTicks=200)
    public static void spentTemplateCannotFundFreshTemplates(GameTestHelper h) {
        KnifeBorrowedToolGameTest.arena(h,s->{
            var template=new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
            var grid=new net.minecraft.world.inventory.TransientCraftingContainer(s.miner().inventoryMenu,3,3);
            for (int i=0;i<9;i++) grid.setItem(i,new ItemStack(Items.DIAMOND));
            grid.setItem(4,new ItemStack(Items.NETHERRACK));
            grid.setItem(1,template);
            var recipes=s.level().getRecipeManager();
            var craft=net.minecraft.world.item.crafting.RecipeType.CRAFTING;
            var nativeRecipe=recipes.getRecipeFor(craft,grid,s.level()).orElseThrow();
            var copies=nativeRecipe.assemble(grid,s.level().registryAccess());
            h.assertTrue(copies.is(template.getItem()) && copies.getCount()==2,"Missing control");
            var key="minecraft:netherite_upgrade_smithing_template";
            var sheet=s.cut(template,UpgradePart.KEY+key);
            grid.setItem(1,ItemStack.of(template.serializeNBT()));
            h.assertTrue(UpgradePart.cut(grid.getItem(1)) && !nativeRecipe.matches(grid,s.level())
                    && recipes.getRecipeFor(craft,grid,s.level()).isEmpty()
                    && ItemMechanicInspector.severItemTrait(template,KIND_ITEM_SPECIAL,0,IngredientPower.KEY+key).isEmpty(),
                    "Spent template created new copies or material identity");
            var host=new ItemStack(Items.APPLE);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,sheet)
                    && UpgradePart.effective(host).is(template.getItem()),"Legitimate graft was lost");
            AboveTheMemeMod.LOGGER.info("UPGRADE_COPY_PASS control=2 spent=0 transferred=1");
        });
    }

    @GameTest(template="arena",batch="knife_upgrade_census",timeoutTicks=800)
    public static void roundTripEveryDiscoveredComponent(GameTestHelper h) throws Exception {
        var ids=ForgeRegistries.ITEMS.getEntries().stream().filter(e->e.getValue()!=Items.AIR)
                .map(e->e.getKey().location()).filter(id->!id.getNamespace().equals("minecraft")
                        && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID)).sorted().toList();
        var results=new ArrayList<String>();
        var errors=new ArrayList<String>();
        results.add("item\tcandidate\tcut\tgraft\trestore");
        int count=0;
        for (var id:ids) {
            String key=UpgradePart.KEY+id;
            var donor=new ItemStack(ForgeRegistries.ITEMS.getValue(id));
            boolean candidate=ItemMechanicInspector.collectItemEntries(donor).stream()
                    .anyMatch(e->!e.severed() && e.kind()==KIND_ITEM_SPECIAL && key.equals(e.keyId()));
            if (!candidate) {
                results.add(id+"\t0\t0\t0\t0");
                continue;
            }
            count++;
            var original=donor.copy();
            ItemStack sheet=ItemMechanicInspector.severItemTrait(donor,KIND_ITEM_SPECIAL,0,key);
            boolean cut=!sheet.isEmpty() && UpgradePart.cut(donor) && UpgradePart.effective(donor).isEmpty()
                    && ItemMechanicInspector.severItemTrait(donor,KIND_ITEM_SPECIAL,0,key).isEmpty();
            ItemStack host=new ItemStack(Items.COBBLESTONE);
            boolean graft=cut && ConceptItemGrafting.canGraft(host,sheet) && ConceptItemGrafting.graftTraitOntoItem(host,sheet);
            host=ItemStack.of(host.serializeNBT());
            graft=graft && ItemStack.matches(original,UpgradePart.effective(host)) && !ConceptItemGrafting.canGraft(host,sheet);
            var back=ItemMechanicInspector.severItemTrait(host,KIND_ITEM_SPECIAL,0,"ungraft:0");
            boolean restored=graft && ItemStack.matches(sheet,back)
                    && ConceptItemGrafting.graftTraitOntoItem(donor,back.copy()) && !UpgradePart.cut(donor)
                    && !UpgradePart.has(donor) && !UpgradePart.has(host) && host.is(Items.COBBLESTONE)
                    && ItemMechanicInspector.severItemTrait(host,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty();
            results.add(id+"\t1\t"+(cut?1:0)+"\t"+(graft?1:0)+"\t"+(restored?1:0));
            if (!restored) errors.add(id.toString());
        }
        Files.write(Path.of("knife-upgrade-coverage.tsv"),results);
        h.assertTrue(errors.isEmpty(),"Upgrade roundtrip failed "+errors);
        AboveTheMemeMod.LOGGER.info("UPGRADE_CENSUS_PASS items={} components={}",ids.size(),count);
        h.succeed();
    }
}
