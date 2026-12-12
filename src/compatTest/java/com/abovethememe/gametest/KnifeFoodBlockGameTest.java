package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.FoodBlockEffects;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeFoodBlockGameTest {
    private static ServerPlayer player(GameTestHelper h, BlockPos pos) {
        var actor = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "FoodBlockQA"));
        actor.getAbilities().instabuild = false;
        actor.getAbilities().mayBuild = true;
        actor.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.5, 0, 0);
        actor.getFoodData().setFoodLevel(4);
        return actor;
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
    }

    private static ItemStack poison() {
        return JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:poison"),
                new MobEffectInstance(MobEffects.POISON, 97, 1, true, false, false), "food");
    }

    private static ItemStack healing() {
        return JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:instant_health"), 0, 1, "food");
    }

    private static void attach(GameTestHelper h, ServerPlayer actor, BlockPos pos, ItemStack paper) {
        actor.setShiftKeyDown(true);
        actor.setItemInHand(InteractionHand.MAIN_HAND, paper);
        h.assertTrue(paper.useOn(new UseOnContext(actor, InteractionHand.MAIN_HAND, hit(pos))).consumesAction()
                        && paper.isEmpty() && hasGraftFlag(h.getLevel(), pos, GRAFT_ABILITY), "Cannot attach to " + pos);
        actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        actor.setShiftKeyDown(false);
    }

    private static InteractionResult use(GameTestHelper h, ServerPlayer player, BlockPos pos) {
        return h.getLevel().getBlockState(pos).use(h.getLevel(), player, InteractionHand.MAIN_HAND, hit(pos));
    }

    private static void assertDoses(GameTestHelper h, ServerPlayer eater) {
        var dose = eater.getEffect(MobEffects.POISON);
        h.assertTrue(dose != null && dose.getDuration() == 97 && dose.getAmplifier() == 1 && dose.isAmbient()
                && !dose.isVisible() && !dose.showIcon(), "Lost poison strength, duration or presentation");
        h.assertTrue(eater.getHealth() == 9 && !eater.hasEffect(MobEffects.HEAL),
                "Instant healing must run exactly once per bite, health=" + eater.getHealth());
    }

    @GameTest(template = "arena", batch = "knife_food_slices", timeoutTicks = 80)
    public static void onlyRealBitesFeedAllSevenDoses(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4, 3, 4));
        var owner = player(h, pos);
        var eater = player(h, pos);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.CAKE.defaultBlockState());
        attach(h, owner, pos, poison());
        attach(h, owner, pos, healing());
        eater.getFoodData().setFoodLevel(20);
        eater.setHealth(5);
        eater.moveTo(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        eater.tickCount = Math.floorMod(-eater.getId(), 4);
        BlockSkillGrafts.contact(new LivingEvent.LivingTickEvent(eater));
        eater.setShiftKeyDown(true);
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(eater, InteractionHand.MAIN_HAND, pos, hit(pos)));
        eater.setShiftKeyDown(false);
        h.assertTrue(!use(h, eater, pos).consumesAction() && eater.getHealth() == 5 && !eater.hasEffect(MobEffects.POISON)
                && level.getBlockState(pos).getValue(CakeBlock.BITES) == 0, "Contact, sneak activation or a full stomach triggered the food");
        eater.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.5);
        eater.getFoodData().setFoodLevel(4);
        for (int i = 1; i <= 7; ++i) {
            eater.removeEffect(MobEffects.POISON);
            eater.setHealth(5);
            h.assertTrue(use(h, eater, pos).consumesAction() && eater.getFoodData().getFoodLevel() == 4 + 2 * i,
                    "Original cake serving lost at bite " + i);
            assertDoses(h, eater);
            if (i < 7) h.assertTrue(level.getBlockState(pos).getValue(CakeBlock.BITES) == i, "Skipped slice");
        }
        h.assertTrue(level.isEmptyBlock(pos) && !hasGraftFlag(level, pos, GRAFT_ABILITY)
                && !owner.hasEffect(MobEffects.POISON), "Last slice left a recoverable paper or affected the author");
        AboveTheMemeMod.LOGGER.info("FOOD_CAKE bites=7 doses=2 healOnce=true last=true full=false contact=false");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_candle", timeoutTicks = 80)
    public static void placedCakeKeepsItsPapersThroughCandleAndRecovery(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4, 3, 4));
        var actor = player(h, pos);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.removeBlock(pos, false);
        var cake = new ItemStack(Items.CAKE);
        h.assertTrue(FoodBlockEffects.isFood(cake) && ConceptItemGrafting.graftTraitOntoItem(cake, poison()), "Cake item rejected poison");
        actor.setItemInHand(InteractionHand.MAIN_HAND, cake);
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(actor, InteractionHand.MAIN_HAND, pos.below(), hit(pos.below())));
        h.assertTrue(cake.useOn(new UseOnContext(actor, InteractionHand.MAIN_HAND, hit(pos.below()))).consumesAction()
                && cake.isEmpty() && hasGraftFlag(level, pos, GRAFT_ABILITY), "Cake placement lost its paper");
        actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RED_CANDLE));
        h.assertTrue(use(h, actor, pos).consumesAction() && level.getBlockState(pos).is(Blocks.RED_CANDLE_CAKE)
                && actor.getFoodData().getFoodLevel() == 4 && !actor.hasEffect(MobEffects.POISON), "Decorating delivered a dose");
        attach(h, actor, pos, healing());
        actor.setHealth(5);
        h.assertTrue(use(h, actor, pos).consumesAction() && level.getBlockState(pos).is(Blocks.CAKE)
                && level.getBlockState(pos).getValue(CakeBlock.BITES) == 1, "Candle cake did not yield its first slice");
        assertDoses(h, actor);
        var entries = collectBlockEntries(level, pos).stream().filter(e -> e.traitBit() == BLOCK_RECOVER_ABILITY).toList();
        h.assertTrue(entries.size() == 2, "Paper set changed when the candle fell");
        for (var e : entries) {
            h.assertTrue(severBlockTrait(level, pos, e.traitBit(), e.keyId(), actor)
                    && !severBlockTrait(level, pos, e.traitBit(), e.keyId(), actor), "A stale paper key worked twice");
        }
        int recovered = 0;
        for (var item : actor.getInventory().items) if (item.getItem() instanceof JsonTraitPaperItem) recovered += item.getCount();
        actor.removeEffect(MobEffects.POISON);
        actor.setHealth(5);
        h.assertTrue(recovered == 2 && !hasGraftFlag(level, pos, GRAFT_ABILITY)
                && use(h, actor, pos).consumesAction() && !actor.hasEffect(MobEffects.POISON) && actor.getHealth() == 5,
                "A recovered dose remained active or was copied");
        AboveTheMemeMod.LOGGER.info("FOOD_CANDLE placed=true decorate=true firstBite=true recovered=2 staleRejected=true");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_mods", timeoutTicks = 80)
    public static void moddedFoodRequiresActualNutrition(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4, 3, 4));
        var actor = player(h, pos);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        h.assertTrue(!FoodBlockEffects.isFood(Blocks.CHEST.defaultBlockState())
                && !FoodBlockEffects.isFood(Blocks.COMPOSTER.defaultBlockState()), "Non-food interactions must keep normal triggers");
        for (String id : new String[]{"avaritia:endless_cake", "spore:cooked_torso", "spore:heart_pie"}) {
            var block = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse(id));
            h.assertTrue(block != null && FoodBlockEffects.isFood(block.defaultBlockState()), "Missing food recognition " + id);
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            attach(h, actor, pos, poison());
            boolean eats = !"spore:heart_pie".equals(id);
            for (int bite = 0; bite < 2; ++bite) {
                actor.removeAllEffects();
                actor.getFoodData().setFoodLevel(3);
                var before = level.getBlockState(pos);
                h.assertTrue(use(h, actor, pos).consumesAction()
                        && (actor.getFoodData().getFoodLevel() > 3) == eats && actor.hasEffect(MobEffects.POISON) == eats,
                        "A real bite or a detached slice was misclassified for " + id);
                h.assertTrue((level.getBlockState(pos) == before) == "avaritia:endless_cake".equals(id),
                        "Native serving state changed unexpectedly " + id);
            }
            level.removeBlock(pos, false);
        }
        AboveTheMemeMod.LOGGER.info("FOOD_BLOCK_MODS avaritia=endless_cake spore=cooked_torso sliceOnly=heart_pie dosesPerFood=2");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_food_power", timeoutTicks = 80)
    public static void poweredCakeDoesNotPoisonBystanders(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var pos = h.absolutePos(new BlockPos(4, 3, 4));
            var owner = player(h, pos);
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.CAKE.defaultBlockState());
            level.setBlockAndUpdate(pos.south(2).below(), Blocks.STONE.defaultBlockState());
            var nearby = h.spawnWithNoFreeWill(EntityType.COW, 4, 3, 6);
            attach(h, owner, pos, poison());
            level.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(4, () -> {
                h.assertTrue(level.hasNeighborSignal(pos) && !nearby.hasEffect(MobEffects.POISON)
                        && !owner.hasEffect(MobEffects.POISON), "Redstone cast an edible dose");
                h.assertTrue(use(h, owner, pos).consumesAction() && owner.hasEffect(MobEffects.POISON),
                        "Powered food lost its original dose");
                level.removeBlock(pos, false);
                nearby.discard();
                h.succeed();
            });
        });
    }
}
