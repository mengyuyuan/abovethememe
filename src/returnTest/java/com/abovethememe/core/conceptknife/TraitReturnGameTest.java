package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** End-to-end, using the actual cut and right-click routes. Run with -PreturnTest. */
@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class TraitReturnGameTest {
    private static final int MODEL = ISeveredCapability.TRAIT_MODEL_TEXTURE;
    private static ServerPlayer actor(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "ReturnQA"));
        player.setGameMode(GameType.SURVIVAL);
        player.getAbilities().mayBuild = true;
        var at = h.absolutePos(new BlockPos(3, 4, 3));
        player.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        return player;
    }

    private static ItemStack paper(ServerPlayer user) {
        for (int i = 0; i < 36; i++) {
            var inv = user.getInventory();
            if (inv.getItem(i).getItem() instanceof JsonTraitPaperItem)
                return ItemStack.of(inv.removeItemNoUpdate(i).save(new CompoundTag()));
        }
        throw new AssertionError("Cut did not issue a sheet");
    }

    private static void place(GameTestHelper h, ServerPlayer p, BlockPos at, ItemStack sheet, boolean shift) {
        p.setShiftKeyDown(shift);
        p.setItemInHand(MAIN_HAND, sheet);
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
        var result = sheet.useOn(new UseOnContext(p, MAIN_HAND, hit));
        h.assertTrue(result.consumesAction() && sheet.isEmpty(), "Block rejected sheet or failed to consume it");
        p.setShiftKeyDown(false);
    }

    private static void touch(GameTestHelper h, ServerPlayer p, LivingEntity target, ItemStack sheet) {
        p.setItemInHand(MAIN_HAND, sheet);
        var result = sheet.getItem().interactLivingEntity(sheet, p, target, MAIN_HAND);
        h.assertTrue(result.consumesAction() && sheet.isEmpty(), "Entity rejected sheet");
    }

    @GameTest(template="arena")
    public static void bothGlassOrders(GameTestHelper h) {
        var level = h.getLevel();
        var p = actor(h);
        for (int i = 0; i < 2; i++) {
            var at = h.absolutePos(new BlockPos(4 + i, 4, 4));
            level.setBlockAndUpdate(at, Blocks.GLASS.defaultBlockState());
            var glass = level.getBlockState(at);
            var focus = ConceptRules.block(p, at);
            var texture = new ItemLooks().cut(focus, "block/surface/minecraft:glass");
            h.assertTrue(!texture.isEmpty() && BlockSurfaces.bare(focus), "No missing glass texture");
            h.assertTrue(severBlockTrait(level, at, BLOCK_TRANSPARENCY, "block_transparency", p), "Glass cut failed");
            var light = paper(p);
            h.assertTrue(!glass.propagatesSkylightDown(level, at) && glass.getLightBlock(level, at) == 15,
                    "Cut glass still transmits light");
            if (i == 0) {
                place(h, p, at, texture, false);
                h.assertTrue(!BlockSurfaces.bare(focus) && hasFlag(level, at, BLOCK_TRANSPARENCY), "Texture also healed light");
                place(h, p, at, light, true);
            } else {
                place(h, p, at, light, false);
                h.assertTrue(BlockSurfaces.bare(focus) && !hasFlag(level, at, BLOCK_TRANSPARENCY), "Light also healed texture");
                place(h, p, at, texture, false);
            }
            h.assertTrue(BlockSurfaces.view(level, at) == null && BlockSurfaces.mounted(focus).isEmpty(), "Residual surface");
            h.assertTrue(getMask(level, at) == 0 && getGraftMask(level, at) == 0, "Residual glass graft");
            h.assertTrue(glass.propagatesSkylightDown(level, at) && glass.getLightBlock(level, at) == 0, "Light not restored");
        }
        h.succeed();
    }

    @GameTest(template="arena")
    public static void transferredLight(GameTestHelper h) {
        var level = h.getLevel();
        var p = actor(h);
        var from = h.absolutePos(new BlockPos(4, 4, 4));
        var to = from.east();
        level.setBlockAndUpdate(from, Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(to, Blocks.STONE.defaultBlockState());
        setBlockFlag(level, from, BLOCK_HARDNESS);
        h.assertTrue(severBlockTrait(level, from, BLOCK_TRANSPARENCY, "block_transparency", p), "Glass cut");
        var sheet = paper(p);
        h.assertTrue(!BlockReturn.matches(level, to, sheet), "Foreign block matched source");
        place(h, p, to, sheet, true);
        h.assertTrue(hasGraftFlag(level, to, GRAFT_TRANSPARENT), "Stone didn't get the graft");
        var rows = new ArrayList<OpenTraitSeverScreenPacket.TraitEntry>();
        BlockPhysicalTraits.describe(level, to, rows);
        h.assertTrue(rows.size() == 1 && BlockPhysicalTraits.recover(level, to, rows.get(0).keyId(), p), "Re-cut");
        place(h, p, from, paper(p), false);
        h.assertTrue(getMask(level, from) == BLOCK_HARDNESS && getGraftMask(level, from) == 0
                && getGraftMask(level, to) == 0, "Transfer lost provenance or cleared another trait");
        h.succeed();
    }

    @GameTest(template="arena")
    public static void modelsAndSkins(GameTestHelper h) {
        var p = actor(h);
        var level = h.getLevel();
        var source = h.spawn(EntityType.COW, new BlockPos(4, 4, 4));
        var other = h.spawn(EntityType.PIG, new BlockPos(4, 4, 5));
        var cap = SeveredCapabilityProvider.get(source).orElseThrow();
        var thief = SeveredCapabilityProvider.get(other).orElseThrow();
        h.assertTrue(ConceptKnifeDispatcher.peelSpecificJsonTrait(level, source, cap, MODEL, p), "Cow model");
        var model = paper(p);
        touch(h, p, other, model);
        h.assertTrue(thief.hasBorrowedTrait(MODEL) && cap.hasSeveredTrait(MODEL), "Cross graft");
        ConceptKnifeDispatcher.severBorrowedTrait(level, p, other, "bit:" + MODEL);
        touch(h, p, source, paper(p));
        h.assertTrue(!cap.hasSeveredTrait(MODEL) && !cap.hasBorrowedTrait(MODEL)
                && !thief.hasBorrowedTrait(MODEL) && cap.getBorrowedDisguiseEntityId().isEmpty(), "Model became a disguise");
        var surface = new ItemLooks().cut(ConceptRules.entity(p, source), "living/" + source.getUUID());
        h.assertTrue("".equals(ItemLooks.body(source)), "Body not stripped");
        touch(h, p, source, surface);
        h.assertTrue(ItemLooks.body(source) == null && cap.getSeveredKeys().stream().noneMatch(ItemLooks::isGraftedAppearance),
                "Body became a borrowed layer");
        var self = SeveredCapabilityProvider.get(p).orElseThrow();
        h.assertTrue(ConceptKnifeDispatcher.peelSpecificJsonTrait(level, p, self, MODEL, p), "Own model");
        p.setItemInHand(MAIN_HAND, paper(p));
        var sheet = p.getMainHandItem();
        sheet.use(level, p, MAIN_HAND);
        h.assertTrue(sheet.isEmpty() && !self.hasSeveredTrait(MODEL) && !self.hasBorrowedTrait(MODEL), "Self model not restored");
        h.succeed();
    }

    @GameTest(template="arena")
    public static void oldGlassAndForeignLoans(GameTestHelper h) {
        var level = h.getLevel();
        var p = actor(h);
        var old = h.absolutePos(new BlockPos(4, 4, 4));
        level.setBlockAndUpdate(old, Blocks.GLASS.defaultBlockState());
        setBlockFlag(level, old, BLOCK_TRANSPARENCY | BLOCK_HARDNESS);
        applyBlockGraft(level, old, GRAFT_TRANSPARENT, 1.5f, 0);
        var rows = new ArrayList<OpenTraitSeverScreenPacket.TraitEntry>();
        BlockPhysicalTraits.describe(level, old, rows);
        h.assertTrue(rows.size() == 1 && BlockPhysicalTraits.recover(level, old, rows.get(0).keyId(), p), "Old optical row");
        h.assertTrue(getMask(level, old) == BLOCK_HARDNESS && getGraftMask(level, old) == 0, "Old graft not repaired");
        setBlockFlag(level, old, BLOCK_TRANSPARENCY);
        var oldPaper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL,
                "block_transparent", "Glass", Blocks.GLASS.getName().getString());
        place(h, p, old, oldPaper, false);
        h.assertTrue(getMask(level, old) == BLOCK_HARDNESS && getGraftMask(level, old) == 0, "Legacy sheet rejected");

        var second = old.east();
        level.setBlockAndUpdate(second, Blocks.GLASS.defaultBlockState());
        h.assertTrue(severBlockTrait(level, old, BLOCK_TRANSPARENCY, "block_transparency", p), "First cut");
        var ticket = paper(p);
        h.assertTrue(severBlockTrait(level, second, BLOCK_TRANSPARENCY, "block_transparency", p), "Second cut");
        var other = paper(p);
        h.assertTrue(!BlockReturn.matches(level, second, ticket) && !BlockReturn.matches(level, old, other),
                "Identical blocks shared an origin");
        place(h, p, second, ticket, true);
        rows.clear();
        BlockPhysicalTraits.describe(level, second, rows);
        h.assertTrue(rows.size() == 1 && BlockPhysicalTraits.recover(level, second, rows.get(0).keyId(), p),
                "Real loan misidentified as legacy repair");
        h.assertTrue(hasFlag(level, second, BLOCK_TRANSPARENCY), "Foreign paper erased a native cut");
        place(h, p, old, paper(p), false);
        place(h, p, second, other, false);
        h.assertTrue(getMask(level, old) == BLOCK_HARDNESS && getMask(level, second) == 0, "Wrong glass after relay");
        h.succeed();
    }

    @GameTest(template="arena")
    public static void stackAndPlacedBlock(GameTestHelper h) {
        var level = h.getLevel();
        var p = actor(h);
        for (int i = 0; i < 2; i++) {
            var stack = new ItemStack(Items.GLASS);
            var paper = ItemMechanicInspector.severItemTrait(stack, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "block_transparency");
            h.assertTrue(!paper.isEmpty() && placementLosses(ConceptRules.data(stack)) == BLOCK_TRANSPARENCY, "Item cut");
            if (i == 0) {
                h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stack, paper) && !ConceptItemGrafting.hasAnyGraft(stack)
                        && placementLosses(ConceptRules.data(stack)) == 0, "Stack received graft");
            } else {
                var pos = h.absolutePos(new BlockPos(4, 4, 4));
                level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState());
                installPlaced(level, pos, p, stack, false, false);
                h.assertTrue(hasFlag(level, pos, BLOCK_TRANSPARENCY), "Placed glass not stripped");
                place(h, p, pos, paper, false);
                h.assertTrue(getMask(level, pos) == 0 && getGraftMask(level, pos) == 0, "Placed glass received graft");
            }
        }
        h.succeed();
    }

    @GameTest(template="arena")
    public static void restoreChestAndOpacity(GameTestHelper h) {
        var p = actor(h);
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4, 4, 4));
        var wall = pos.east();
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        h.assertTrue(severBlockTrait(level, wall, BLOCK_OPACITY, "block_opacity", p), "Stone cut");
        place(h, p, wall, paper(p), false);
        h.assertTrue(getMask(level, wall) == 0 && getGraftMask(level, wall) == 0
                && level.getBlockState(wall).getLightBlock(level, wall) == 15, "Stone remained transparent");
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) level.getBlockEntity(pos);
        chest.setItem(5, new ItemStack(Items.DIAMOND, 3));
        h.assertTrue(severBlockTrait(level, pos, BLOCK_UI, "", p) && chest.isEmpty(), "Chest UI cut");
        place(h, p, pos, paper(p), false);
        h.assertTrue(getMask(level, pos) == 0 && chest.getItem(5).is(Items.DIAMOND) && chest.getItem(5).getCount() == 3
                && BlockUiGraftManager.getServerGraft(level, pos) == null, "Chest UI not restored");
        h.succeed();
    }
}
