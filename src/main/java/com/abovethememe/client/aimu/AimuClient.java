package com.abovethememe.client.aimu;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.network.AimuPacket;
import com.abovethememe.item.ContainmentBoxItem;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Client-local observations. A pose snapshot alone never restarts the impact or the double beat. */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class AimuClient {
    private AimuClient() {}

    // Entity.equals compares numeric ids, which can repeat on respawn or a dimension swap.
    private static final Map<LivingEntity, Signal> marks = new IdentityHashMap<>();
    private static final Map<Integer, Pending> pending = new LinkedHashMap<>();
    private static long clock;

    private record Pending(AimuPacket packet, long arrival, long impact) {}
    record Signal(boolean worn, boolean intact, boolean active, int beats, long impact) {
        float sinceHit(float partial) {
            return (clock - impact) + partial;
        }

        float pulse(float partial) {
            if (!active) return 0;
            int interval = 22 - beats * 3;
            float age = (clock - impact) % interval + partial;
            return bump(age, 1.6f, 1.6f) + .64f * bump(age, 5.6f, 2.1f);
        }

        private static float bump(float age, float peak, float width) {
            float t = (age - peak) / width;
            return Math.abs(t) >= 1 ? 0 : (1 - t*t) * (1 - t*t);
        }
    }

    public static void accept(AimuPacket packet) {
        int id = packet.entityId();
        var old = pending.remove(id);
        long queuedImpact = old != null && packet.uuid().equals(old.packet().uuid()) ? old.impact() : -100;
        var mc = Minecraft.getInstance();
        var entity = mc.level == null ? null : mc.level.getEntity(id);
        if (entity instanceof LivingEntity living && !living.isRemoved() && packet.uuid().equals(living.getUUID())) {
            var previous = marks.get(living);
            long last = previous == null ? queuedImpact : previous.impact();
            put(living, packet, packet.impact() ? clock : last);
        } else if (packet.worn() || packet.active()) {
            // Forge start-tracking can precede the vanilla add-entity packet.
            if (pending.size() >= 256) pending.remove(pending.keySet().iterator().next());
            pending.put(id, new Pending(packet, clock, packet.impact() ? clock : queuedImpact));
        }
    }

    private static void put(LivingEntity entity, AimuPacket p, long last) {
        if (p.worn() || p.active()) marks.put(entity, new Signal(p.worn(), p.intact(), p.active(), p.beats(), p.active() ? last : -100));
        else marks.remove(entity);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        clock++;
        if (clock % 60 == 0 && !marks.isEmpty()) {
            marks.keySet().removeIf(entity -> entity.isRemoved() || entity.level() != mc.level);
        }
        if (mc.level == null || pending.isEmpty()) return;
        var iter = pending.values().iterator();
        while (iter.hasNext()) {
            Pending item = iter.next();
            var p = item.packet();
            if (clock - item.arrival() > 60) {
                iter.remove();
            } else if (mc.level.getEntity(p.entityId()) instanceof LivingEntity living
                    && p.uuid().equals(living.getUUID()) && !living.isRemoved()) {
                put(living, p, item.impact());
                iter.remove();
            }
        }
    }

    @SubscribeEvent public static void left(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide) {
            marks.remove(event.getEntity());
            com.abovethememe.client.egg.EggMouth.forget(event.getEntity());
        }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void clear() {
        com.abovethememe.client.egg.EggMouth.clear();
        marks.clear();
        pending.clear();
        clock = 0;
    }

    /** A real decal is visible to everyone. A borrowed trait has no physical backing. */
    static Signal visibleMark(LivingEntity owner) {
        Signal s = marks.get(owner);
        return s != null && (s.worn() || ConceptSight.canSee(Minecraft.getInstance().player)) ? s : null;
    }

    // Consume the click on the client as well. A refused extraction must not turn into
    // a second use-in-air packet that opens the box or peels the holder's own patch.
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void targetWornPatch(PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide || !(event.getTarget() instanceof LivingEntity host)
                || !(event.getItemStack().getItem() instanceof ContainmentBoxItem)
                || ContainmentBoxItem.isSealed(event.getItemStack())) return;
        var mark=marks.get(host);
        if (mark!=null && mark.worn()) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    public static boolean invertedView() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getCameraEntity() != mc.player || !mc.options.getCameraType().isFirstPerson()
                || !mc.player.isAlive() || mc.player.isSpectator()) return false;
        Signal s = marks.get(mc.player);
        return s != null && s.active();
    }

    @SubscribeEvent
    public static void vignette(RenderGuiOverlayEvent.Post event) {
        if (!VanillaGuiOverlay.VIGNETTE.id().equals(event.getOverlay().id())
                || Minecraft.getInstance().options.hideGui || !invertedView()) return;
        Signal s = marks.get(Minecraft.getInstance().player);
        float t = event.getPartialTick();
        float age = s.sinceHit(t);
        if (age >= 18) return;
        float envelope = Mth.clamp(age * .85f, 0f, 1f) * (1f - (float)Mth.smoothstep(age / 18f));
        AimuVision.draw(event.getGuiGraphics(), age, s.pulse(t), envelope, s.beats());
    }
}
