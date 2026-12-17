package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorElementalSpellManager;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ArcaneExecutionGameTest {
    private static final String AV = "com.luoee.arcanevortex.";
    private static final String PROTECTION = AV + "Mixin.Protection.";

    private static ServerPlayer player(GameTestHelper h, AtomicInteger deaths) {
        var level = h.getLevel();
        var p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "HaloQA"));
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                    private final io.netty.channel.embedded.EmbeddedChannel local = new io.netty.channel.embedded.EmbeddedChannel();
                    @Override public io.netty.channel.Channel channel() { return local; }
                }, p) {
            @Override public void send(Packet<?> packet) {
                if (packet instanceof ClientboundPlayerCombatKillPacket) deaths.incrementAndGet();
            }
            @Override public void send(Packet<?> packet, net.minecraft.network.PacketSendListener listener) {
                send(packet);
            }
        };
        p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 3, 4))));
        p.setGameMode(GameType.CREATIVE);
        return p;
    }

    private static void refreshProtection(ServerPlayer victim) throws ReflectiveOperationException {
        Class.forName(PROTECTION + "ProtectionEvents").getMethod("onPlayerTick", TickEvent.PlayerTickEvent.class)
                .invoke(null, new TickEvent.PlayerTickEvent(TickEvent.Phase.END, victim));
        Class.forName(PROTECTION + "ProtectionScrubber").getMethod("enforceFrame", Player.class).invoke(null, victim);
    }

    @GameTest(template="arena", batch="arcane_execution")
    public static void wingAndHaloCannotUndoExecution(GameTestHelper h) throws Exception {
        if (!ModList.get().isLoaded("arcanevortex")) {
            h.succeed();
            return;
        }
        // Keep the halo equipped while Arcane Vortex rescans the dead body.
        var keep = h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        boolean previous = keep.get();
        try {
            keep.set(true, h.getLevel().getServer());
            checkEquippedExecutions(h);
        } finally {
            keep.set(previous, h.getLevel().getServer());
        }
        h.succeed();
    }

    private static void checkEquippedExecutions(GameTestHelper h) throws Exception {
        var equipment = TagParser.parseTag("""
                {ArcaneVortexAccessories:{Inventory:{GridW:5,GridH:7,NextUid:2,Expanders:{"arcanevortex:wings":1,"arcanevortex:expansion":1},
                Slots:[{Type:"arcanevortex:expansion",N:0},{Type:"arcanevortex:expansion",N:1},
                       {Type:"arcanevortex:wings",N:0,Item:{id:"arcanevortex:aureate_wings",Count:1b}}],
                Grid:[{Uid:1,Item:{id:"arcanevortex:mega_halo",Count:1b},W:5,X:0,H:5,Y:1}]}}}
                """);
        var load = Class.forName(AV + "Content.Accessory.Core.AccessoryCapability")
                .getMethod("load", Player.class, CompoundTag.class);
        var attacker = player(h, new AtomicInteger());
        attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        attacker.setShiftKeyDown(true);
        for (String cause : new String[]{"blade", "brush", "meal", "lethal_hit"}) {
            var deaths = new AtomicInteger();
            var victim = player(h, deaths);
            if ("lethal_hit".equals(cause)) victim.setGameMode(GameType.SURVIVAL);
            load.invoke(null, victim, equipment.copy());
            refreshProtection(victim);
            h.assertTrue(ModMechanicSeverHandler.isArcaneProtectedPlayer(victim), "Inactive halo fixture");
            switch (cause) {
                case "blade" -> attacker.attack(victim);
                case "meal" -> DeathMeal.endLife(victim);
                case "lethal_hit" -> {
                    var source = victim.damageSources().genericKill();
                    ModMechanicSeverHandler.executeConceptBypassHit(victim, source, Float.MAX_VALUE,
                            () -> victim.hurt(source, Float.MAX_VALUE), true);
                }
                case "brush" -> {
                    var finish = AuthorElementalSpellManager.class.getDeclaredMethod("finishDissolvedEntity",
                            net.minecraft.server.level.ServerLevel.class, net.minecraft.world.entity.LivingEntity.class,
                            net.minecraft.world.damagesource.DamageSource.class);
                    finish.setAccessible(true);
                    finish.invoke(null, h.getLevel(), victim, victim.damageSources().magic());
                }
            }
            refreshProtection(victim);
            h.assertTrue(!victim.isAlive() && victim.getHealth() == 0 && deaths.get() == 1,
                    cause + " HP " + victim.getHealth() + ", death packets " + deaths.get());
            ModMechanicSeverHandler.onPlayerRespawnArcaneBridge(new PlayerEvent.PlayerRespawnEvent(victim, false));
            refreshProtection(victim);
            h.assertTrue(ModMechanicSeverHandler.isArcaneProtectedPlayer(victim), "Lost equipment after " + cause);
            AboveTheMemeMod.LOGGER.info("KNIFE_HALO_PASS cause={} deaths={}", cause, deaths.get());
        }
    }
}
