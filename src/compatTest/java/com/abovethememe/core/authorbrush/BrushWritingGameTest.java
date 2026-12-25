package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityImpl;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushWritingGameTest {
    @GameTest(template = "arena", batch = "brush_writing")
    public static void playerValuesCanBeRaisedAndReset(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "BrushWriteQA"));
        SceneBody.revise(player, player, Map.of("生命", "10000", "跳跃", "40", "交互距离", "96",
                "实体交互距离", "80", "体型", "20", "护甲", "120"));
        h.assertTrue(player.getHealth() == 10000 && player.getMaxHealth() == 10000, "Life should raise its ceiling");
        h.assertTrue(WrittenMotion.scale(player) == 20 && player.getAttributeValue(WrittenMotion.JUMP) == 40, "Motion");
        h.assertTrue(player.getAttributeValue(ForgeMod.BLOCK_REACH.get()) == 96
                && player.getAttributeValue(ForgeMod.ENTITY_REACH.get()) == 80, "Explicit reach should take precedence");
        var armor = player.getAttribute(Attributes.ARMOR);
        h.assertTrue(armor.getValue() == 120 && QuillPort.written(armor), "Only the edited attribute can exceed its range");
        SceneBody.revise(player, player, Map.of("生命", "75/120", "体型", "1", "护甲", "0"));
        h.assertTrue(player.getHealth() == 75 && player.getMaxHealth() == 120, "Current and maximum must be distinct");
        h.assertTrue(!QuillPort.written(armor) && WrittenMotion.scale(player) == 1, "Normal limits should return");
        SceneBody.revise(player, player, Map.of("生命上限", "20"));
        h.assertTrue(player.getHealth() == 20 && player.getMaxHealth() == 20, "Shrinking the maximum must clamp current life");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "brush_writing")
    public static void writtenBasesSurviveReplacementWithoutCapturingBonuses(GameTestHelper h) {
        var old = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "BrushOldQA"));
        var fresh = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "BrushNewQA"));
        SceneBody.revise(old, old, Map.of("生命", "4096", "护甲", "90", "速度", "0.18", "体型", "1.25", "攻击力", "21"));
        old.getAttribute(Attributes.LUCK).setBaseValue(11);
        old.setHealth(1);
        WrittenAttributes.copy(old, fresh);
        h.assertTrue(fresh.getMaxHealth() == 4096 && fresh.getHealth() != 1, "Copy the raised limit, not the last wound");
        h.assertTrue(fresh.getAttributeValue(Attributes.ARMOR) == 90 && WrittenMotion.scale(fresh) == 1.25,
                "The range marker and the written scale must survive");
        h.assertTrue(fresh.getAttributeValue(Attributes.ATTACK_DAMAGE) == 21 && fresh.getAttributeValue(Attributes.LUCK) == 0,
                "Restore only authored bases, including values inside the vanilla range");
        h.assertTrue(Math.abs(fresh.getAbilities().getWalkingSpeed() - 0.18) < 0.0001, "Retain movement beyond the next tick");
        SceneBody.revise(fresh, fresh, Map.of("护甲", "1"));
        WrittenAttributes.copy(fresh, old);
        h.assertTrue(old.getAttributeValue(Attributes.ARMOR) == 1 && !QuillPort.written(old.getAttribute(Attributes.ARMOR)),
                "A later edit wins and removes the previous range marker");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "brush_writing")
    public static void skillRatesTravelFromPaperAndStayIndependent(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "SkillInkQA"));
        String sonic = "warden_sonic|minecraft:warden|监守者穿墙音爆";
        String roar = "ravager_roar|minecraft:ravager|劫掠兽震地咆哮";
        var original = JsonTraitPaperItem.createNativeSkillPaper(sonic, "监守者");
        var paper = SceneMatter.item(player, original, Map.of("技能倍率", "2.5倍"));
        h.assertTrue(SceneMatter.itemWords(original).contains("技能倍率=1") && SceneMatter.itemWords(paper).contains("技能倍率=2.5"),
                "An edit must not mutate the original stack");
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(), player, paper);
        JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(), player, JsonTraitPaperItem.createNativeSkillPaper(roar, "劫掠兽"));
        h.assertTrue(SceneBody.words(player).contains("技能倍率·监守者穿墙音爆=2.5"), "Carry the paper's multiplier onto the player");
        SceneBody.revise(player, player, Map.of("技能倍率·监守者穿墙音爆", "3", "技能倍率·劫掠兽震地咆哮", "50%"));
        boolean refused = false;
        try {
            SceneBody.revise(player, player, Map.of("技能倍率", "2"));
        } catch (InkSentence.Mistake ambiguous) {
            refused = true;
        }
        h.assertTrue(refused, "An ambiguous multiplier must never change multiple skills");
        var copy = new SeveredCapabilityImpl();
        copy.copyFrom(SeveredCapabilityProvider.get(player).orElseThrow());
        h.assertTrue(copy.skillMultiplier(sonic) == 3 && copy.skillMultiplier(roar) == 0.5, "Serialize each rate with its own skill");
        copy.removeBorrowedActiveSkill(sonic);
        copy.addBorrowedActiveSkill(sonic);
        h.assertTrue(copy.skillMultiplier(sonic) == 1 && copy.skillMultiplier(roar) == 0.5, "No stale value after a fresh graft");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "brush_writing")
    public static void replenishCountsAndRestoreOriginalState(GameTestHelper h) {
        var level = h.getLevel();
        var data = AuthorManuscriptWorldData.get(level.getServer());
        var dim = level.dimension().location().toString();
        var wood = h.absolutePos(new BlockPos(2, 2, 2));
        var box = h.absolutePos(new BlockPos(4, 2, 2));
        var state = Blocks.BIRCH_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        String mode = AuthorBlockAnnotationManager.MODE_INFINITE_CONTAINER;
        try {
            level.setBlockAndUpdate(wood, state);
            var log = AuthorBlockAnnotationManager.annotateBlock(level, wood, mode, "", null);
            level.destroyBlock(wood, false);
            AuthorRestock.tick(level, data, AuthorManuscriptWorldData.BlockAnnotation.fromTag(log.toTag()));
            h.assertTrue(level.getBlockState(wood).equals(state), "Restore the horizontal log from its saved state");
            level.setBlockAndUpdate(wood, Blocks.STONE.defaultBlockState());
            AuthorRestock.tick(level, data, log);
            h.assertTrue(level.getBlockState(wood).is(Blocks.STONE), "Do not overwrite a replacement");

            level.setBlockAndUpdate(box, Blocks.BARREL.defaultBlockState());
            var slots = (Container) level.getBlockEntity(box);
            slots.setItem(0, new ItemStack(Items.DIAMOND, 48));
            slots.setItem(1, new ItemStack(Items.APPLE, 8));
            slots.setItem(2, new ItemStack(Items.APPLE, 8));
            var stock = AuthorBlockAnnotationManager.annotateBlock(level, box, mode, "", null);
            slots.removeItem(0, 17);
            slots.setItem(1, new ItemStack(Items.CARROT, 3));
            slots.setItem(2, new ItemStack(Items.APPLE, 16));
            AuthorRestock.tick(level, data, AuthorManuscriptWorldData.BlockAnnotation.fromTag(stock.toTag()));
            h.assertTrue(slots.getItem(0).getCount() == 48, "Restore partial stacks");
            h.assertTrue(slots.getItem(1).is(Items.CARROT) && slots.getItem(1).getCount() == 3, "Keep replacements");
            h.assertTrue(slots.getItem(2).getCount() == 16, "Keep additional stock");
        } finally {
            data.removeBlockAnnotation(dim, wood);
            data.removeBlockAnnotation(dim, box);
        }
        h.succeed();
    }
}
