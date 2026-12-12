package com.abovethememe.client.render;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.BorrowedArmorPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Client-only appearances. Renderers and inventories never share an equipped stack. */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class BorrowedArmorLayers {
    private BorrowedArmorLayers() {}

    private record Pending(BorrowedArmorPacket packet, long until) {}
    private static final Map<LivingEntity, List<ItemStack>> WORN = new IdentityHashMap<>();
    private static final Map<UUID, Pending> PENDING = new LinkedHashMap<>();
    private static long clock;

    public static void receive(BorrowedArmorPacket packet) {
        PENDING.remove(packet.uuid());
        if (apply(packet) || packet.empty()) return;
        // StartTracking may run before the client's entity spawn has completed.
        if (PENDING.size() >= 512) PENDING.remove(PENDING.keySet().iterator().next());
        PENDING.put(packet.uuid(), new Pending(packet, clock + 100));
    }

    private static boolean apply(BorrowedArmorPacket packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) return false;
        var entity = level.getEntity(packet.id());
        if (entity == null) return false;
        if (!(entity instanceof LivingEntity owner) || !owner.getUUID().equals(packet.uuid())) return true;
        if (packet.empty()) WORN.remove(owner);
        else WORN.put(owner, packet.armor());
        return true;
    }

    public static ItemStack visible(LivingEntity owner, EquipmentSlot slot, ItemStack actual) {
        if (!actual.isEmpty()) return actual;
        var pieces = WORN.get(owner);
        if (pieces == null) return actual;
        return switch (slot) {
            case HEAD -> pieces.get(0);
            case CHEST -> pieces.get(1);
            case LEGS -> pieces.get(2);
            case FEET -> pieces.get(3);
            default -> actual;
        };
    }

    @SubscribeEvent
    public static void retry(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        clock++;
        if (!PENDING.isEmpty()) PENDING.values().removeIf(p -> clock >= p.until || apply(p.packet));
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) return;
        var entity = event.getEntity();
        WORN.remove(entity);
        var pending = PENDING.get(entity.getUUID());
        if (pending != null && pending.packet.id() == entity.getId()
                && pending.packet.dimension().equals(entity.level().dimension().location())) PENDING.remove(entity.getUUID());
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) return;
        WORN.keySet().removeIf(owner -> owner.level() == event.getLevel());
        if (event.getLevel() instanceof net.minecraft.world.level.Level level)
            PENDING.values().removeIf(p -> p.packet.dimension().equals(level.dimension().location()));
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        WORN.clear();
        PENDING.clear();
    }
}
