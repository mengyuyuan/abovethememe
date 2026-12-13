package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemEnchantments;
import com.abovethememe.core.conceptknife.LivingEnchantments;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.UUID;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeLivingEnchantmentsGameTest {
    private static ServerPlayer player(GameTestHelper h, GameType mode) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "EnchantQA"));
        player.setGameMode(mode);
        var p = h.absolutePos(new BlockPos(4, 3, 4));
        player.moveTo(p.getX() + .5, p.getY(), p.getZ() + .5, 0, 0);
        return player;
    }

    private static ItemStack paper() {
        var paper = JsonTraitPaperItem.createItemEnchantPaper("minecraft:sharpness", 7, "QA");
        var row = new CompoundTag();
        row.putString("id", "minecraft:sharpness");
        row.putShort("lvl", (short) 7);
        row.putString("qa:variant", "custom");
        StackData.getOrCreateTag(paper).put(ItemEnchantments.ENTRY, row);
        return paper;
    }

    private static String key(GameTestHelper h, LivingEntity target) {
        var entries = LivingEnchantments.entries(target);
        h.assertTrue(entries.size() == 1 && entries.get(0).kind() == OpenTraitSeverScreenPacket.KIND_SELF_BORROWED
                        && LivingEnchantments.active(target).equals(Map.of(com.abovethememe.port.Port.enchantments().getHolderOrThrow(Enchantments.SHARPNESS).value(), 7)),
                "Lost the installed enchantment or changed its level");
        return entries.get(0).keyId();
    }

    private static void cutSelf(ServerPlayer owner, int action, String key) {
        owner.setItemInHand(MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        var request = new SeverTraitRequestPacket(OpenTraitSeverScreenPacket.MODE_SELF, owner.getId(),
                BlockPos.ZERO, action, 0, key, 0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(owner, request);
    }

    @GameTest(template = "arena", batch = "knife_living_enchantments")
    public static void respawnPreservesOneGrantAndRejectsDuplicateAndStaleRequests(GameTestHelper h) {
        var before = player(h, GameType.SURVIVAL);
        var first = paper();
        before.setItemInHand(MAIN_HAND, first);
        h.assertTrue(first.use(h.getLevel(), before, MAIN_HAND).getResult().consumesAction() && first.isEmpty(),
                "Survival self-grant did not spend one sheet");
        var id = key(h, before);
        var duplicate = JsonTraitPaperItem.createItemEnchantPaper("minecraft:sharpness", 8, "Other");
        before.setItemInHand(MAIN_HAND, duplicate);
        duplicate.use(h.getLevel(), before, MAIN_HAND);
        h.assertTrue(duplicate.getCount() == 1 && id.equals(key(h, before)), "Duplicate grant replaced or ate a sheet");

        var after = player(h, GameType.SURVIVAL);
        LivingEnchantments.clonePlayer(new PlayerEvent.Clone(after, before, true));
        h.assertTrue(LivingEnchantments.active(before).isEmpty() && id.equals(key(h, after)),
                "Death duplicated or discarded an enchantment");
        cutSelf(after, SeverTraitRequestPacket.ACTION_SELF_BORROWED, id);
        cutSelf(after, SeverTraitRequestPacket.ACTION_SELF_BORROWED, id);
        var back = after.getInventory().removeItemNoUpdate(1);
        h.assertTrue(LivingEnchantments.active(after).isEmpty() && back.getCount() == 1
                        && ItemStack.isSameItemSameComponents(paper(), back)
                        && after.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 0,
                "Repeated cut duplicated the grant or changed the original paper data");

        after.setItemInHand(MAIN_HAND, back);
        back.use(h.getLevel(), after, MAIN_HAND);
        h.assertTrue(back.isEmpty() && !id.equals(key(h, after)), "Reinstallation failed or reused an old token");
        cutSelf(after, SeverTraitRequestPacket.ACTION_SELF_BORROWED, id);
        h.assertTrue(!LivingEnchantments.active(after).isEmpty()
                        && after.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 0,
                "A stale request removed a newly installed grant");
        cutSelf(after, SeverTraitRequestPacket.ACTION_PEEL_ALL_SELF, "");
        h.assertTrue(LivingEnchantments.active(after).isEmpty()
                        && after.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1,
                "Peel-all did not return exactly one enchantment");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_living_enchantments")
    public static void mobSaveAndReloadRemembersWhoActuallySpentAPaper(GameTestHelper h) {
        var level = h.getLevel();
        for (var mode : new GameType[]{GameType.SURVIVAL, GameType.CREATIVE}) {
            var actor = player(h, mode);
            var target = EntityType.COW.create(level);
            var sheet = paper();
            actor.setItemInHand(MAIN_HAND, sheet);
            h.assertTrue(sheet.interactLivingEntity(actor, target, MAIN_HAND).consumesAction()
                            && sheet.getCount() == (mode == GameType.SURVIVAL ? 0 : 1),
                    "Incorrect sheet cost when granting to a mob");
            var id = key(h, target);
            var restored = EntityType.COW.create(level);
            restored.load(target.saveWithoutId(new CompoundTag()));
            h.assertTrue(id.equals(key(h, restored)), "Entity save/reload lost the grant");
            var cutter = player(h, GameType.SURVIVAL);
            ConceptKnifeDispatcher.severBorrowedTrait(level, cutter, restored, id);
            ConceptKnifeDispatcher.severBorrowedTrait(level, cutter, restored, id);
            h.assertTrue(LivingEnchantments.entries(restored).isEmpty() && LivingEnchantments.active(restored).isEmpty()
                            && cutter.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())
                            == (mode == GameType.SURVIVAL ? 1 : 0),
                    "Creative installation yielded a paper or survival return count was wrong");
        }
        h.succeed();
    }
}
