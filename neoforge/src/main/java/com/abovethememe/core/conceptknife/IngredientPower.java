package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import java.util.LinkedHashSet;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.common.util.RecipeMatcher;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A recipe input is a predicate over stacks. Keep item identity, fuel, nutrition,
 * placement and abilities separate. Only stack-aware ingredient queries see aliases. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class IngredientPower {
    private IngredientPower() {}
    public static final String KEY = "ingredient:";
    static final String CUT = "abovethememe:severed_ingredient";
    private static final String CAPS = "source_item_caps";
    private static final ThreadLocal<Boolean> TESTING = new ThreadLocal<>();
    private static volatile Index index;
    private record Index(RecipeManager manager, Map<Item,Usage> materials) {}

    private static final class Usage {
        final List<Ingredient> tests = new ArrayList<>();
        final Set<CraftingRecipe> crafts = new LinkedHashSet<>();
        String sample;
        boolean accepts(ItemStack stack) {
            for (var test : tests) if (nativeTest(test,stack)) return true;
            return false;
        }
    }

    @SubscribeEvent public static void tags(TagsUpdatedEvent event) { invalidate(); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { invalidate(); }
    public static void invalidate() { index=null; }

    // Discover concrete registered inputs, including expanded item tags. Never
    // execute assembly or call getResultItem while inspecting a stack.
    private static Index build(RecipeManager manager) {
        Map<Item,Usage> entries = new IdentityHashMap<>();
        Set<Ingredient> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        int skipped = 0;
        for (var holder : manager.getRecipes()) {
            var recipe=holder.value();
            try {
                for (var input : recipe.getIngredients()) {
                    if (input==null || input.isEmpty()) continue;
                    boolean first=seen.add(input);
                    try {
                        Set<Item> alternatives = Collections.newSetFromMap(new IdentityHashMap<>());
                        for (ItemStack candidate : input.getItems()) {
                            if (candidate==null || candidate.isEmpty() || !alternatives.add(candidate.getItem())) continue;
                            var use = entries.computeIfAbsent(candidate.getItem(),ignored -> new Usage());
                            if (first) use.tests.add(input);
                            if (recipe instanceof CraftingRecipe craft && standard(craft)) use.crafts.add(craft);
                            String id = holder.id().toString();
                            if (use.sample==null || id.compareTo(use.sample)<0) use.sample=id;
                        }
                    } catch (RuntimeException | LinkageError ignored) { ++skipped; }
                }
            } catch (RuntimeException | LinkageError ignored) { ++skipped; }
        }
        AboveTheMemeMod.LOGGER.info("Ingredient index items={} predicates={} unreadable={}",entries.size(),seen.size(),skipped);
        return new Index(manager,entries);
    }

    private static Usage usage(ItemStack stack) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server==null || !server.isSameThread()) return null;
        var manager = server.getRecipeManager();
        var current = index;
        if (current==null || current.manager()!=manager) index=current=build(manager);
        return current.materials().get(stack.getItem());
    }

    private static boolean standard(CraftingRecipe recipe) {
        return recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe;
    }

    // Resolve collisions such as stone -> stone button vs grafted log -> planks.
    // Leave special recipes and existing matches using a graft untouched. Only
    // try standard candidates actually advertising a material on this grid.
    public static CraftingRecipe preferMaterial(CraftingRecipe vanilla, CraftingInput grid, Level world) {
        if (world.isClientSide || !changed(grid) || (vanilla != null
                && (!standard(vanilla) || RecipeProjection.project(vanilla,grid) != grid))) return vanilla;
        for (int slot=0;slot<grid.size();slot++) {
            var stack=grid.getItem(slot);
            var mark=PlayerMaterials.imprint(stack);
            if (mark==null && !InheritanceEngine.tagged(stack)) continue;
            var rows=ConceptItemGrafting.getGraftedTraitsTag(stack);
            for (int i=mark==null?0:-1;i<Math.min(64,rows.size());i++) {
                var row=i<0 ? mark : rows.getCompound(i);
                if (!row.getString("keyId").startsWith(KEY) || !descriptorMatches(row)) continue;
                var id=ResourceLocation.tryParse(row.getCompound("paperTag").getString(TAG_SOURCE_ITEM_ID));
                if (id==null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)) continue;
                var use=usage(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null)));
                if (use==null) continue;
                for (var recipe : use.crafts) {
                    if (recipe==vanilla || recipe.getIngredients().size()>grid.size()) continue;
                    if (recipe.matches(grid,world) && RecipeProjection.project(recipe,grid)!=grid) return recipe;
                }
            }
        }
        return vanilla;
    }

    static boolean nativeMaterial(ItemStack stack) {
        var use = usage(stack);
        return use!=null && use.accepts(stack);
    }

    static void describe(ItemStack stack,List<OpenTraitSeverScreenPacket.TraitEntry> rows) {
        if (stack.getItem() instanceof JsonTraitPaperItem || UpgradePart.cut(stack)) return;
        var use = usage(stack);
        boolean cut = cut(stack);
        if (!cut && (use==null || !use.accepts(stack))) return;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id==null) return;
        rows.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,KEY+id,
                "[配方材料] "+stack.getHoverName().getString(),
                "切下后原物品失去配方材料身份 · 嫁接后按配方消耗宿主\n"
                + "保留原材料的标签和数据匹配条件"+(use==null ? "" : "\n已登记配方之一 "+use.sample),cut,id.toString()));
    }

    // Only the material identity of this block's own item is transferable.
    // Never pick the block entity or serialize its inventory into a material.
    private static ItemStack blockItem(ServerLevel level, BlockPos pos) {
        var state=level.getBlockState(pos);
        if (state.isAir() || state.hasProperty(BlockStateProperties.BED_PART)
                || state.hasProperty(net.minecraft.world.level.block.CakeBlock.BITES)
                   && state.getValue(net.minecraft.world.level.block.CakeBlock.BITES)>0
                || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || BlockMechanicManager.hasFlag(level,pos,BlockMechanicManager.BLOCK_FLOW_CLONE)
                || !(state.getBlock().asItem() instanceof BlockItem item) || item.getBlock()!=state.getBlock())
            return ItemStack.EMPTY;
        return new ItemStack(item);
    }

    static void describeBlock(ServerLevel level, BlockPos pos, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        var donor=blockItem(level,pos);
        if (donor.isEmpty() || !nativeMaterial(donor)) return;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(donor.getItem());
        if (id==null) return;
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT,
                BlockMechanicManager.BLOCK_MATERIAL,KEY+id,"[配方材料] "+donor.getHoverName().getString(),
                "切走一份方块物品的材料身份，挖回同种方块仍失效。库存和方块交互保留。",
                BlockSkillGrafts.ingredientCut(level,pos),id.toString()));
    }

    static boolean severBlock(ServerLevel level, BlockPos pos, String key, ServerPlayer player) {
        if (player==null || player.isSpectator() || !player.mayBuild() || !level.mayInteract(player,pos)
                || BlockSkillGrafts.ingredientCut(level,pos)) return false;
        var donor=blockItem(level,pos);
        if (donor.isEmpty()) return false;
        var paper=sever(donor,key);
        if (paper.isEmpty()) return false;
        BlockSkillGrafts.markIngredientCut(level,pos);
        if (!PaperCargo.storeCut(player, paper)) Block.popResource(level,pos,paper);
        return true;
    }

    public static boolean cut(ItemStack stack) {
        return stack!=null && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(CUT);
    }

    static ItemStack sever(ItemStack donor,String key) {
        if (donor.getCount()!=1 || cut(donor) || UpgradePart.cut(donor) || donor.getItem() instanceof JsonTraitPaperItem) return ItemStack.EMPTY;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(donor.getItem());
        if (id==null || !key.equals(KEY+id) || !InheritanceEngine.canTransfer(donor)) return ItemStack.EMPTY;
        var use = usage(donor);
        if (use==null) return ItemStack.EMPTY;
        try {
            ItemStack original = donor.copy();
            CompoundTag caps = StackData.serializeNBT(original).getCompound("ForgeCaps");
            if (!ItemPowerActivation.portable(caps)) return ItemStack.EMPTY;
            String name = original.getHoverName().getString();
            // A material may be a per-stack variant (bee species, plant, machine mode).
            // Keep the same bounded, portable component snapshot as other item powers.
            var paper = JsonTraitPaperItem.createItemSpecialPaper(key,name+" · 配方材料",name,id,PowerComponents.snapshot(original));
            var data = StackData.getOrCreateTag(paper);
            if (!caps.isEmpty()) data.put(CAPS,caps.copy());
            var clean = sanitize(data);
            if (clean.isEmpty() || !use.accepts(original) || !use.accepts(proxy(clean))) return ItemStack.EMPTY;
            StackData.setTag(paper, clean);
            StackData.getOrCreateTag(donor).putBoolean(CUT,true);
            return paper;
        } catch (RuntimeException | LinkageError error) {
            AboveTheMemeMod.LOGGER.warn("Cannot transfer ingredient {}",id,error);
            return ItemStack.EMPTY;
        }
    }

    public static boolean paper(CompoundTag tag) {
        return tag!=null && KIND_ITEM_SPECIAL.equals(tag.getString(TAG_PAPER_KIND))
                && tag.getString(TAG_KEY_ID).startsWith(KEY);
    }

    /** Canonical data only. A missing source mod leaves its paper recoverable. */
    static CompoundTag sanitize(CompoundTag tag) {
        var out = new CompoundTag();
        if (!paper(tag) || ItemPowerActivation.spent(tag)) return out;
        String id = tag.getString(TAG_SOURCE_ITEM_ID);
        if (id.length()>160 || id.indexOf(':')<=0 || !tag.getString(TAG_KEY_ID).equals(KEY+id)) return out;
        var key = ResourceLocation.tryParse(id);
        if (key==null || "minecraft:air".equals(id)
                || net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null) instanceof JsonTraitPaperItem) return out;
        for (String field : new String[]{TAG_SOURCE_ITEM_NBT,CAPS}) {
            if (!tag.contains(field)) continue;
            if (!tag.contains(field,Tag.TAG_COMPOUND) || !ItemPowerActivation.portable(tag.getCompound(field)))
                return new CompoundTag();
            out.put(field, MaterialState.identity(tag.getCompound(field)));
        }
        out.putString(TAG_PAPER_KIND,KIND_ITEM_SPECIAL);
        out.putString(TAG_KEY_ID,KEY+id);
        out.putString(TAG_SOURCE_ITEM_ID,id);
        for (var field : new String[]{TAG_SOURCE_NAME,TAG_DISPLAY_LABEL}) {
            String name = tag.getString(field);
            if (!name.isEmpty()) out.putString(field,name.substring(0,Math.min(128,name.length())));
        }
        ItemReturn.copySpecialOrigin(tag,out);
        return out;
    }

    static boolean descriptorMatches(CompoundTag row) {
        String key = row.getString("keyId");
        var data = row.getCompound("paperTag");
        if (!key.startsWith(KEY) && !paper(data)) return true;
        return KIND_ITEM_SPECIAL.equals(row.getString("graftKind")) && key.equals(data.getString(TAG_KEY_ID))
                && !sanitize(data).isEmpty();
    }

    static boolean canAttach(ItemStack host, CompoundTag tag) {
        if (sanitize(tag).isEmpty()) return false;
        var rows = ConceptItemGrafting.getGraftedTraitsTag(host);
        String key = tag.getString(TAG_KEY_ID);
        if (rows.size()>=64) return false;
        for (int i=0;i<rows.size();i++) if (key.equals(rows.getCompound(i).getString("keyId"))) return false;
        return true;
    }

    static boolean available(CompoundTag data) {
        try {
            var sample=proxy(data);
            return !sample.isEmpty() && nativeMaterial(sample);
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }

    private static ItemStack proxy(CompoundTag data) {
        var id = ResourceLocation.tryParse(data.getString(TAG_SOURCE_ITEM_ID));
        if (id==null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id) || net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null)==Items.AIR) return ItemStack.EMPTY;
        // Older imprints can carry a charged component. Recheck them on lookup too.
        var clean = sanitize(data);
        return clean.isEmpty() ? ItemStack.EMPTY
                : PlayerUniversalTraitHandler.createProxyFromEntry(InheritanceEngine.sourceEntry(clean,false));
    }

    /** Index based recipe managers need the source stack, not just a successful Ingredient.test. */
    static ItemStack primaryMaterial(ItemStack host) {
        var mark = PlayerMaterials.imprint(host);
        if (mark == null && !InheritanceEngine.tagged(host)) return ItemStack.EMPTY;
        var rows = ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i = mark == null ? 0 : -1; i < Math.min(64, rows.size()); i++) {
            var row = i < 0 ? mark : rows.getCompound(i);
            if (!row.getString("keyId").startsWith(KEY) || !descriptorMatches(row)) continue;
            try {
                ItemStack sample = proxy(row.getCompound("paperTag"));
                if (!sample.isEmpty()) return sample;
            } catch (RuntimeException | LinkageError unavailable) {
                // A world may outlive the mod that provided this material.
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean altered(ItemStack stack) {
        if (stack==null || stack.isEmpty() || !StackData.hasTag(stack)) return false;
        // A spent template must not generate two fresh templates at a crafting table.
        if (cut(stack) || UpgradePart.cut(stack) || PlayerMaterials.imprint(stack)!=null) return true;
        if (!InheritanceEngine.tagged(stack)) return false;
        var list = ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i=0;i<Math.min(64,list.size());i++)
            if (list.getCompound(i).getString("keyId").startsWith(KEY)) return true;
        return false;
    }

    public static boolean intercept(ItemStack stack) {
        return altered(stack) && TESTING.get()==null;
    }

    private static boolean nativeTest(Ingredient test,ItemStack stack) {
        if (stack.isEmpty()) return false;
        boolean outer = TESTING.get()==null;
        if (outer) TESTING.set(Boolean.TRUE);
        try { return test.test(stack); }
        catch (RuntimeException | LinkageError unavailable) { return false; }
        finally { if (outer) TESTING.remove(); }
    }

    // Evaluate composite predicates on ONE candidate at a time. Two aliases must
    // not satisfy different arms of an intersection or defeat an exclusion.
    public static ItemStack matching(Ingredient test,ItemStack host) {
        if (host==null || host.isEmpty() || test==null || test.isEmpty()) return ItemStack.EMPTY;
        if (!cut(host) && !UpgradePart.cut(host) && nativeTest(test,host)) return host;
        var mark=PlayerMaterials.imprint(host);
        if (mark==null && !InheritanceEngine.tagged(host)) return ItemStack.EMPTY;
        var rows = ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=mark==null?0:-1; i<Math.min(64,rows.size()); ++i) {
            var row = i<0 ? mark : rows.getCompound(i);
            if (!row.getString("keyId").startsWith(KEY)) continue;
            // Vanilla predicates are pure registry membership. Avoid constructing
            // a modded stack for every unrelated input while scanning recipes.
            if (test.getClass()==Ingredient.class) {
                String id=row.getCompound("paperTag").getString(TAG_SOURCE_ITEM_ID);
                var key=ResourceLocation.tryParse(id);
                if (key==null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(key)) continue;
                var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null);
                boolean listed=false;
                for (var value : test.getItems()) if (value.is(item)) { listed=true; break; }
                if (!listed) continue;
            }
            if (!descriptorMatches(row)) continue;
            try {
                var alias = proxy(row.getCompound("paperTag"));
                if (nativeTest(test,alias)) return alias;
            } catch (RuntimeException | LinkageError unavailable) {
                // Other independently attached materials may still be usable.
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean changed(CraftingInput grid) {
        for (int i=0; i<grid.size(); i++) if (altered(grid.getItem(i)) || FluidBody.occupied(grid.getItem(i))) return true;
        return false;
    }

    public static boolean shapeless(CraftingInput grid,List<Ingredient> ingredients) {
        var inputs = new ArrayList<ItemStack>();
        for (int i=0; i<grid.size(); i++) if (!grid.getItem(i).isEmpty()) inputs.add(grid.getItem(i));
        return inputs.size()==ingredients.size() && RecipeMatcher.findMatches(inputs,ingredients)!=null;
    }
}
