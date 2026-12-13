package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeFallingTransferGameTest {
    private record Site(GameTestHelper h, ServerLevel level, ServerPlayer player, Block host, BlockPos origin, BlockPos landing) {
        List<ItemEntity> drops() {
            return level.getEntitiesOfClass(ItemEntity.class, new AABB(landing).expandTowards(0, 4, 0).inflate(2),
                    e -> !e.isRemoved());
        }

        void paste(BlockPos pos, ItemStack paper) {
            player.setShiftKeyDown(true);
            player.setItemInHand(MAIN_HAND, paper);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            h.assertTrue(paper.getItem().useOn(new UseOnContext(player, MAIN_HAND, hit)).consumesAction()
                    && paper.isEmpty(), "Unable to install " + paper + " at " + pos);
            player.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            player.setShiftKeyDown(false);
        }

        void detached(BlockPos pos) {
            h.assertTrue(getGraftMask(level, pos) == 0 && getMask(level, pos) == 0
                            && getBlockEdibleData(level, pos) == null && getBlockGravityKind(level, pos).isEmpty()
                            && BlockUiGraftManager.getServerGraft(level, pos) == null
                            && BlockUiGraftManager.getVirtualBlockEntity(level, pos) == null,
                    "Left machine, light, gravity, food, effect or severed mask at " + pos);
        }

        FurnaceBlockEntity intact(BlockPos pos, int bites) {
            var mount = BlockUiGraftManager.getServerGraft(level, pos);
            h.assertTrue(level.getBlockState(pos).is(host) && mount != null && mount.returnable
                            && mount.machineData.getBoolean(BlockUiGraftManager.MUTED)
                            && BlockUiGraftManager.getVirtualBlockEntity(level, pos) instanceof FurnaceBlockEntity,
                    "Machine, returnability or detached flame lost at " + pos);
            var furnace = (FurnaceBlockEntity)BlockUiGraftManager.getVirtualBlockEntity(level, pos);
            var data = furnace.saveWithId(com.abovethememe.port.Port.registries());
            h.assertTrue(!furnace.isRemoved() && pos.equals(furnace.getBlockPos())
                            && furnace.getBlockState().getValue(BlockStateProperties.LIT)
                            && furnace.getItem(0).is(Items.RAW_IRON) && furnace.getItem(0).getCount() == 1
                            && furnace.getItem(2).is(Items.IRON_INGOT) && furnace.getItem(2).getCount() == 2
                            && data.getShort("BurnTime") == 27 && data.getShort("CookTime") == 197
                            && data.getShort("CookTimeTotal") == 200, "Live inventory or progress lost at " + pos + " " + data);
            var food = getBlockEdibleData(level, pos);
            h.assertTrue(food != null && food.getInt("nutrition") == 4 && food.getInt("bitesLeft") == bites
                            && food.getInt("maxBites") == 6 && food.getFloat("saturation") == .4f
                            && hasGraftFlag(level, pos, GRAFT_EDIBLE) && hasGraftFlag(level, pos, GRAFT_ABILITY)
                            && getGraftedLightByPackedPos(level, pos.asLong()) == 14
                            && hasFlag(level, pos, BLOCK_COLLISION) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty(),
                    "Severed mask, light, edible state or ability changed at " + pos + " " + food);
            h.assertTrue(hasGraftFlag(level, pos, GRAFT_GRAVITY) == (host == Blocks.OAK_PLANKS)
                            && (host != Blocks.OAK_PLANKS || "sand".equals(getBlockGravityKind(level, pos))),
                    "Native and grafted gravity were confused");
            return furnace;
        }

        void eat(BlockPos pos) {
            player.getFoodData().setFoodLevel(8);
            h.assertTrue(consumeGraftedEdibleBite(level, player, pos) && player.getFoodData().getFoodLevel() == 12,
                    "Edible carrier did not supply the original nutrition");
            var effect = player.getEffect(MobEffects.POISON);
            h.assertTrue(effect != null && effect.getAmplifier() == 1 && effect.getDuration() == 432,
                    "A bite lost the original effect strength or duration");
            player.removeEffect(MobEffects.POISON);
        }

        void drop(boolean reload) {
            level.removeBlock(origin.below(), false);
            FallingBlockEntity falling;
            if (host == Blocks.SAND) {
                falling = FallingBlockEntity.fall(level, origin, level.getBlockState(origin));
            } else {
                h.assertTrue(BlockPhysicsTraitHandler.tryTriggerGraftedGravityAt(level, origin), "Wood did not fall");
                var entities = level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(origin).inflate(1),
                        e -> !e.isRemoved() && e.getBlockState().is(host));
                h.assertTrue(entities.size() == 1, "Expected one falling wood carrier");
                falling = entities.get(0);
            }
            detached(origin);
            h.assertTrue(level.isEmptyBlock(origin) && drops().isEmpty() && player.getInventory().isEmpty(),
                    "Taking off dropped material or left a host at the origin");
            // Drive the actual physics in a single server tick, holding the machine clock constant.
            for (int i = 0; i < 40 && !falling.isRemoved(); ++i) {
                if (reload && i == 3) {
                    var saved = falling.saveWithoutId(new CompoundTag()).copy();
                    falling.discard();
                    falling = EntityType.FALLING_BLOCK.create(level);
                    falling.load(saved);
                    h.assertTrue(level.addFreshEntity(falling), "Falling carrier did not reload");
                }
                falling.tick();
                if (!falling.isRemoved()) h.assertTrue(drops().isEmpty(), "Loot appeared in mid-air");
            }
            h.assertTrue(falling.isRemoved() && falling.blockPosition().equals(landing), "Block did not reach the floor");
            detached(origin);
        }

        ItemStack sheet(List<ItemStack> loot, String kind) {
            var matching = loot.stream().filter(s -> s.getItem() instanceof JsonTraitPaperItem && StackData.hasTag(s)
                    && kind.equals(StackData.getTag(s).getString(TAG_PAPER_KIND))).toList();
            h.assertTrue(matching.size() == 1 && matching.get(0).getCount() == 1, "Expected exactly one " + kind + " " + loot);
            return matching.get(0);
        }

        void restore(int bites) {
            var entities = drops();
            var loot = entities.stream().map(e -> StackData.load(StackData.save(e.getItem(), new CompoundTag()))).toList();
            entities.forEach(ItemEntity::discard);
            h.assertTrue(player.getInventory().isEmpty() && loot.size() == 3 && loot.stream().allMatch(s -> s.getCount() == 1)
                            && loot.stream().anyMatch(s -> s.is(host.asItem())), "Expected only carrier and two papers " + loot);
            var machine = sheet(loot, KIND_BLOCK_UI);
            var dose = sheet(loot, KIND_EFFECT);
            var item = loot.stream().filter(s -> s.is(host.asItem())).findFirst().orElseThrow();
            var at = landing.east(2);
            level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
            player.setItemInHand(MAIN_HAND, item);
            h.assertTrue(ConceptItemGrafting.getGraftedBlockLightLevel(player) == 14, "Carrier item lost the torch's light");
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
            h.assertTrue(player.gameMode.useItemOn(player, level, item, MAIN_HAND, hit).consumesAction()
                            && item.isEmpty() && player.getInventory().isEmpty() && level.getBlockState(at).is(host)
                            && !hasGraftFlag(level, at, GRAFT_ABILITY) && BlockUiGraftManager.getServerGraft(level, at) == null,
                    "Re-placed carrier duplicated an attachment that already returned as paper");
            paste(at, machine);
            paste(at, dose);
            var furnace = intact(at, bites);
            eat(at);
            intact(at, bites - 1);
            h.runAfterDelay(7, () -> {
                h.assertTrue(furnace.getItem(0).isEmpty() && furnace.getItem(2).is(Items.IRON_INGOT)
                                && furnace.getItem(2).getCount() == 3 && drops().isEmpty() && player.getInventory().isEmpty(),
                        "Smelting did not resume exactly once or a delayed refund appeared");
                detached(origin);
                detached(landing);
                BlockUiGraftManager.clearGraft(level, at);
                clearBlockMask(level, at);
                level.removeBlock(at, false);
                h.succeed();
            });
        }
    }

    private static Site prepare(GameTestHelper h, Block host) {
        var level = h.getLevel();
        var landing = h.absolutePos(new BlockPos(5, 2, 5));
        var origin = landing.above(4);
        var donor = landing.west(2);
        var p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "FallTransferQA"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(landing.getX() + .5, landing.getY(), landing.getZ() + 2.5, 180, 0);
        var s = new Site(h, level, p, host, origin, landing);
        level.setBlockAndUpdate(landing.below(), Blocks.STONE.defaultBlockState());
        for (int dy = 0; dy < 3; dy++) level.removeBlock(landing.above(dy), false);
        level.setBlockAndUpdate(origin.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(origin, host.defaultBlockState());
        h.assertTrue(severBlockTrait(level, origin, BLOCK_COLLISION, "collision", p), "Cannot cut collision");
        p.getInventory().clearContent();

        level.setBlockAndUpdate(donor, Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
        var flame = collectBlockEntries(level, donor).stream()
                .filter(e -> e.traitBit() == BlockEssence.AMBIENT).findFirst().orElseThrow();
        h.assertTrue(severBlockTrait(level, donor, flame.traitBit(), flame.keyId(), p), "Cannot sever furnace flame");
        p.getInventory().clearContent();
        h.assertTrue(severBlockTrait(level, donor, BLOCK_UI, "ui_graft", p), "Cannot cut furnace");
        s.paste(origin, p.getInventory().removeItemNoUpdate(0));
        clearBlockMask(level, donor);
        level.removeBlock(donor, false);
        s.paste(origin, ItemMechanicInspector.severItemTrait(new ItemStack(Items.TORCH),
                OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "block_light:14"));
        s.paste(origin, createItemFoodPaper(4, .4f, null, "Food"));
        s.paste(origin, createEffectTraitPaper(ResourceLocation.tryParse("minecraft:poison"), 1, 432, "Poison"));
        if (host == Blocks.OAK_PLANKS) s.paste(origin, ItemMechanicInspector.severItemTrait(new ItemStack(Items.SAND),
                OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "block_gravity:sand"));

        // Deliberately change live inventory *after* mounting to catch stale paper snapshots.
        var furnace = (FurnaceBlockEntity)BlockUiGraftManager.getVirtualBlockEntity(level, origin);
        furnace.setItem(0, new ItemStack(Items.RAW_IRON));
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 2));
        var data = furnace.saveWithFullMetadata(com.abovethememe.port.Port.registries());
        data.putShort("BurnTime", (short)27);
        data.putShort("CookTime", (short)197);
        data.putShort("CookTimeTotal", (short)200);
        furnace.loadWithComponents(data,com.abovethememe.port.Port.registries());
        s.eat(origin);
        s.intact(origin, 5);
        return s;
    }

    private static void landAndHarvest(GameTestHelper h, Block host) {
        var s = prepare(h, host);
        s.drop(host == Blocks.OAK_PLANKS);
        h.assertTrue(s.drops().isEmpty(), "A successful landing also generated loose items");
        s.intact(s.landing, 5);
        s.eat(s.landing);
        s.intact(s.landing, 4);
        h.assertTrue(s.player.gameMode.destroyBlock(s.landing) && s.level.isEmptyBlock(s.landing),
                "Could not harvest landed " + host);
        s.detached(s.landing);
        s.restore(4);
    }

    @GameTest(template = "arena", batch = "knife_falling_transfer", timeoutTicks = 100)
    public static void sandLandsAndRecoversOneCompleteMachineAndEffect(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> landAndHarvest(h, Blocks.SAND));
    }

    @GameTest(template = "arena", batch = "knife_falling_transfer", timeoutTicks = 100)
    public static void woodenCarrierSurvivesMidFlightReloadAndHarvest(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> landAndHarvest(h, Blocks.OAK_PLANKS));
    }

    @GameTest(template = "arena", batch = "knife_falling_transfer", timeoutTicks = 100)
    public static void sandBreakingOnTorchRefundsEachAttachmentOnlyOnce(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var s = prepare(h, Blocks.SAND);
            s.level.setBlockAndUpdate(s.landing, Blocks.TORCH.defaultBlockState());
            s.drop(false);
            h.assertTrue(s.level.getBlockState(s.landing).is(Blocks.TORCH), "The obstruction was overwritten");
            s.detached(s.landing);
            s.restore(5);
        });
    }
}
