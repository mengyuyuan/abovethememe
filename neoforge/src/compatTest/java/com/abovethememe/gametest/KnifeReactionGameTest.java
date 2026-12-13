package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.MinedEntityBlockEntity;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityImpl;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.TraitReactions;
import com.abovethememe.core.dayun.BookBinding;
import com.abovethememe.core.dayun.DayunManager;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.network.SyncFlat2dPacket;
import com.abovethememe.registry.ModBlocks;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.capability.sever.ISeveredCapability.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeReactionGameTest {
    private static ServerPlayer actor(GameTestHelper h, BlockPos pos) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "ReactionQA"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(pos));
        player.setOnGround(true);
        return player;
    }

    private static ISeveredCapability cap(LivingEntity entity) {
        return SeveredCapabilityProvider.get(entity).orElseThrow(AssertionError::new);
    }

    private static void water(GameTestHelper h, LivingEntity body) {
        var water = JsonTraitPaperItem.createBlockTraitPaper(TRAIT_BLOCK_SPECIAL, "fluid_flow_water",
                "Water", "minecraft:water", 0, 0);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(), body, water);
        h.assertTrue(LivingLiquefactionHandler.isActivelyLiquefied(body) && body.getBbHeight() < .3,
                "Water paper did not change body");
    }

    private static ItemStack material(GameTestHelper h, ServerPlayer player, Item item) {
        var stack = new ItemStack(item);
        player.setItemInHand(MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        player.getInventory().setItem(11, stack);
        var row = ConceptRules.entries(ConceptRules.item(player, MODE_CONTAINER_SLOT, stack)).stream()
                .filter(entry -> entry.keyId().startsWith("reaction:")).findFirst().orElseThrow();
        var request = new SeverTraitRequestPacket(MODE_CONTAINER_SLOT, 100011, BlockPos.ZERO,
                row.kind(), row.traitBit(), row.keyId(), 0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(player, request);
        ConceptKnifeDispatcher.handleTraitSeverRequest(player, request);
        player.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(stack.isEmpty() && player.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1,
                "Cut or stale request duplicated source " + item);
        for (int slot = 0; slot < 36; slot++) {
            if (ConceptRules.key(player.getInventory().getItem(slot)).equals(row.keyId()))
                return StackData.load(StackData.serializeNBT(player.getInventory().removeItemNoUpdate(slot)));
        }
        throw new AssertionError("No material sheet " + row.keyId());
    }

    private static ItemStack gravity(GameTestHelper h, ServerPlayer who, boolean anvil) {
        var level = h.getLevel();
        BlockPos donor = who.blockPosition().north();
        level.setBlockAndUpdate(donor.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(donor, (anvil ? Blocks.ANVIL : Blocks.SAND).defaultBlockState());
        String key = anvil ? "gravity:anvil" : "gravity:sand";
        who.setItemInHand(MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        ConceptKnifeDispatcher.handleTraitSeverRequest(who, new SeverTraitRequestPacket(
                MODE_BLOCK, -1, donor, KIND_BLOCK_TRAIT, BlockMechanicManager.BLOCK_GRAVITY, key, 0));
        who.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(BlockMechanicManager.hasFlag(level, donor, BlockMechanicManager.BLOCK_GRAVITY),
                "Donor did not lose " + key);
        BlockMechanicManager.clearBlockMask(level, donor);
        level.removeBlock(donor, false);
        level.removeBlock(donor.below(), false);
        for (int slot = 0; slot < 36; slot++) {
            if (ConceptRules.key(who.getInventory().getItem(slot)).equals(key))
                return who.getInventory().removeItemNoUpdate(slot);
        }
        throw new AssertionError("No gravity paper");
    }

    @GameTest(template="arena", batch="knife_reactions", timeoutTicks=120)
    public static void waterFreezesWithColdAndMeltsWithoutLosingTheTrait(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var player = actor(h, h.absolutePos(new BlockPos(5, 4, 5)));
            water(h, player);
            var cold = JsonTraitPaperItem.createGenericConceptPaper(TRAIT_BLOCK_SPECIAL, "slippery_ice", "Ice", "Ice");
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, cold);
            var tick = new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(player);
            LivingLiquefactionHandler.onLivingTick(tick);
            h.assertTrue(cap(player).getLiquidSolidifyTicks() > 0 && Math.abs(player.getBbHeight() - .9) < .02
                    && !LivingLiquefactionHandler.isActivelyLiquefied(player), "Cold failed to form a crystal");
            var saved = new SeveredCapabilityImpl();
            saved.deserializeNBT(cap(player).serializeNBT());
            h.assertTrue(saved.getLiquidSolidifyTicks() > 0 && saved.hasBorrowedBlockSpecial("fluid_flow_water"),
                    "Ice phase lost its underlying water on save");
            player.igniteForSeconds(3);
            for (int i = 0; i < 10; i++) LivingLiquefactionHandler.onLivingTick(tick);
            h.assertTrue(LivingLiquefactionHandler.isActivelyLiquefied(player) && player.getBbHeight() < .3,
                    "Heat did not win over retained frost");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_reactions", timeoutTicks=120)
    public static void anvilLiquidTransfersMomentumButKeepsFallImmunity(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var player = actor(h, h.absolutePos(new BlockPos(5, 3, 5)));
            water(h, player);
            var bystander = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 6, 3, 5);
            try {
                var control = new LivingFallEvent(player, 5, 1);
                Port.post(NeoForge.EVENT_BUS, control);
                h.assertTrue(control.isCanceled() && bystander.getHealth() == bystander.getMaxHealth(),
                        "Ordinary water already made an impact");
                var mass = gravity(h, player, true);
                player.setItemInHand(MAIN_HAND, mass);
                mass.use(h.getLevel(), player, MAIN_HAND);
                h.assertTrue(TraitReactions.loose(player), "Anvil mass was not accepted");
                var fall = new LivingFallEvent(player, 5, 1);
                Port.post(NeoForge.EVENT_BUS, fall);
                h.assertTrue(fall.isCanceled() && fall.getDamageMultiplier() == 0
                                && bystander.getHealth() < bystander.getMaxHealth()
                                && bystander.getDeltaMovement().y > 0,
                        "Borrowed impact was lost during liquid fall cancellation");
            } finally { bystander.discard(); }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_reactions", timeoutTicks=120)
    public static void pigmentsMixTransferWashAndCannotBeFarmed(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var player = actor(h, h.absolutePos(new BlockPos(5, 4, 5)));
            var pig = h.spawnWithNoFreeWill(EntityType.PIG, 5, 4, 5);
            var sheep = h.spawnWithNoFreeWill(EntityType.SHEEP, 5, 4, 5);
            try {
                water(h, player);
                water(h, pig);
                var red = material(h, player, Items.RED_DYE);
                var blue = material(h, player, Items.BLUE_DYE);
                h.assertTrue(ConceptRules.apply(ConceptRules.self(player), red)
                                && ConceptRules.apply(ConceptRules.entity(player, pig), blue),
                        "Cannot transplant pigment");
                int a = cap(player).getPigment(), b = cap(pig).getPigment();
                player.tickCount += 4 - Math.floorMod(player.tickCount + player.getId(), 4);
                LivingLiquefactionHandler.onLivingTick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(player));
                int mixed = cap(player).getPigment();
                h.assertTrue(mixed != a && mixed != b && mixed == cap(pig).getPigment(),
                        "Two dyed bodies did not reach one shared colour");
                var restored = new SeveredCapabilityImpl();
                restored.deserializeNBT(cap(pig).serializeNBT());
                h.assertTrue(restored.getPigment() == mixed && restored.getStainTicks() == 0,
                        "A permanent tint was lost on save");
                h.assertTrue(cap(sheep).getPigment() >= 0 && cap(sheep).getStainTicks() > 0
                                && ConceptRules.entries(ConceptRules.entity(player, sheep)).stream()
                                .noneMatch(row -> row.keyId().startsWith("reaction:pigment")),
                        "A splash should only leave a temporary, non-extractable stain");
                var tick = new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(sheep);
                for (int i = 0; i < 301; i++) TraitReactions.tickStain(tick);
                h.assertTrue(cap(sheep).getPigment() < 0, "Stain did not fade");
            } finally { pig.discard(); sheep.discard(); }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_reactions", timeoutTicks=120)
    public static void flattenedReaderMovesWithRealPagesAndLeavesOnBookRemoval(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            BlockPos pos = h.absolutePos(new BlockPos(5, 3, 5));
            var player = actor(h, pos.west());
            var fibre = material(h, player, Items.PAPER);
            h.assertTrue(ConceptRules.apply(ConceptRules.self(player), fibre), "Paper fibres did not graft");
            var book = new ItemStack(Items.WRITABLE_BOOK);
            book.set(net.minecraft.core.component.DataComponents.WRITABLE_BOOK_CONTENT,
                    new net.minecraft.world.item.component.WritableBookContent(java.util.List.of(
                            net.minecraft.server.network.Filterable.passThrough("One"),net.minecraft.server.network.Filterable.passThrough("Two"))));
            level.setBlockAndUpdate(pos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.HAS_BOOK, true));
            var desk = (LecternBlockEntity)level.getBlockEntity(pos);
            desk.setBook(book);
            var menu = (LecternMenu)desk.createMenu(1, player.getInventory(), player);
            player.containerMenu = menu;
            try {
                h.assertTrue(!BookBinding.bind(player, desk), "Ordinary 3D player entered the book");
                DayunManager.flattenEntityTo2d(level, player, null, false);
                h.assertTrue(BookBinding.bind(player, desk), "Paper player could not enter the book");
                var flat = Flat2dCapabilityProvider.get(player).orElseThrow(AssertionError::new);
                int bound = IFlat2dCapability.SurfaceMode.BOUND_BOOK.ordinal();
                h.assertTrue(SyncFlat2dPacket.from(player, flat).surfaceModeOrdinal() == bound && player.getBbHeight() < .3,
                        "Server and render state differ");
                var before = player.position();
                int signal = desk.getRedstoneSignal();
                menu.clickMenuButton(player, LecternMenu.BUTTON_NEXT_PAGE);
                var tick = new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(player);
                Flat2dPhysicsHandler.onLivingTick(tick);
                h.assertTrue(desk.getPage() == 1 && desk.getRedstoneSignal() > signal
                                && player.position().distanceTo(before) > .2,
                        "Page turn did not move the reader and change comparator output");
                menu.clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);
                Flat2dPhysicsHandler.onLivingTick(tick);
                h.assertTrue(!desk.hasBook() && flat.getSurfaceMode() == IFlat2dCapability.SurfaceMode.STANDING_PAPER
                                && !player.isNoGravity() && player.getBbHeight() > 1,
                        "Lost lectern trapped or unfolded the player");
            } finally {
                player.containerMenu = player.inventoryMenu;
                level.removeBlock(pos, false);
            }
            h.succeed();
        });
    }

    private static ServerPlayer mine(GameTestHelper h, ServerPlayer miner, BlockPos at, boolean heavy) {
        var level = h.getLevel();
        var body = actor(h, at);
        if (heavy) {
            var weight = gravity(h, miner, false);
            weight.interactLivingEntity(miner, body, MAIN_HAND);
            h.assertTrue(TraitReactions.loose(body), "Sand failed to transfer to the live player");
        }
        var cap = cap(body);
        cap.addBorrowedTrait(TRAIT_BLOCK_HARDNESS, PERMANENT_DURATION);
        cap.setBorrowedBlockId("minecraft:stone");
        cap.setBorrowedBlockHardness(1.5f);
        EntityBlockMiningHandler.completeEntityMining(level, body, miner);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(.6),
                e -> PlayerBlockCaptivityManager.extractToken(e.getItem()) != null);
        h.assertTrue(drops.size() == 1, "Missing or duplicate mined player");
        var drop = drops.get(0);
        var stack = StackData.load(StackData.serializeNBT(drop.getItem()));
        drop.discard();
        var state = ModBlocks.MINED_ENTITY_BLOCK.get().defaultBlockState();
        level.setBlockAndUpdate(at, state);
        state.getBlock().setPlacedBy(level, at, state, miner, stack);
        checkBody(h, body, at);
        return body;
    }

    private static void checkBody(GameTestHelper h, ServerPlayer body, BlockPos pos) {
        var record = PlayerBlockCaptivityManager.getRecord(body.getUUID());
        h.assertTrue(record != null && pos.equals(record.blockPos)
                        && h.getLevel().getBlockEntity(pos) instanceof MinedEntityBlockEntity host
                        && record.token.equals(host.getCapturedPlayerToken()) && body.getUUID().equals(host.getPlayerUuid()),
                "Body and token no longer share one position " + pos);
    }

    private static void release(ServerPlayer body) {
        var level = body.serverLevel();
        if (PlayerBlockCaptivityManager.isPlayerBlockified(body))
            PlayerBlockCaptivityManager.releasePlayer(level.getServer(), body.getUUID(), level, body.getX(),
                    body.getY(), body.getZ(), true, null);
    }

    @GameTest(template="arena", batch="knife_reactions", timeoutTicks=120)
    public static void loosePlayersFallStackAndKeepDistinctTokens(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var floor = h.absolutePos(new BlockPos(5, 2, 5));
            var level = h.getLevel();
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            var miner = actor(h, floor.west(2).above());
            var bottom = mine(h, miner, floor.above(3), true);
            var top = mine(h, miner, floor.above(5), false);
            var mass = gravity(h, miner, false);
            miner.setGameMode(GameType.CREATIVE);
            miner.setShiftKeyDown(true);
            miner.setItemInHand(MAIN_HAND, mass);
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above(5)), Direction.DOWN, floor.above(5), false);
            h.assertTrue(miner.gameMode.useItemOn(miner, level, mass, MAIN_HAND, hit).consumesAction()
                            && miner.getMainHandItem().isEmpty()
                            && level.getBlockEntity(floor.above(5)) instanceof MinedEntityBlockEntity block && block.isLoose(),
                    "Creative useItemOn lost or duplicated a gravity sheet on the placed player");
            miner.setShiftKeyDown(false);
            miner.setGameMode(GameType.SURVIVAL);
            h.runAfterDelay(15, () -> {
                try {
                    checkBody(h, bottom, floor.above());
                    checkBody(h, top, floor.above(2));
                    h.assertTrue(level.getBlockState(floor.above(5)).isAir() && level.getBlockState(floor.above(3)).isAir()
                                    && bottom.blockPosition().equals(floor.above()) && top.blockPosition().equals(floor.above(2)),
                            "A statue duplicated or the captive stopped following it");
                    var row = ConceptRules.entries(ConceptRules.block(miner, floor.above(2))).stream()
                            .filter(r -> r.keyId().equals("reaction:mass:sand")).findFirst().orElseThrow();
                    miner.setItemInHand(MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                    var request = new SeverTraitRequestPacket(MODE_BLOCK, -1, floor.above(2),
                            row.kind(), row.traitBit(), row.keyId(), 0);
                    ConceptKnifeDispatcher.handleTraitSeverRequest(miner, request);
                    ConceptKnifeDispatcher.handleTraitSeverRequest(miner, request);
                    h.assertTrue(miner.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1,
                            "Stale request duplicated a detached gravity paper");
                    h.assertTrue(BlockMechanicManager.severBlockTrait(level, floor.above(2),
                                    BlockMechanicManager.BLOCK_UNBLOCK_ENTITY, "unblock_entity", miner)
                                    && !top.noPhysics && PlayerBlockCaptivityManager.isPlayerBlockified(bottom),
                            "Cutting the top body released the wrong player");
                } finally {
                    release(bottom);
                    release(top);
                    level.removeBlock(floor, false);
                }
                h.succeed();
            });
        });
    }

    @GameTest(template="arena", batch="knife_reactions", timeoutTicks=120)
    public static void stickyPistonMovesTheLiveTokenInBothDirections(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var base = h.absolutePos(new BlockPos(4, 3, 5));
            var player = mine(h, actor(h, base.west(2)), base.east(), false);
            var piston = Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
            level.setBlockAndUpdate(base, piston);
            level.setBlockAndUpdate(base.east(2), Blocks.OBSIDIAN.defaultBlockState());
            level.setBlockAndUpdate(base.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(4, () -> {
                checkBody(h, player, base.east());
                h.assertTrue(level.getBlockState(base.east(2)).is(Blocks.OBSIDIAN),
                        "Actuator overwrote an occupied cell");
                level.removeBlock(base.west(), false);
                level.removeBlock(base.east(2), false);
                level.setBlockAndUpdate(base.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                h.runAfterDelay(7, () -> {
                    checkBody(h, player, base.east(2));
                    h.assertTrue(level.getBlockState(base).getValue(PistonBaseBlock.EXTENDED)
                                    && player.blockPosition().equals(base.east(2)),
                            "Piston did not extend with the captive");
                    level.removeBlock(base.west(), false);
                    h.runAfterDelay(7, () -> {
                        try {
                            checkBody(h, player, base.east());
                            h.assertTrue(level.getBlockState(base.east(2)).isAir() && player.blockPosition().equals(base.east()),
                                    "Retraction copied or abandoned a captive");
                        } finally {
                            release(player);
                            level.removeBlock(base, false);
                        }
                        h.succeed();
                    });
                });
            });
        });
    }
}
