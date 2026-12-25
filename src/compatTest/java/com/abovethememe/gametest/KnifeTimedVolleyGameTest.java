package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeTimedVolleyGameTest {
    private static ServerPlayer actor(GameTestHelper h, int x) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "WaveTest"));
        BlockPos pos = h.absolutePos(new BlockPos(x, 4, 5));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        return player;
    }

    private static List<Projectile> beams(ServerPlayer actor) {
        return actor.level().getEntitiesOfClass(Projectile.class, actor.getBoundingBox().inflate(5), shot ->
                shot.getOwner() == actor && ResourceLocation.tryParse("cataclysm:laser_beam")
                        .equals(ForgeRegistries.ENTITY_TYPES.getKey(shot.getType())));
    }

    private static float damage(Projectile shot) {
        try { return ((Number)shot.getClass().getMethod("getDamage").invoke(shot)).floatValue(); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static float fire(GameTestHelper h, ServerPlayer source, int remaining) {
        source.getUseItem().onUseTick(h.getLevel(), source, remaining);
        var beams = beams(source);
        h.assertTrue(beams.size() == 1, "Cataclysm must launch its own registered beam at " + remaining);
        float amount = damage(beams.get(0));
        beams.forEach(Projectile::discard);
        return amount;
    }

    private static void check(GameTestHelper h, ServerPlayer actor, int expected, float damage, String when) {
        var beams = beams(actor);
        h.assertTrue(beams.size() == expected, when + " expected " + expected + ", got " + beams.size());
        for (var beam : beams) {
            h.assertTrue(damage(beam) == damage, "Synced damage changed " + damage(beam) + " != " + damage);
            beam.discard();
        }
    }

    private static final class Timeline {
        final ServerPlayer actor;
        final long start;
        final List<Long> times = new java.util.ArrayList<>();
        final List<Float> values = new java.util.ArrayList<>();
        Timeline(ServerPlayer actor, long start) { this.actor = actor; this.start = start; }
        @SubscribeEvent public void emitted(EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof Projectile beam && beam.getOwner() == actor
                    && ResourceLocation.tryParse("cataclysm:laser_beam").equals(ForgeRegistries.ENTITY_TYPES.getKey(beam.getType()))) {
                times.add(actor.level().getGameTime() - start);
                values.add(damage(beam));
            }
        }
    }

    @GameTest(template = "arena", batch = "knife_timed_volley", timeoutTicks = 90)
    public static void cataclysmHeldUseKeepsTimedWavesAndStopsOnUnequip(GameTestHelper h) {
        var level = h.getLevel();
        var source = actor(h, 4);
        var learner = actor(h, 7);
        var second = actor(h, 10);
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse("cataclysm:laser_gatling"));
        h.assertTrue(item != null && item != Items.AIR, "Expected Cataclysm item");
        source.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item));
        source.startUsingItem(InteractionHand.OFF_HAND);
        h.assertTrue(source.getUseItem() == source.getOffhandItem(), "Must be a real continuous item use");
        float damage = fire(h, source, 70000);
        h.assertTrue(damage > 0, "Original damage missing");
        Timeline waves = new Timeline(learner, level.getGameTime() + 4);
        Timeline cancelled = new Timeline(second, level.getGameTime() + 4);
        h.runAfterDelay(2, () -> fire(h, source, 69998));
        h.runAfterDelay(4, () -> {
            fire(h, source, 69996);
            var cap = SeveredCapabilityProvider.get(source).orElseThrow();
            var row = DynamicModBehaviorSniffer.collectObservedEntries(source, cap).stream()
                    .filter(e -> e.keyId().startsWith("observed_volley|cataclysm:laser_beam|")).findFirst().orElseThrow();
            h.assertTrue(row.title().contains("×3"), "Incomplete timed sample " + row);
            ConceptKnifeDispatcher.handleTraitSeverRequest(source, new SeverTraitRequestPacket(
                    OpenTraitSeverScreenPacket.MODE_SELF, source.getId(), BlockPos.ZERO, row.kind(), row.traitBit(), row.keyId(), 0));
            ItemStack paper = source.getInventory().items.stream().filter(s -> s.getItem() instanceof JsonTraitPaperItem)
                    .findFirst().orElseThrow();
            String spec = paper.getTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
            // Food activates this volley when eaten. Use an ordinary non-food host for the held selector.
            ItemStack host = new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, paper), "Timed skill was not graftable");
            learner.setItemInHand(InteractionHand.OFF_HAND, ItemStack.of(host.save(new CompoundTag())));
            second.setItemInHand(InteractionHand.OFF_HAND, ItemStack.of(host.save(new CompoundTag())));
            MinecraftForge.EVENT_BUS.register(waves);
            MinecraftForge.EVENT_BUS.register(cancelled);
            NativeMobMechanicEngine.castActiveSkill(learner, false);
            NativeMobMechanicEngine.castActiveSkill(second, false);
            check(h, learner, 1, damage, "Initial wave");
            check(h, second, 1, damage, "Second host initial wave");
            second.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            h.assertTrue(!spec.isBlank(), "Missing skill");
        });
        h.runAfterDelay(5, () -> check(h, learner, 0, damage, "Gap"));
        h.runAfterDelay(6, () -> {
            source.getUseItem().onUseTick(level, source, 69994);
            h.assertTrue(beams(source).isEmpty(), "Original held cast not stopped on cut");
            source.stopUsingItem();
        });
        // Read the actual join timestamps, independent of GameTest/level tick phase ordering.
        h.runAfterDelay(10, () -> {
            MinecraftForge.EVENT_BUS.unregister(waves);
            MinecraftForge.EVENT_BUS.unregister(cancelled);
            h.assertTrue(waves.times.equals(List.of(0L, 2L, 4L)), "Unexpected launch times " + waves.times);
            h.assertTrue(waves.values.equals(List.of(damage, damage, damage)), "Synced values " + waves.values);
            h.assertTrue(cancelled.times.equals(List.of(0L)), "Unequipped emissions " + cancelled.times);
            beams(learner).forEach(Projectile::discard);
            beams(second).forEach(Projectile::discard);
            h.assertTrue(DynamicModBehaviorSniffer.observedVolley(learner).isBlank(), "Timed replay became a new source");
            AboveTheMemeMod.LOGGER.info("KNIFE_CHANNEL type=cataclysm:laser_beam releaseTicks=0/2/4 damage={} cut=true interruptedOnUnequip=true", damage);
            h.succeed();
        });
    }
}
