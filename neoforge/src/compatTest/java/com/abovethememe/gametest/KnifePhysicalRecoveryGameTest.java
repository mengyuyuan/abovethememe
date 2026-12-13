package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePhysicalRecoveryGameTest {
    private static ServerPlayer player(ServerLevel level, BlockPos pos) {
        var actor = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "PhysicalQA"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5, 0, 0);
        actor.getFoodData().setFoodLevel(3);
        return actor;
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
    }

    private static void paste(GameTestHelper h, ServerPlayer actor, BlockPos pos, ItemStack sheet) {
        actor.setShiftKeyDown(true);
        actor.setItemInHand(MAIN_HAND, sheet);
        h.assertTrue(sheet.getItem().useOn(new UseOnContext(actor, MAIN_HAND, hit(pos))).consumesAction()
                        && sheet.isEmpty(), "Could not install " + sheet + " at " + pos);
        actor.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        actor.setShiftKeyDown(false);
    }

    private static List<TraitEntry> physical(ServerLevel level, BlockPos pos) {
        return collectBlockEntries(level, pos).stream().filter(e -> e.traitBit() == BLOCK_RECOVER_ABILITY
                && e.keyId().startsWith("physical:") && !e.severed()).toList();
    }

    private static TraitEntry find(GameTestHelper h, BlockPos pos, String label) {
        var entries = physical(h.getLevel(), pos);
        var matching = entries.stream().filter(e -> e.title().contains(label)).toList();
        h.assertTrue(matching.size() == 1, "Expected one " + label + " in " + entries);
        return matching.get(0);
    }

    private static ItemStack recover(GameTestHelper h, ServerPlayer actor, BlockPos pos, TraitEntry entry) {
        var level = h.getLevel();
        h.assertTrue(actor.getInventory().isEmpty() && severBlockTrait(level, pos, entry.traitBit(), entry.keyId(), actor),
                "Panel entry could not be recovered " + entry);
        h.assertTrue(!severBlockTrait(level, pos, entry.traitBit(), entry.keyId(), actor)
                        && collectBlockEntries(level, pos).stream().noneMatch(e -> e.keyId().equals(entry.keyId())),
                "Stale panel entry survived removal " + entry);
        var paper = actor.getInventory().removeItemNoUpdate(0);
        h.assertTrue(paper.getItem() instanceof JsonTraitPaperItem && paper.getCount() == 1 && actor.getInventory().isEmpty(),
                "Expected one paper for " + entry);
        return StackData.load(StackData.save(paper, new CompoundTag()));
    }

    private static void bite(GameTestHelper h, ServerPlayer actor, BlockPos pos, ListTag recipe) {
        actor.removeAllEffects();
        actor.getFoodData().setSaturation(0);
        int before = actor.getFoodData().getFoodLevel();
        var event = new PlayerInteractEvent.RightClickBlock(actor, MAIN_HAND, pos, hit(pos));
        Port.post(NeoForge.EVENT_BUS, event);
        h.assertTrue(event.isCanceled() && actor.getFoodData().getFoodLevel() == before + 1
                        && Math.abs(actor.getFoodData().getSaturationLevel() - .2f) < .0001f,
                "Bite did not consume exactly one serving of pufferfish");
        for (int i = 0; i < recipe.size(); i++) {
            var expected = MobEffectInstance.load(recipe.getCompound(i));
            var actual = actor.getEffect(expected.getEffect());
            h.assertTrue(actual != null && actual.getDuration() == expected.getDuration()
                            && actual.getAmplifier() == expected.getAmplifier(),
                    "Lost pufferfish ingredient " + expected + ", got " + actual);
        }
    }

    @GameTest(template="arena", batch="knife_physical_recovery", timeoutTicks=80)
    public static void recoverIndividualPropertiesOfAnOccupiedMachine(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 4, 5));
        var donor = host.west(3);
        var target = host.east(2);
        var actor = player(level, host);
        for (var pos : List.of(host, target)) level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(host, Blocks.CRAFTING_TABLE.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(donor, Blocks.FURNACE.defaultBlockState());
        ((FurnaceBlockEntity)level.getBlockEntity(donor)).setItem(0, new ItemStack(Items.RAW_IRON, 3));
        h.assertTrue(severBlockTrait(level, donor, BLOCK_UI, "ui_graft", actor), "No furnace to mount");
        paste(h, actor, host, actor.getInventory().removeItemNoUpdate(0));
        var furnace = (FurnaceBlockEntity)BlockUiGraftManager.getVirtualBlockEntity(level, host);
        var mountId = BlockUiGraftManager.getServerGraft(level, host).mountId;

        var light = createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_LIGHT, "", "Light");
        StackData.getOrCreateTag(light).putInt(TAG_BLOCK_LIGHT, 12);
        paste(h, actor, host, light);
        paste(h, actor, host, createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "gravity:anvil", "Anvil"));
        var meal = ItemMechanicInspector.severItemTrait(new ItemStack(Items.PUFFERFISH),
                OpenTraitSeverScreenPacket.KIND_ITEM_FOOD, 1, "food");
        var recipe = StackData.getTag(meal).getList(TAG_ITEM_FOOD_EFFECTS, Tag.TAG_COMPOUND).copy();
        h.assertTrue(recipe.size() == 3 && StackData.getTag(meal).getFloat(TAG_ITEM_FOOD_SAT) == .1f,
                "Pufferfish did not supply its three effects and native saturation");
        paste(h, actor, host, meal);
        var fullMeal = find(h, host, "可食用");
        bite(h, actor, host, recipe);
        bite(h, actor, host, recipe);
        h.assertTrue(!severBlockTrait(level, host, fullMeal.traitBit(), fullMeal.keyId(), actor)
                        && actor.getInventory().isEmpty() && find(h, host, "可食用").title().contains("4/6"),
                "A pre-bite selection reclaimed the original meal or the panel shows stale servings");
        var remaining = getBlockEdibleData(level, host).copy();
        h.assertTrue(remaining.getInt("bitesLeft") == 4 && remaining.getInt("maxBites") == 6
                        && physical(level, host).size() == 3, "Wrong physical entries or serving count");

        var brightness = find(h, host, "光照");
        h.assertTrue(brightness.title().contains("12"), "Panel lost actual light intensity");
        var returnedLight = recover(h, actor, host, brightness);
        h.assertTrue(StackData.getTag(returnedLight).getInt(TAG_BLOCK_LIGHT) == 12 && getGraftedLightByPackedPos(level, host.asLong()) == 0
                        && remaining.equals(getBlockEdibleData(level, host)) && "anvil".equals(getBlockGravityKind(level, host)),
                "Removing light mutated a neighboring property");
        paste(h, actor, target, returnedLight);
        h.assertTrue(getGraftedLightByPackedPos(level, target.asLong()) == 12, "Returned light defaulted on the new host");

        var food = recover(h, actor, host, find(h, host, "可食用"));
        h.assertTrue(!hasGraftFlag(level, host, GRAFT_EDIBLE) && getBlockEdibleData(level, host) == null
                        && !consumeGraftedEdibleBite(level, actor, host) && hasGraftFlag(level, host, GRAFT_GRAVITY)
                        && recipe.equals(StackData.getTag(food).getList(TAG_ITEM_FOOD_EFFECTS, Tag.TAG_COMPOUND)),
                "Food leaked into the old host or lost an ingredient");
        paste(h, actor, target, food);
        h.assertTrue(remaining.equals(getBlockEdibleData(level, target)), "Food data changed during recovery");
        bite(h, actor, target, recipe);
        h.assertTrue(getBlockEdibleData(level, target).getInt("bitesLeft") == 3
                        && getGraftedLightByPackedPos(level, target.asLong()) == 12, "Food refilled or displaced light");

        var gravity = recover(h, actor, host, find(h, host, "重力"));
        h.assertTrue(!hasGraftFlag(level, host, GRAFT_GRAVITY) && getBlockGravityKind(level, host).isEmpty()
                        && physical(level, host).isEmpty() && "gravity:anvil".equals(StackData.getTag(gravity).getString(TAG_KEY_ID)),
                "Anvil gravity was lost or remained active");
        paste(h, actor, target, gravity);
        h.assertTrue("anvil".equals(getBlockGravityKind(level, target)) && physical(level, target).size() == 3
                        && BlockUiGraftManager.getVirtualBlockEntity(level, host) == furnace
                        && BlockUiGraftManager.getServerGraft(level, host).mountId.equals(mountId)
                        && furnace.getItem(0).is(Items.RAW_IRON) && furnace.getItem(0).getCount() == 3,
                "Physical recovery replaced the mounted machine or changed its contents");

        var mounted = collectBlockEntries(level, host).stream().filter(e -> e.keyId().equals("machine:" + mountId))
                .findFirst().orElseThrow();
        var machinePaper = recover(h, actor, host, mounted);
        level.setBlockAndUpdate(host, Blocks.SAND.defaultBlockState());
        paste(h, actor, host, machinePaper);
        h.assertTrue(!"chest".equals(detectBlockSpecialKind(level, host, level.getBlockState(host)))
                        && collectBlockEntries(level, host).stream().noneMatch(e -> e.keyId().equals("chest"))
                        && ((FurnaceBlockEntity)BlockUiGraftManager.getVirtualBlockEntity(level, host)).getItem(0).getCount() == 3,
                "Mounted furnace misidentified as a second portable chest on sand");
        BlockUiGraftManager.clearGraft(level, host);
        for (var pos : List.of(host, target, donor)) {
            clearBlockMask(level, pos);
            level.removeBlock(pos, false);
        }
        actor.removeAllEffects();
        AboveTheMemeMod.LOGGER.info("PHYSICAL_RECOVERY_PASS light=12 gravity=anvil food=6/4/3 effects=3 furnace=3");
        h.succeed();
    }

    @GameTest(template="arena", batch="knife_physical_recovery", timeoutTicks=80)
    public static void flowLightAndPhasingReturnOnlyWithTheirSource(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var target = host.east(2);
        var actor = player(level, host);
        for (boolean lava : new boolean[]{true, false}) {
            String key = lava ? "fluid_flow_lava" : "fluid_flow_fire";
            int light = lava ? 12 : 14;
            int flow = lava ? GRAFT_FLOW_LAVA : GRAFT_FLOW_FIRE;
            level.setBlockAndUpdate(host, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(target, Blocks.OAK_PLANKS.defaultBlockState());
            paste(h, actor, host, createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, key, "Flow"));
            var entries = physical(level, host);
            h.assertTrue(entries.size() == 1 && hasGraftFlag(level, host, flow)
                            && getGraftedLightByPackedPos(level, host.asLong()) == light,
                    "Bundled light or phasing separately recoverable " + entries);
            var paper = recover(h, actor, host, entries.get(0));
            h.assertTrue(key.equals(StackData.getTag(paper).getString(TAG_KEY_ID)) && physical(level, host).isEmpty()
                            && !hasGraftFlag(level, host, GRAFT_LIGHT | flow | GRAFT_NO_COLLISION)
                            && getGraftedLightByPackedPos(level, host.asLong()) == 0
                            && !level.getBlockState(host).getCollisionShape(level, host).isEmpty(),
                    "Flow left a second trait or collision override");
            paste(h, actor, target, paper);
            h.assertTrue(physical(level, target).size() == 1 && hasGraftFlag(level, target, flow)
                            && getGraftedLightByPackedPos(level, target.asLong()) == light
                            && level.getBlockState(target).getCollisionShape(level, target).isEmpty() == lava,
                    "Reinstalled flow lost its bundled behavior " + key);
            clearBlockMask(level, target);
            level.removeBlock(host, false);
            level.removeBlock(target, false);
        }
        h.succeed();
    }

    @GameTest(template="arena", batch="knife_physical_recovery", timeoutTicks=80)
    public static void lowAndZeroSaturationSurviveBlockAndItemRoundTrip(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 4, 5));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        for (float saturation : new float[]{.1f, 0f}) {
            var actor = player(level, pos);
            var honey = new ItemStack(Items.HONEY_BOTTLE);
            var original = honey.getFoodProperties(actor);
            h.assertTrue(original != null && original.nutrition() == 6 && com.abovethememe.port.Port.saturationModifier(original) == .1f,
                    "Unexpected native honey food properties");
            // Vanilla honey has a low, nonzero modifier. The separate zero case is a custom recipe.
            var sheet = saturation > 0
                    ? ItemMechanicInspector.severItemTrait(honey, OpenTraitSeverScreenPacket.KIND_ITEM_FOOD, 6, "food")
                    : createItemFoodPaper(6, 0, new ListTag(), "Zero saturation");
            h.assertTrue(StackData.getTag(sheet).getFloat(TAG_ITEM_FOOD_SAT) == saturation, "Sheet rounded up saturation");
            paste(h, actor, pos, sheet);
            h.assertTrue(getBlockEdibleData(level, pos).getFloat("saturation") == saturation, "Block rounded up saturation");
            actor.getFoodData().setSaturation(0);
            Port.post(NeoForge.EVENT_BUS, new PlayerInteractEvent.RightClickBlock(actor, MAIN_HAND, pos, hit(pos)));
            h.assertTrue(actor.getFoodData().getFoodLevel() == 9
                            && Math.abs(actor.getFoodData().getSaturationLevel() - 12 * saturation) < .0001f,
                    "Wrong block serving at modifier " + saturation);
            var returned = recover(h, actor, pos, find(h, pos, "可食用"));
            h.assertTrue(StackData.getTag(returned).getFloat(TAG_ITEM_FOOD_SAT) == saturation
                            && StackData.getTag(returned).getInt("edibleBitesLeft") == 5, "Wrong recovered serving");
            var apple = new ItemStack(Items.APPLE);
            h.assertTrue(!ItemMechanicInspector.severItemTrait(apple, OpenTraitSeverScreenPacket.KIND_ITEM_FOOD, 4, "food").isEmpty()
                            && ConceptItemGrafting.graftTraitOntoItem(apple, returned), "Could not replace native apple nutrition");
            actor.getFoodData().setSaturation(0);
            actor.setItemInHand(MAIN_HAND, apple);
            apple.finishUsingItem(level, actor);
            h.assertTrue(actor.getFoodData().getFoodLevel() == 15
                            && Math.abs(actor.getFoodData().getSaturationLevel() - 12 * saturation) < .0001f,
                    "Eating a re-grafted apple rounded up modifier " + saturation + ", got "
                            + actor.getFoodData().getSaturationLevel());
        }
        clearBlockMask(level, pos);
        level.removeBlock(pos, false);
        AboveTheMemeMod.LOGGER.info("PHYSICAL_SATURATION_PASS honey=0.1 custom=0.0 block=true apple=true");
        h.succeed();
    }
}
