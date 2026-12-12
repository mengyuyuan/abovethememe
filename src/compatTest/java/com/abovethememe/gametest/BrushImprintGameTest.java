package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorBrushEvents;
import com.abovethememe.core.authorbrush.AuthorCausalityEngine;
import com.abovethememe.core.authorbrush.BrushImprint;
import com.abovethememe.core.authorbrush.StoryDirectorScheduler;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorRealityWorldData;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushImprintGameTest {
    private static ServerPlayer author(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "BrushImprint"));
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        return player;
    }

    @GameTest(template = "arena", batch = "brush_imprint_isolated", timeoutTicks = 100)
    public static void brushRecordsRealSporeSkillAndReplaysWithPaper(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer actor = author(h);
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse("spore:spitter"));
        Entity source = type == null ? null : type.create(level);
        try {
            h.assertTrue(source instanceof LivingEntity, "Spore spitter must be loaded");
            source.moveTo(actor.getX(), actor.getY(), actor.getZ() + 3);
            LivingEntity spitter = (LivingEntity) source;
            spitter.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 800, 2));
            AuthorBrushEvents.handleBrushSweep(actor, spitter);
            String codex = WorldCodexEngine.renderChapter(level, actor, 1, null, null);
            h.assertTrue(codex.contains("spore:spitter"), "Sweep must remember the real source type");
            h.assertTrue(!BrushImprint.paperMode(actor, InteractionHand.MAIN_HAND), "Plain brush still invokes the chosen glyph");
            actor.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.PAPER));
            h.assertTrue(BrushImprint.paperMode(actor, InteractionHand.MAIN_HAND), "Paper must enable replay");
            h.assertTrue(BrushImprint.replay(actor, true), "Imprinted Spore skill must cast using the native skill engine");
            h.assertTrue(actor.getPersistentData().getLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN) > level.getGameTime(),
                    "Replaying must use the shared skill cooldown");
            var playerState = AuthorRealityWorldData.get(level.getServer()).getOrCreatePlayerState(actor.getUUID());
            int tension = playerState.getTension();
            h.assertTrue(!BrushImprint.replay(actor, true), "No immediate double cast");
            StoryDirectorScheduler.enqueueStory(actor, "复写招式");
            h.assertTrue(playerState.getTension() == tension, "Cooldown rejection must not charge tension twice");
            h.assertTrue(actor.getOffhandItem().getCount() == 1, "Paper is a mode switch");
            StoryDirectorScheduler.enqueueStory(actor, "给我复写增益");
            MobEffectInstance buff = actor.getEffect(MobEffects.MOVEMENT_SPEED);
            h.assertTrue(buff != null && buff.getAmplifier() == 2 && buff.getDuration() == 800,
                    "Replayed positive effects must preserve potency and duration");
            h.succeed();
        } finally {
            if (source != null) source.discard();
            actor.removeAllEffects();
            actor.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", batch = "brush_imprint_isolated", timeoutTicks = 100)
    public static void brushStatusLawFiltersAndRestoresSpawnRule(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var server = level.getServer();
        var actor = author(h);
        var laws = AuthorManuscriptWorldData.get(server);
        var reality = AuthorRealityWorldData.get(server);
        boolean prior = reality.isSpawnNamespaceBlocked("spore");
        var rule = AuthorCausalityEngine.addRule(server, "BrushConvert", "PLAYER_HARMFUL_EFFECT",
                "minecraft:poison", "REPLACE_EFFECT", "minecraft:regeneration");
        try {
            actor.addEffect(new MobEffectInstance(MobEffects.POISON, 200, 1));
            h.assertTrue(!actor.hasEffect(MobEffects.POISON) && actor.hasEffect(MobEffects.REGENERATION),
                    "Negative status must be substituted through Forge rules");
            StoryDirectorScheduler.enqueueStory(actor, "给我施加状态 minecraft:speed 2级 30秒");
            var speed = actor.getEffect(MobEffects.MOVEMENT_SPEED);
            h.assertTrue(speed != null && speed.getDuration() == 600 && speed.getAmplifier() == 1,
                    "Explicit registry status must use seconds and human-readable tier");
            StoryDirectorScheduler.enqueueStory(actor, "清除我的状态 minecraft:speed");
            h.assertTrue(!actor.hasEffect(MobEffects.MOVEMENT_SPEED) && actor.hasEffect(MobEffects.REGENERATION),
                    "Removing one status must leave others intact");
            StoryDirectorScheduler.enqueueStory(actor, "从此模组 spore 不再生成");
            h.assertTrue(reality.isSpawnNamespaceBlocked("spore"), "Block only requested namespace");
            StoryDirectorScheduler.enqueueStory(actor, "模组 spore 恢复生成");
            h.assertTrue(!reality.isSpawnNamespaceBlocked("spore"), "Restore requested namespace");
            var state = reality.getOrCreatePlayerState(actor.getUUID());
            int beforeFailure = state.getTension();
            boolean allBefore = reality.isSpawnNamespaceBlocked("all_hostile");
            StoryDirectorScheduler.enqueueStory(actor, "给我施加状态 absent_mod_qa:unavailable");
            StoryDirectorScheduler.enqueueStory(actor, "从此模组 absent_mod_qa 不再生成");
            h.assertTrue(!reality.isSpawnNamespaceBlocked("absent_mod_qa") && allBefore == reality.isSpawnNamespaceBlocked("all_hostile"),
                    "An unknown namespace must not expand into a global block");
            h.assertTrue(state.getTension() == beforeFailure, "Unknown mods must not charge narrative tension");
            actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            StoryDirectorScheduler.enqueueStory(actor, "给我施加状态 minecraft:speed");
            h.assertTrue(!actor.hasEffect(MobEffects.MOVEMENT_SPEED) && state.getTension() == beforeFailure,
                    "Adaptive story actions must require the brush at execution time");
            h.succeed();
        } finally {
            reality.setSpawnNamespaceBlocked("spore", prior);
            laws.removeCausalityRule(rule.id());
            actor.removeAllEffects();
            actor.getInventory().clearContent();
        }
    }
}
