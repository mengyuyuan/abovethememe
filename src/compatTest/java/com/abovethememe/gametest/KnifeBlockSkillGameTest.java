package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeBlockSkillGameTest {
    private static final String VOLLEY = "snow_volley|minecraft:snow_golem|冰雪齐射";

    private static ServerPlayer player(ServerLevel level, BlockPos pos) {
        var p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "BlockSkillQA"));
        p.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 2.5);
        p.getInventory().clearContent();
        p.getAbilities().instabuild = false;
        p.getAbilities().mayBuild = true;
        return p;
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
    }

    private static PlayerInteractEvent.RightClickBlock use(ServerPlayer player, BlockPos pos, boolean sneak) {
        player.setShiftKeyDown(sneak);
        var evt = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit(pos));
        MinecraftForge.EVENT_BUS.post(evt);
        return evt;
    }

    private static InteractionResult paste(ServerPlayer player, BlockPos pos, ItemStack paper) {
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, paper);
        return paper.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(pos)));
    }

    private static CompoundTag saved(ServerLevel level, BlockPos pos) {
        var state = BlockSeverSavedData.get(level).save(new CompoundTag());
        for (var row : state.getList("grafts", Tag.TAG_COMPOUND)) {
            if (row instanceof CompoundTag tag && tag.getLong("p") == pos.asLong()) return tag.getCompound("abilities");
        }
        return new CompoundTag();
    }

    /** Restore just this test position. Reloading the entire dimension would disturb other GameTests. */
    private static void restore(ServerLevel level, BlockPos pos, CompoundTag record) {
        try {
            var field = BlockSeverSavedData.class.getDeclaredField("abilities");
            field.setAccessible(true);
            var store = field.get(BlockSeverSavedData.get(level));
            var load = BlockSkillGrafts.class.getDeclaredMethod("load", long.class, CompoundTag.class);
            load.setAccessible(true);
            if (!Boolean.TRUE.equals(load.invoke(store, pos.asLong(), record.copy()))) throw new AssertionError("Load failed");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    @GameTest(template = "arena", batch = "knife_block_chest", timeoutTicks = 80)
    public static void chestKeepsInventoryAndOneRecoverablePaper(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(5, 2, 5));
        var actor = player(level, pos);
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity)level.getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Items.DIAMOND));
        try {
            ItemStack unsupported = JsonTraitPaperItem.createNativeSkillPaper("unknown_skill|test:invalid|未注册技能", "Missing");
            h.assertTrue(!paste(actor, pos, unsupported).consumesAction() && unsupported.getCount() == 1,
                    "An incompatible skill cannot consume the original paper");
            ItemStack speed = JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:speed"), 1, 360, "Test");
            speed.getOrCreateTag().putString("BlockEntityTag", "not an ability field");
            ItemStack duplicate = speed.copy();
            h.assertTrue(paste(actor, pos, speed).consumesAction() && speed.isEmpty(),
                    "A survival insertion must transfer exactly one paper");
            h.assertTrue(!paste(actor, pos, duplicate).consumesAction() && duplicate.getCount() == 1,
                    "An identical paper must remain in the player's hand");
            actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            h.assertTrue(!use(actor, pos, false).isCanceled() && !actor.hasEffect(MobEffects.MOVEMENT_SPEED),
                    "An ordinary click must still reach the chest");
            h.assertTrue(use(actor, pos, true).isCanceled() && actor.hasEffect(MobEffects.MOVEMENT_SPEED)
                    && actor.getEffect(MobEffects.MOVEMENT_SPEED).getAmplifier() == 1,
                    "Sneak use must apply the actual beneficial effect to its operator");
            var record = saved(level, pos);
            h.assertTrue(record.getList("papers", Tag.TAG_COMPOUND).size() == 1
                    && record.getLong("ready") > level.getGameTime(), "Persistence lost the paper or cooldown");
            restore(level, pos, record);
            actor.removeEffect(MobEffects.MOVEMENT_SPEED);
            use(actor, pos, true);
            h.assertTrue(!actor.hasEffect(MobEffects.MOVEMENT_SPEED), "Reload bypassed the block cooldown");
            var entry = collectBlockEntries(level, pos).stream().filter(e -> e.traitBit() == BLOCK_RECOVER_ABILITY)
                    .findFirst().orElseThrow();
            h.assertTrue(severBlockTrait(level, pos, entry.traitBit(), entry.keyId(), actor)
                    && !severBlockTrait(level, pos, entry.traitBit(), entry.keyId(), actor),
                    "A repeated panel action must not duplicate the paper");
            var recovered = actor.getInventory().getItem(0);
            h.assertTrue(recovered.getItem() instanceof JsonTraitPaperItem && recovered.getCount() == 1
                    && !recovered.getOrCreateTag().contains("BlockEntityTag")
                    && recovered.getOrCreateTag().getInt(JsonTraitPaperItem.TAG_EFFECT_DUR) == 360
                    && !hasGraftFlag(level, pos, GRAFT_ABILITY), "Wrong payload after removal");
            h.assertTrue(level.getBlockEntity(pos) == chest && chest.getItem(0).is(Items.DIAMOND),
                    "Grafting disturbed an existing block entity");
        } finally {
            chest.clearContent();
            actor.getInventory().clearContent();
            actor.removeEffect(MobEffects.MOVEMENT_SPEED);
            clearBlockMask(level, pos);
            level.removeBlock(pos, false);
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_block_place", timeoutTicks = 80)
    public static void actualPlacedStackFiresAndKeepsItsSkillWhenMined(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(5, 3, 5));
        var actor = player(level, pos);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.removeBlock(pos, false);
        ItemStack planks = new ItemStack(Items.OAK_PLANKS);
        var skill = JsonTraitPaperItem.createNativeSkillPaper(VOLLEY, "Snow golem");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(planks, skill), "Unable to graft planks");
        actor.setItemInHand(InteractionHand.MAIN_HAND, planks);
        use(actor, pos.below(), false);
        h.assertTrue(planks.useOn(new UseOnContext(actor, InteractionHand.MAIN_HAND, hit(pos.below()))).consumesAction()
                && planks.isEmpty() && level.getBlockState(pos).is(Blocks.OAK_PLANKS)
                && hasGraftFlag(level, pos, GRAFT_ABILITY), "Placing the final grafted item lost its skill");
        h.assertTrue(use(actor, pos, false).isCanceled(), "Empty hand did not trigger the plain block");
        use(actor, pos, true);
        String ownerTag = NativeMobMechanicEngine.TAG_ALLIED_OWNER;
        var shots = level.getEntitiesOfClass(Snowball.class, new AABB(pos).inflate(3),
                s -> s.getOwner() instanceof ArmorStand a && a.getPersistentData().hasUUID(ownerTag)
                        && actor.getUUID().equals(a.getPersistentData().getUUID(ownerTag)));
        h.assertTrue(shots.size() == 3 && shots.stream().allMatch(s -> !s.getOwner().isAddedToWorld()
                && s.getOwner().getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) < 1),
                "Wrong origin, owner or duplicate burst during cooldown");
        shots.forEach(Snowball::discard);
        var event = new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), actor);
        BlockMechanicManager.onBlockBreak(event);
        AABB box = new AABB(pos).inflate(1);
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.getItem().getItem() instanceof JsonTraitPaperItem).isEmpty(), "Refund before harvest");
        h.assertTrue(actor.gameMode.destroyBlock(pos) && level.getBlockState(pos).isAir(),
                "Actual survival harvest failed");
        var drops = level.getEntitiesOfClass(ItemEntity.class, box);
        h.assertTrue(drops.size()==1 && drops.get(0).getItem().is(Items.OAK_PLANKS)
                && !hasGraftFlag(level,pos,GRAFT_ABILITY),"Expected one grafted plank and no loose paper");
        var recovered = drops.get(0).getItem().copy();
        drops.get(0).discard();
        var rows = ConceptItemGrafting.getGraftedTraitsTag(recovered);
        h.assertTrue(rows.size()==1 && VOLLEY.equals(rows.getCompound(0).getString("keyId")),
                "Plank lost its volley ability on harvest");
        actor.setItemInHand(InteractionHand.MAIN_HAND,recovered);
        use(actor,pos.below(),false);
        h.assertTrue(recovered.useOn(new UseOnContext(actor,InteractionHand.MAIN_HAND,hit(pos.below()))).consumesAction()
                && recovered.isEmpty() && hasGraftFlag(level,pos,GRAFT_ABILITY),"Plank lost volley on re-placement");
        level.removeBlock(pos, false);
        actor.getInventory().clearContent();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_block_fall", timeoutTicks = 100)
    public static void fallingHostTransfersAnInfiniteEffectOnlyOnce(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runFallingHost(h));
    }

    private static void runFallingHost(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos floor = h.absolutePos(new BlockPos(6, 1, 5));
        BlockPos origin = floor.above(4);
        var actor = player(level, floor.above());
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        for (int y = 1; y < 4; y++) level.removeBlock(floor.above(y), false);
        level.setBlockAndUpdate(origin, Blocks.OAK_PLANKS.defaultBlockState());
        ItemStack effect = JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:speed"),
                0, MobEffectInstance.INFINITE_DURATION, "Infinite");
        h.assertTrue(paste(actor, origin, effect).consumesAction(), "Infinite paper rejected");
        ItemStack gravity = JsonTraitPaperItem.createGenericConceptPaper(0, "gravity:sand", "重力", "Sand");
        h.assertTrue(paste(actor, origin, gravity).consumesAction() && !hasGraftFlag(level, origin, GRAFT_ABILITY),
                "Ability remained at the former position");
        var hosts = level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(origin).inflate(1),
                e -> e.getBlockState().is(Blocks.OAK_PLANKS));
        h.assertTrue(hosts.size() == 1, "Expected one falling oak host at " + origin + ", got " + hosts.size());
        var falling = hosts.get(0);
        h.runAfterDelay(28, () -> {
            BlockPos landed = floor.above();
            h.assertTrue(level.getBlockState(landed).is(Blocks.OAK_PLANKS)
                            && hasGraftFlag(level, landed, GRAFT_ABILITY) && hasGraftFlag(level, landed, GRAFT_GRAVITY),
                    "Falling lost the block's original gravity or ability");
            h.assertTrue(use(actor, landed, true).isCanceled() && actor.hasEffect(MobEffects.MOVEMENT_SPEED)
                            && actor.getEffect(MobEffects.MOVEMENT_SPEED).isInfiniteDuration(),
                    "An infinite effect became temporary");
            level.setBlockAndUpdate(origin, Blocks.OAK_PLANKS.defaultBlockState());
            BlockSkillGrafts.landed(level, falling, origin);
            h.assertTrue(!hasGraftFlag(level, origin, GRAFT_ABILITY), "The landing payload was reusable");
            actor.removeEffect(MobEffects.MOVEMENT_SPEED);
            level.removeBlock(origin, false);
            level.setBlock(landed, Blocks.AIR.defaultBlockState(), 2 | 16);
            h.assertTrue(!hasGraftFlag(level, landed, GRAFT_ABILITY), "Silent death replacement left a live ability");
            clearBlockMask(level, landed);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_block_rotation", timeoutTicks = 90)
    public static void harmfulStatusThenNativeAttackKeepTheirTargetAndOrder(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> runScenario(h));
    }

    private static void runScenario(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(5, 2, 5));
        var actor = player(level, pos);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, 8, 2, 5);
        cow.setNoGravity(true);
        var slow = JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:slowness"), 2, 360, "Witch");
        var attack = JsonTraitPaperItem.createNativeOnHitPaper("minecraft:husk", "Husk");
        h.assertTrue(paste(actor, pos, slow).consumesAction() && paste(actor, pos, attack).consumesAction(),
                "Expected a registered native attack and a harmful status");
        float before = cow.getHealth();
        use(actor, pos, true);
        h.assertTrue(cow.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                        && cow.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 2
                        && !actor.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && cow.getHealth() == before,
                "Wrong victim, phase or effect intensity");
        restore(level, pos, saved(level, pos));
        h.runAfterDelay(22, () -> {
            use(actor, pos, true);
            h.assertTrue(cow.getHealth() < before && saved(level, pos).getInt("index") == 0,
                    "Rotation did not resume with the original native attack");
            cow.discard();
            actor.getInventory().clearContent();
            clearBlockMask(level, pos);
            level.removeBlock(pos, false);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_block_redstone", timeoutTicks = 100)
    public static void redstoneReplaysObservedDamageOncePerRisingEdge(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(5, 2, 5));
        BlockPos wire = pos.west();
        var actor = player(level, pos);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        level.removeBlock(wire, false);
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, 8, 2, 5);
        cow.setNoGravity(true);
        var acid = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("spore", "acid"));
        var skill = JsonTraitPaperItem.createNativeSkillPaper("observed_strike|spore:acid;15|酸蚀", "Spore");
        h.assertTrue(paste(actor, pos, skill).consumesAction() && skill.isEmpty(), "Spore skill rejected");
        actor.getInventory().clearContent();
        float before = cow.getHealth();
        level.setBlockAndUpdate(wire, Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(3, () -> {
            h.assertTrue(cow.getHealth() < before && cow.getLastDamageSource() != null && cow.getLastDamageSource().is(acid),
                    "Redstone must cast the actual registered Spore damage from a block");
            var record = saved(level, pos);
            h.assertTrue(record.getBoolean("powered"), "High signal missing from save");
            float first = cow.getHealth();
            restore(level, pos, record);
            h.runAfterDelay(24, () -> {
                h.assertTrue(cow.getHealth() == first, "A held signal or reload cast twice");
                level.removeBlock(wire, false);
                h.runAfterDelay(2, () -> {
                    level.setBlockAndUpdate(wire, Blocks.REDSTONE_BLOCK.defaultBlockState());
                    h.runAfterDelay(2, () -> {
                        h.assertTrue(cow.getHealth() < first, "A second rising edge did not cast");
                        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
                        h.assertTrue(!hasGraftFlag(level, pos, GRAFT_ABILITY)
                                && saved(level, pos).isEmpty(), "Direct replacement inherited the old block skill");
                        cow.discard();
                        level.removeBlock(wire, false);
                        level.removeBlock(pos, false);
                        h.succeed();
                    });
                });
            });
        });
    }
}
