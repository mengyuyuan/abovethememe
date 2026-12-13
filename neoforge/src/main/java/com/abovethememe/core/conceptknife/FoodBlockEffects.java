package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import java.util.List;
import java.util.function.Supplier;

/** Runs the original food block first. Only a successful serving that actually fed
 * this player can deliver its attached effects, even for blocks with no bite counter. */
public final class FoodBlockEffects {
    private FoodBlockEffects() {}

    private static final List<String> COUNTERS = List.of("bites", "servings", "slices", "portions");
    private static final ThreadLocal<Bite> ACTIVE = new ThreadLocal<>();

    private static final class Bite {
        final FoodData food;
        boolean ate;

        Bite(Player player) {
            food = player.getFoodData();
        }
    }

    public static boolean isFood(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && isFood(item.getBlock().defaultBlockState());
    }

    public static boolean isFood(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CakeBlock || block instanceof CandleCakeBlock) return true;
        for (String name : COUNTERS) {
            if (block.getStateDefinition().getProperty(name) instanceof IntegerProperty) return true;
        }
        return FoodBlockProbe.feedsOnUse(block);
    }

    /** Vanilla swaps the block ID both on decorating and on eating the first slice. */
    public static boolean sameCake(String originalBlockId, BlockState next) {
        if (!next.is(Blocks.CAKE) && !(next.getBlock() instanceof CandleCakeBlock)) return false;
        ResourceLocation key = ResourceLocation.tryParse(originalBlockId);
        ResourceLocation nextKey = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(next.getBlock());
        if (key == null || nextKey == null || !"minecraft".equals(key.getNamespace())
                || !"minecraft".equals(nextKey.getNamespace())) return false;
        Block original = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(key).orElse(null);
        return original == Blocks.CAKE || original instanceof CandleCakeBlock;
    }

    public static void fed(FoodData food, int nutrition) {
        Bite bite = ACTIVE.get();
        if (bite != null && bite.food == food && nutrition > 0) bite.ate = true;
    }

    public static InteractionResult use(BlockState state, Level world, BlockPos pos, Player eater,
                                        Supplier<InteractionResult> original) {
        if (!(world instanceof ServerLevel level) || eater.level() != level || eater.isSpectator()
                || !eater.isAlive() || !BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_ABILITY)
                || !isFood(state) || level.getBlockState(pos) != state) return original.get();
        // Removing the very last slice also removes its graft record during the native
        // call. Keep only the current doses, never a second recoverable copy of a paper.
        List<CompoundTag> effects = BlockSkillGrafts.foodEffects(level, pos);
        if (effects.isEmpty()) return original.get();
        Bite previous = ACTIVE.get();
        if (previous != null && previous.food == eater.getFoodData()) return original.get();
        Bite bite = new Bite(eater);
        ACTIVE.set(bite);
        try {
            InteractionResult result = original.get();
            if (bite.ate && result.consumesAction() && eater.level() == level) apply(eater, effects);
            return result;
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    /** For a non-food block whose successful bite is provided by the edible graft. */
    public static void applyBite(ServerLevel level, BlockPos pos, Player eater) {
        if (eater.level() == level && !eater.isSpectator()
                && BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_ABILITY)) {
            apply(eater, BlockSkillGrafts.foodEffects(level, pos));
        }
    }

    private static void apply(Player eater, List<CompoundTag> effects) {
        for (CompoundTag effect : effects) {
            if (!eater.isAlive()) break;
            FoodEffectTransfer.applyEaten(eater, eater, effect);
        }
    }
}
