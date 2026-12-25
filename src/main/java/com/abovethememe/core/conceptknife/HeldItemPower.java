package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * A key press or automation pulse has no vanilla held button. Drive the item's own
 * use countdown on server ticks, borrowing the hand only inside each callback.
 * A normal held right click remains entirely under vanilla's use loop.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class HeldItemPower {
    private static final int MAX_ACTIVE = 64;
    private static final int MAX_FINITE_USE = 200;
    private static final int AUTO_RELEASE = 40;
    private static final Map<ServerLevel, Map<Object, HeldItemPower>> ACTIVE = new IdentityHashMap<>();
    private static final ThreadLocal<Binding> CARRIER = new ThreadLocal<>();

    record Binding(Object anchor, BooleanSupplier attached, Runnable changed) {}

    static boolean fromCarrier(Object anchor, @Nullable Player actor, CompoundTag tag,
                               BooleanSupplier attached, Runnable changed, BooleanSupplier cast) {
        if (BlockEssence.family(tag) == BlockEssence.MUSIC && BlockEssence.source(tag).getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock)
            return BlockJukeboxPower.fromCarrier(anchor, attached, cast);
        if (!ItemPowerActivation.isPower(tag)) return NativeGoalRun.fromCarrier(anchor, actor, tag, attached, cast);
        if (CARRIER.get() != null) return false;
        CARRIER.set(new Binding(anchor, attached, changed));
        try {
            return cast.getAsBoolean();
        } finally {
            CARRIER.remove();
        }
    }

    static Binding carrier(LivingEntity emitter) {
        Binding current = CARRIER.get();
        return current != null ? current : new Binding(emitter, emitter::isAlive, () -> {});
    }

    static boolean busy(ServerLevel level, Object anchor) {
        var map = ACTIVE.get(level);
        return map != null && map.containsKey(anchor);
    }

    static ItemStack channelItem(ServerLevel level, Object anchor, CompoundTag state) {
        var map = ACTIVE.get(level);
        var use = map == null ? null : map.get(anchor);
        return use != null && use.state == state && !use.advancing ? use.item : ItemStack.EMPTY;
    }

    static boolean channels(ServerLevel level, Object anchor, CompoundTag state) {
        var map = ACTIVE.get(level);
        var use = map == null ? null : map.get(anchor);
        return use != null && use.state == state;
    }

    private final ServerLevel level;
    private final Binding binding;
    private final LivingEntity caster;
    private final ServerPlayer user;
    private final CompoundTag state;
    private final CompoundTag entry;
    private final String param;
    private final Vec3 offset;
    private ItemStack item;
    private int remaining;
    private int steps;
    private int limit;
    private long lastTick;
    private boolean running;
    private boolean advancing;

    HeldItemPower(ServerLevel level, Binding binding, LivingEntity caster, ServerPlayer user,
                  CompoundTag state, CompoundTag entry, String param) {
        this.level = level;
        this.binding = binding;
        this.caster = caster;
        this.user = user;
        this.state = state;
        this.entry = entry;
        this.param = param;
        offset = binding.anchor instanceof Entity e ? caster.position().subtract(e.position()) : Vec3.ZERO;
    }

    boolean start(ItemStack stack) {
        if (stack.isEmpty() || user.getUseItem() != stack || user.getMainHandItem() != stack
                || user.getUseItemRemainingTicks() <= 0) return false;
        var runs = ACTIVE.computeIfAbsent(level, ignored -> new HashMap<>());
        if (runs.size() >= MAX_ACTIVE || runs.putIfAbsent(binding.anchor, this) != null) return false;
        item = stack;
        remaining = user.getUseItemRemainingTicks();
        limit = MAX_FINITE_USE;
        if (remaining > MAX_FINITE_USE) {
            int hold = user instanceof ItemPowerActivation.PowerUser
                    ? ObservedItemUse.automaticRelease(stack,AUTO_RELEASE,MAX_FINITE_USE) : AUTO_RELEASE;
            limit = Math.min(remaining, WeaponUseProfile.releaseAt(stack,hold));
        }
        lastTick = level.getGameTime();
        running = true;
        // Suspend, don't call stopUsingItem: that fires onStopUsing prematurely.
        ((BorrowedUseAccess) user).abovethememe$channel(ItemStack.EMPTY, 0);
        return true;
    }

    boolean running() { return running; }

    static boolean release(ServerPlayer player, String spec) {
        var runs = ACTIVE.get(player.serverLevel());
        HeldItemPower use = runs == null ? null : runs.get(player);
        if (use == null || use.advancing || !spec.startsWith("item_power_cast|" + use.param + "|")) return false;
        use.advance(true);
        return true;
    }

    private boolean valid() {
        if (!binding.attached.getAsBoolean() || caster.level() != level || !caster.isAlive() || caster.isSpectator()
                || user.isUsingItem() || item.isEmpty() || ItemPowerActivation.spent(state)) return false;
        if (binding.anchor instanceof Entity e && e != caster) {
            if (!e.isAlive() || e.level() != level || e.isRemoved()) return false;
            caster.setPos(e.position().add(offset));
        }
        if (!level.isLoaded(caster.blockPosition()) || WorldConceptHandler.isInsideActiveTimeStop(level, caster)
                || SeveredCapabilityProvider.get(caster).map(cap -> cap.getTimeFreezeTicks() > 0).orElse(false)) return false;
        if (user instanceof ItemPowerActivation.PowerUser proxy) {
            proxy.setPos(caster.getX(), caster.getEyeY() - proxy.getEyeHeight(), caster.getZ());
            proxy.tickCount++;
            proxy.getCooldowns().tick();
        }
        return true;
    }

    private void advance(boolean release) {
        if (!running || advancing) return;
        long now = level.getGameTime();
        if (!release && now == lastTick) return;
        advancing = true;
        try {
            if (now < lastTick || !valid()) {
                // Removing the source cancels without firing its release attack from a stale carrier.
                close();
                return;
            }
            lastTick = now;
            boolean end = release || steps >= limit;
            remaining = ItemPowerActivation.advance(user, state, entry, item, remaining, end);
            if (!binding.attached.getAsBoolean()) {
                close();
                return;
            }
            binding.changed.run();
            if (end || remaining <= 0 || ItemPowerActivation.spent(state)) {
                if (release && caster instanceof ServerPlayer player) ConceptSight.tell(player, Component.literal("已松手"), true);
                close();
            } else ++steps;
        } catch (RuntimeException | LinkageError error) {
            close();
            AboveTheMemeMod.LOGGER.debug("Interrupted borrowed item use {}", param, error);
        } finally {
            advancing = false;
        }
    }

    private void close() {
        if (!running) return;
        running = false;
        var runs = ACTIVE.get(level);
        if (runs != null) {
            runs.remove(binding.anchor, this);
            if (runs.isEmpty()) ACTIVE.remove(level);
        }
        if (user instanceof ItemPowerActivation.PowerUser) {
            user.getInventory().clearContent();
            user.discard();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var runs = ACTIVE.get(level);
        if (runs != null) for (HeldItemPower use : List.copyOf(runs.values())) use.advance(false);
    }

    private static void leave(Entity e) {
        if (e.level() instanceof ServerLevel level && ACTIVE.get(level) != null) {
            var run = ACTIVE.get(level).get(e);
            if (run != null) run.close();
        }
    }

    @SubscribeEvent public static void removed(EntityLeaveLevelEvent event) { leave(event.getEntity()); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { leave(event.getEntity()); }

    private static void clear(ServerLevel level) {
        var runs = ACTIVE.remove(level);
        if (runs != null) for (var use : runs.values()) use.close();
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) clear(level);
    }

    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        for (var level : List.copyOf(ACTIVE.keySet())) if (level.getServer() == event.getServer()) clear(level);
    }
}
