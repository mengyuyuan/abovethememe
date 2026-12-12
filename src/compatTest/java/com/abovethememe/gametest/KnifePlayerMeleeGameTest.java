package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ModMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.PlayerMeleeSkill;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlayerMeleeGameTest {
    public static final class MeleeProbe {
        private final ServerPlayer source;
        private final Mob first;
        private final Mob second;
        private final MobEffect effect;
        private boolean bareProxy;

        MeleeProbe(ServerPlayer source, Mob first, Mob second, MobEffect effect) {
            this.source = source;
            this.first = first;
            this.second = second;
            this.effect = effect;
        }

        @SubscribeEvent
        public void onHit(LivingHurtEvent event) {
            // Simulate an add-on that applies a registered mod effect only on the original player's punch.
            if (event.getEntity() == first && event.getSource().getDirectEntity() == source) {
                first.addEffect(new MobEffectInstance(effect, 178, 2), source);
            }
            if (event.getEntity() == second && event.getSource().getDirectEntity() instanceof FakePlayer proxy) {
                bareProxy = proxy != source && proxy.getInventory().isEmpty() && !proxy.isAddedToWorld();
            }
        }
    }

    private static ItemStack paper(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); ++i) {
            var item = player.getInventory().getItem(i);
            if (item.getItem() instanceof JsonTraitPaperItem && item.hasTag()
                    && item.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID).startsWith(PlayerMeleeSkill.TYPE + "|")) {
                return item;
            }
        }
        throw new AssertionError("Missing player melee paper");
    }

    @GameTest(template = "arena", batch = "knife_player_melee", timeoutTicks = 100)
    public static void transferActualPlayerAttackToPig(GameTestHelper h) {
        var level = h.getLevel();
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "MeleeSourceQA"));
        BlockPos p = h.absolutePos(new BlockPos(4, 2, 5));
        player.moveTo(p.getX() + .5, p.getY(), p.getZ() + .5, 0, 0);
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
        player.getAttribute(ForgeMod.ENTITY_REACH.get()).setBaseValue(3.5);
        var cap = SeveredCapabilityProvider.get(player).orElseThrow();
        var first = h.spawnWithNoFreeWill(EntityType.COW, 4, 2, 7);
        var denied = h.spawnWithNoFreeWill(EntityType.COW, 6, 2, 5);
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, 10, 2, 5);
        var second = h.spawnWithNoFreeWill(EntityType.COW, 12, 2, 5);
        var corrosion = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("spore:corrosion"));
        h.assertTrue(corrosion != null, "Spore corrosion is required");
        MeleeProbe probe = new MeleeProbe(player, first, second, corrosion);
        MinecraftForge.EVENT_BUS.register(probe);
        try {
            var options = ModMechanicInspector.collectModTraitEntries(player, cap);
            h.assertTrue(options.stream().noneMatch(e -> e.kind() == OpenTraitSeverScreenPacket.KIND_NATIVE_ON_HIT)
                            && options.stream().anyMatch(e -> PlayerMeleeSkill.KEY.equals(e.keyId())),
                    "Only the actual player attack should be advertised");
            h.assertTrue(!ModMechanicInspector.severNativeOnHit(level, player, cap, "minecraft:player", player),
                    "An obsolete native-hit menu must not create an unusable player paper");
            player.attack(first);
            h.assertTrue(first.getHealth() < first.getMaxHealth() && first.hasEffect(corrosion),
                    "The original player attack must work before severing");
            // Same player, victim and tick, but outside Player.attack.
            first.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 1), player);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 11));
            h.assertTrue(!ModMechanicInspector.severNativeActiveSkill(level, player, cap,
                    "player_melee|minecraft:player;999;1;4;20|forged", player), "Client-provided attack parameters were trusted");
            h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level, player, cap, PlayerMeleeSkill.KEY, player),
                    "Failed to freeze the player's unarmed base attributes");
            ItemStack paper = paper(player);
            String spec = paper.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
            h.assertTrue(spec.contains("spore:corrosion,178,2") && !spec.contains("weakness")
                            && !spec.contains("diamond") && !spec.contains(player.getUUID().toString()),
                    "Snapshot lost a real contact effect or included unrelated information");
            player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(10);
            player.attack(denied);
            h.assertTrue(denied.getHealth() == denied.getMaxHealth(), "Severed native attack still damages targets");
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, "snow_volley|minecraft:snow_golem|雪球"),
                    "Severing a punch must not disable other skills");
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, pig, paper);
            h.assertTrue(!NativeMobMechanicEngine.castSkillFromHost(level, pig, first, spec)
                            && !pig.getPersistentData().contains("abovethememe:mob_skill_cd"),
                    "An out-of-reach target must not consume cooldown");
            pig.setTarget(second);
            pig.tickCount = 20 + Math.floorMod(-pig.getId(), 10);
            NativeMobMechanicEngine.onLivingTickBioPassivesAndAllies(new LivingEvent.LivingTickEvent(pig));
            var status = second.getEffect(corrosion);
            h.assertTrue(probe.bareProxy && Math.abs(second.getMaxHealth() - second.getHealth() - 4f) < .01f,
                    "A fresh bare-handed player must deal exactly the frozen base damage");
            h.assertTrue(status != null && status.getDuration() == 178 && status.getAmplifier() == 2
                            && !second.hasEffect(MobEffects.WEAKNESS), "Incorrect contact effect on the new target");
            h.assertTrue(second.getLastHurtByMob() == pig && player.getMainHandItem().is(Items.DIAMOND_SWORD)
                            && player.getInventory().getItem(9).getCount() == 11, "Ownership or source inventory changed");
            h.succeed();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(probe);
            level.getEntitiesOfClass(Snowball.class, player.getBoundingBox().inflate(8),
                    shot -> shot.getOwner() == player).forEach(Snowball::discard);
            player.getInventory().clearContent();
            first.discard();
            denied.discard();
            pig.discard();
            second.discard();
        }
    }
}
