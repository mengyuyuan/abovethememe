package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.UpgradePart;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterials;
import net.minecraft.world.item.armortrim.TrimPatterns;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

/** For every loaded vanilla-format smithing recipe, compare actual outputs from both forms of each template. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeSmithingUpgradeGameTest {
    @GameTest(template="arena", batch="knife_smithing_upgrade", timeoutTicks=400)
    public static void compareTemplatesInSurvivalSmithingMenu(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,3,4));
        level.setBlockAndUpdate(pos,Blocks.SMITHING_TABLE.defaultBlockState());
        var smith=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"SmithQA"));
        smith.setGameMode(GameType.SURVIVAL);
        smith.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
        var station=new Station(level,smith,ContainerLevelAccess.create(level,pos));
        var recipes=level.getRecipeManager().getAllRecipesFor(RecipeType.SMITHING).stream()
                .sorted(Comparator.comparing(SmithingRecipe::getId)).toList();
        var nativeRows=new TreeMap<String,List<String>>();
        var graftedRows=new TreeMap<String,List<String>>();
        int skipped=0, pairs=0, trims=0;
        for (var recipe:recipes) {
            Class<?> schema=recipe instanceof SmithingTransformRecipe ? SmithingTransformRecipe.class
                    : recipe instanceof SmithingTrimRecipe ? SmithingTrimRecipe.class : null;
            if (schema==null || recipe.isIncomplete()) {
                AboveTheMemeMod.LOGGER.info("UPGRADE_SMITH_SKIP id={} type={}",recipe.getId(),recipe.getClass().getName());
                skipped++;
                continue;
            }
            var templates=ingredients(schema,recipe,"template");
            var bases=ingredients(schema,recipe,"base");
            var additions=ingredients(schema,recipe,"addition");
            h.assertTrue(templates.length>0,"No template for "+recipe.getId());
            for (var sample:templates) {
                var template=sample.copyWithCount(1);
                String key=id(template);
                try {
                    var input=station.find(recipe,template,bases,additions);
                    var original=station.smith(input,template,ItemStack.EMPTY);
                    var host=new ItemStack(Items.OAK_PLANKS).setHoverName(Component.literal("Returned carrier"));
                    host.getOrCreateTag().putInt("test_marker",48);
                    var installed=station.transfer(input,template,host.copy());
                    var grafted=station.smith(input,installed,host);
                    check(ItemStack.matches(original,grafted),"different result NBT");
                    nativeRows.computeIfAbsent(key,k->new ArrayList<>()).add(station.describe(recipe,input,template,original));
                    graftedRows.computeIfAbsent(key,k->new ArrayList<>()).add(station.describe(recipe,input,template,grafted));
                    pairs++;
                    if (recipe instanceof SmithingTrimRecipe) trims++;
                } catch (RuntimeException | AssertionError failure) {
                    h.fail("Smithing "+recipe.getId()+" / "+key+" failed: "+failure);
                    return;
                }
            }
        }
        h.assertTrue(trims>0 && nativeRows.containsKey("minecraft:netherite_upgrade_smithing_template"),
                "Missing trim or upgrade controls");
        nativeRows.forEach((key,results)->UpgradeCheck.passed(key,"smithing",String.join(" | ",results),
                String.join(" | ",graftedRows.get(key))));
        AboveTheMemeMod.LOGGER.info("UPGRADE_SMITH_PASS recipes={} tested={} templates={} skipped={} pairs={} trims={}",
                recipes.size(),recipes.size()-skipped,nativeRows.size(),skipped,pairs,trims);
        h.succeed();
    }

    private static ItemStack[] ingredients(Class<?> schema,SmithingRecipe recipe,String field) {
        try {
            var member=schema.getDeclaredField(field);
            member.setAccessible(true);
            return ((Ingredient)member.get(recipe)).getItems();
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(recipe.getId().toString(),ex); }
    }

    private static String id(ItemStack stack) { return ForgeRegistries.ITEMS.getKey(stack.getItem()).toString(); }
    private static ItemStack reload(ItemStack stack) { return ItemStack.of(stack.serializeNBT()); }
    private static ItemStack cut(ItemStack stack,String key) {
        return ItemMechanicInspector.severItemTrait(stack,KIND_ITEM_SPECIAL,0,key);
    }
    private static void check(boolean ok,String reason) { if (!ok) throw new IllegalStateException(reason); }
    private record Inputs(ItemStack base,ItemStack addition,ItemStack expected) {}

    private record Station(ServerLevel level,FakePlayer player,ContainerLevelAccess access) {
        Inputs find(SmithingRecipe recipe,ItemStack template,ItemStack[] bases,ItemStack[] additions) {
            for (var base:bases) {
                var named=base.copyWithCount(1).setHoverName(Component.literal("Preserved base"));
                for (var addition:additions) {
                    var material=addition.copyWithCount(1);
                    var grid=new SimpleContainer(template.copy(),named.copy(),material.copy());
                    if (!recipe.matches(grid,level)) continue;
                    var expected=recipe.assemble(grid,level.registryAccess());
                    if (!expected.isEmpty() && expected.isItemEnabled(level.enabledFeatures()))
                        return new Inputs(named,material,expected);
                }
            }
            throw new IllegalStateException("No usable named base and addition");
        }

        SmithingMenu open() {
            check(player.getInventory().isEmpty(),"inventory not empty before test");
            var menu=new SmithingMenu(1,player.getInventory(),access);
            check(menu.stillValid(player) && !player.getAbilities().instabuild,"invalid survival menu");
            return menu;
        }

        void insert(SmithingMenu menu,int slot,ItemStack value) {
            check(menu.getSlot(slot).mayPlace(value),"rejected slot "+slot);
            menu.setCarried(value.copy());
            menu.clicked(slot,0,ClickType.PICKUP,player);
            check(menu.getCarried().isEmpty() && ItemStack.matches(value,menu.getSlot(slot).getItem()),
                    "wrong input at slot "+slot);
        }

        ItemStack transfer(Inputs input,ItemStack template,ItemStack host) {
            var donor=template.copy();
            String key=UpgradePart.KEY+id(template);
            check(ItemMechanicInspector.collectItemEntries(donor).stream().anyMatch(row->row.kind()==KIND_ITEM_SPECIAL
                    && !row.severed() && key.equals(row.keyId())),"missing cut option");
            var sheet=reload(cut(donor,key));
            check(UpgradePart.paper(sheet.getTag()) && UpgradePart.cut(donor) && cut(donor,key).isEmpty(),
                    "bad or duplicate donor cut");
            var disabled=open();
            check(!disabled.getSlot(0).mayPlace(donor),"severed template accepted");
            disabled.getSlot(0).set(reload(donor));
            insert(disabled,1,input.base);
            insert(disabled,2,input.addition);
            check(!disabled.getSlot(3).hasItem(),"severed template still works in a prefilled menu");
            var first=new ItemStack(Items.STICK);
            check(ConceptItemGrafting.graftTraitOntoItem(first,sheet),"first graft refused");
            first=reload(first);
            var paper=reload(cut(first,"ungraft:0"));
            check(UpgradePart.paper(paper.getTag()) && !UpgradePart.has(first) && cut(first,"ungraft:0").isEmpty(),
                    "cutback lost or duplicated paper");
            check(ConceptItemGrafting.graftTraitOntoItem(host,paper),"second graft refused");
            var loaded=reload(host);
            check(ItemStack.matches(template,UpgradePart.effective(loaded)),"reload changed template");
            return loaded;
        }

        ItemStack smith(Inputs input,ItemStack template,ItemStack carrier) {
            var menu=open();
            var inv=player.getInventory();
            if (carrier.isEmpty()) insert(menu,0,template);
            else {
                check(menu.getSlot(0).mayPlace(template),"graft rejected by template slot");
                inv.setItem(9,template.copy());
                menu.clicked(menu.findSlot(inv,9).orElseThrow(),0,ClickType.QUICK_MOVE,player);
                check(inv.isEmpty() && ItemStack.matches(menu.getSlot(0).getItem(),template),"quick move failed");
            }
            insert(menu,1,input.base);
            insert(menu,2,input.addition);
            check(ItemStack.matches(menu.getSlot(3).getItem(),input.expected),"wrong preview");
            menu.clicked(3,0,ClickType.PICKUP,player);
            var result=menu.getCarried();
            check(ItemStack.matches(result,input.expected) && result.hasCustomHoverName()
                    && result.getHoverName().equals(input.base.getHoverName()),"wrong taken result or base name");
            for (int slot=0;slot<=3;slot++) check(!menu.getSlot(slot).hasItem(),"unconsumed slot "+slot);
            menu.setCarried(ItemStack.EMPTY);
            menu.clicked(3,0,ClickType.PICKUP,player);
            check(menu.getCarried().isEmpty(),"duplicate output");
            if (!carrier.isEmpty()) {
                int found=inv.findSlotMatchingItem(carrier);
                check(found>=0 && ItemStack.matches(inv.removeItemNoUpdate(found),carrier),"wrong carrier return");
            }
            check(inv.isEmpty(),"duplicate carrier or unexpected remainder");
            return result;
        }

        String describe(SmithingRecipe recipe,Inputs input,ItemStack template,ItemStack result) {
            String detail=recipe.getId()+"="+id(result);
            if (!(recipe instanceof SmithingTrimRecipe)) return detail;
            var registries=level.registryAccess();
            var trim=ArmorTrim.getTrim(registries,result).orElseThrow();
            var material=TrimMaterials.getFromIngredient(registries,input.addition).orElseThrow();
            var pattern=TrimPatterns.getFromTemplate(registries,template).orElseThrow();
            check(trim.hasPatternAndMaterial(pattern,material),"wrong trim");
            return detail+"["+trim.pattern().unwrapKey().orElseThrow().location()+","
                    +trim.material().unwrapKey().orElseThrow().location()+"]";
        }
    }
}
