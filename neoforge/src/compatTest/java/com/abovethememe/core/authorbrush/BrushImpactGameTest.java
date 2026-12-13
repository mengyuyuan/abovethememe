package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.UUID;

/** Capture the exact phase-21 packets before nearby-player distribution, which skips FakePlayers. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushImpactGameTest {
    private static ServerPlayer author(GameTestHelper h) {
        var actor = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "BrushImpactQA"));
        var start = h.absolutePos(new BlockPos(2, 2, 2));
        actor.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0f, 0f);
        actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        actor.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.PAPER));
        return actor;
    }

    private static void hit(LivingEntity victim, SmallFireball shot, ServerPlayer owner, float damage) {
        var source = owner.serverLevel().damageSources().fireball(shot, owner);
        Port.post(NeoForge.EVENT_BUS, new LivingDamageEvent.Pre(victim, new net.neoforged.neoforge.common.damagesource.DamageContainer(source, damage)));
    }

    @GameTest(template = "arena", batch = "brush_impacts_isolated", timeoutTicks = 80)
    public static void brushReplayTracksRealImpactsAndExpires(GameTestHelper h) {
        // Queries cannot see newly spawned projectiles until the launch and
        // target chunks are entity-ticking. Wait before the single real cast.
        for (int x : new int[]{2,4}) for (int z : new int[]{2,5}) {
            if (!h.getLevel().isPositionEntityTicking(h.absolutePos(new BlockPos(x,2,z)))) {
                h.runAfterDelay(1, () -> brushReplayTracksRealImpactsAndExpires(h));
                return;
            }
        }
        var level = h.getLevel();
        var actor = author(h);
        int now = level.getServer().getTickCount();
        var packets = new ArrayList<AuthorCalligraphyVfxPacket>();
        BrushImprint.ImpactSink collect = (world, packet) -> packets.add(packet);
        var source = h.spawnWithNoFreeWill(EntityType.BLAZE, 4, 2, 5);
        var first = h.spawnWithNoFreeWill(EntityType.COW, 2, 2, 5);
        var second = h.spawnWithNoFreeWill(EntityType.COW, 3, 2, 5);
        try {
            h.assertTrue(!BrushImprint.replay(actor, true, collect) && packets.isEmpty(),
                    "Missing imprint must not announce a cast");
            h.assertTrue(BrushImprint.study(actor, source) && BrushImprint.replay(actor, true, collect),
                    "A studied blaze must launch a real volley");
            var shots = level.getEntitiesOfClass(SmallFireball.class, actor.getBoundingBox().inflate(4),
                    shot -> shot.getOwner() == actor);
            h.assertTrue(shots.size() == 3, "Expected three real blaze shots");
            h.assertTrue(packets.size() == 1 && packets.get(0).targetEntityId() == -1,
                    "Launch must not claim the entity under the crosshair was hit");
            var launch = packets.get(0);
            Vec3 expected = actor.getEyePosition().add(actor.getLookAngle().normalize().scale(2.15));
            h.assertTrue(expected.distanceToSqr(launch.x(), launch.y(), launch.z()) < 1e-6,
                    "A launch without a hit belongs just in front of the brush");
            h.assertTrue(!BrushImprint.replay(actor, true, collect) && packets.size() == 1,
                    "A cooldown failure must not emit another packet");
            hit(first, shots.get(0), actor, 0);
            hit(first, new SmallFireball(level,actor,new net.minecraft.world.phys.Vec3(0,0,1)), actor, 2);
            h.assertTrue(packets.size() == 1, "Zero damage and unrelated player fireballs cannot create a replay hit");
            hit(first, shots.get(0), actor, 2);
            hit(first, shots.get(1), actor, 2);
            h.assertTrue(packets.size() == 2, "Repeated hits of the same volley must share one target glyph");
            var hit = packets.get(1);
            h.assertTrue(hit.phase() == AuthorCalligraphyVfxPacket.PHASE_IMPRINT_IMPACT
                    && hit.targetEntityId() == first.getId() && hit.casterUuid().equals(actor.getUUID())
                    && "摹".equals(hit.customText()) && hit.durationTicks() == 26
                    && first.getBoundingBox().getCenter().distanceToSqr(hit.x(), hit.y(), hit.z()) < 1e-6,
                    "Confirmed replay packet must use the real target center, owner and glyph");
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                AuthorCalligraphyVfxPacket.encode(hit, buffer);
                h.assertTrue(hit.equals(AuthorCalligraphyVfxPacket.decode(buffer)) && !buffer.isReadable(),
                        "The existing packet layout must round-trip the new phase exactly");
            } finally {
                buffer.release();
            }
            BrushImprint.expireShots(now + 199);
            hit(second, shots.get(2), actor, 2);
            h.assertTrue(packets.size() == 3 && packets.get(2).targetEntityId() == second.getId(),
                    "A different target in the same volley is eligible through tick 199");
            BrushImprint.expireShots(now + 200);
            hit(source, shots.get(2), actor, 2);
            h.assertTrue(packets.size() == 3, "Expiry must discard the entire volley at tick 200");
            h.succeed();
        } finally {
            for (var shot : level.getEntitiesOfClass(SmallFireball.class, actor.getBoundingBox().inflate(4),
                    shot -> shot.getOwner() == actor)) shot.discard();
            BrushImprint.expireShots(now + 200);
            source.discard();
            first.discard();
            second.discard();
            actor.getInventory().clearContent();
        }
    }

    @GameTest(template = "arena", batch = "brush_impacts_isolated", timeoutTicks = 80)
    public static void brushStatusImpactRequiresSuccessfulChange(GameTestHelper h) {
        var actor = author(h);
        var source = h.spawnWithNoFreeWill(EntityType.SHEEP, 4, 2, 4);
        var packets = new ArrayList<AuthorCalligraphyVfxPacket>();
        BrushImprint.ImpactSink collect = (world, packet) -> packets.add(packet);
        try {
            for (var effect : java.util.List.of(MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST)) {
                source.addEffect(new MobEffectInstance(effect, 100, 0));
                actor.addEffect(new MobEffectInstance(effect, 400, 2));
            }
            h.assertTrue(BrushImprint.study(actor, source), "Expected an effects-only study");
            h.assertTrue(!BrushImprint.replay(actor, true, collect) && packets.isEmpty(),
                    "An unchanged stronger buff cannot produce an impact");
            actor.removeAllEffects();
            h.assertTrue(BrushImprint.replay(actor, true, collect) && packets.size() == 1
                    && actor.hasEffect(MobEffects.MOVEMENT_SPEED) && actor.hasEffect(MobEffects.DAMAGE_BOOST),
                    "Two successful buffs for one recipient must share one impact");
            h.assertTrue("赋".equals(packets.get(0).customText()) && packets.get(0).targetEntityId() == actor.getId(),
                    "A self-buff must place the glyph on its recipient");
            h.succeed();
        } finally {
            actor.removeAllEffects();
            actor.getInventory().clearContent();
            source.discard();
        }
    }
}
