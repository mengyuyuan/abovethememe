package com.abovethememe.client.render;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.CurioApiBridge;
import com.abovethememe.core.conceptknife.CurioQueries;
import com.abovethememe.network.BorrowedCuriosPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;

import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.items.IItemHandler;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Client replicas never enter the physical Curios inventory. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class BorrowedCurioLayers {
    private static final Map<LivingEntity, Wear> WORN = new IdentityHashMap<>();
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Set<Item> WARNED = new HashSet<>();
    private static int clock;

    private record Pending(BorrowedCuriosPacket packet, int until) {}

    private static final class Wear {
        final List<Object> all;
        List<Object> active;

        Wear(List<Object> results) { all = active = List.copyOf(results); }

        // A change to a real slot and our snapshot can arrive in different packets.
        void refresh(LivingEntity owner) {
            List<Object> filtered = null;
            for (int i = 0; i < all.size(); i++) {
                var result = all.get(i);
                var stack = CurioApiBridge.stack(result);
                if (stack.isEmpty() || CurioQueries.physical(owner, stack)) {
                    if (filtered == null) filtered = new ArrayList<>(all.subList(0, i));
                } else if (filtered != null) filtered.add(result);
            }
            active = filtered == null ? all : List.copyOf(filtered);
        }
    }

    /** Called during capability initialization too. Never query a slot or item here. */
    public static List<Object> results(LivingEntity owner) {
        var wear = WORN.get(owner);
        return wear == null ? List.of() : wear.active;
    }

    public static void receive(BorrowedCuriosPacket packet) {
        if (!CurioApiBridge.available()) return;
        PENDING.remove(packet.uuid());
        if (!apply(packet) && !packet.entries().isEmpty()) {
            // StartTracking can arrive just before the matching entity spawn.
            PENDING.put(packet.uuid(), new Pending(packet, clock + 100));
        }
    }

    private static boolean apply(BorrowedCuriosPacket packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())
                || !(level.getEntity(packet.id()) instanceof LivingEntity owner)
                || !owner.getUUID().equals(packet.uuid())) return false;
        var slots = new ArrayList<>();
        for (var entry : packet.entries()) {
            var result = CurioApiBridge.create(owner, entry.identifier(), entry.index(), entry.stack());
            if (result != null) slots.add(result);
        }
        if (slots.isEmpty()) WORN.remove(owner);
        else {
            var wear = new Wear(slots);
            WORN.put(owner, wear);
            wear.refresh(owner);
        }
        return true;
    }

    @SubscribeEvent
    public static void retry(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        clock++;
        if (!PENDING.isEmpty()) PENDING.values().removeIf(p -> clock >= p.until || apply(p.packet));
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var owner = Port.living(event);
        if (!owner.level().isClientSide) return;
        var wear = WORN.get(owner);
        if (wear == null || !owner.isAlive()) return;
        wear.refresh(owner);
        for (var result : wear.active) CurioApiBridge.tick(result);
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) WORN.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        // SlotContext owns a strong wearer reference even after the world is discarded.
        if (event.getLevel().isClientSide()) WORN.keySet().removeIf(owner -> owner.level() == event.getLevel());
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        WORN.clear();
        PENDING.clear();
    }

    // Resolve the optional API only while installing a renderer. Registry entries
    // themselves are looked up at draw time, so resource reloads replace the models.
    private record Registry(Method lookup, Method render) {
        static final Registry INSTANCE = load();

        private static Registry load() {
            if (!CurioApiBridge.available()) return null;
            try {
                String api = "top.theillusivec4.curios.api.";
                return new Registry(
                        Class.forName(api + "client.CuriosRendererRegistry").getMethod("getRenderer", Item.class),
                        Class.forName(api + "client.ICurioRenderer").getMethod("render", ItemStack.class,
                                Class.forName(api + "SlotContext"), PoseStack.class, RenderLayerParent.class,
                                MultiBufferSource.class, int.class, float.class, float.class, float.class,
                                float.class, float.class, float.class));
            } catch (ReflectiveOperationException | LinkageError error) {
                AboveTheMemeMod.LOGGER.warn("Curios renderer API unavailable", error);
                return null;
            }
        }
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
    public static final class Layers {
        @SubscribeEvent
        public static void install(EntityRenderersEvent.AddLayers event) {
            if (Registry.INSTANCE == null) return;
            Set<LivingEntityRenderer<?, ?>> parents = Collections.newSetFromMap(new IdentityHashMap<>());
            for (var skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof LivingEntityRenderer<?, ?> parent) parents.add(parent);
            }
            for (var type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.stream().toList()) {
                if (event.getRenderer(type) instanceof LivingEntityRenderer<?, ?> parent
                        && parent.getModel() instanceof HumanoidModel<?>) parents.add(parent);
            }
            for (var parent : parents) attach(parent);
        }

        private static <T extends LivingEntity, M extends EntityModel<T>> void attach(LivingEntityRenderer<T, M> parent) {
            parent.addLayer(new NativeLayer<>(parent));
        }
    }

    @FunctionalInterface
    private interface Draw {
        void render(Object renderer, Object result, ItemStack stack) throws ReflectiveOperationException;
    }

    private static void draw(List<Object> slots, PoseStack pose, int hand, Draw call) {
        if (Registry.INSTANCE == null) return;
        for (var result : slots) {
            if (hand >= 0 && (CurioApiBridge.index(result) & 1) != hand) continue;
            var stack = CurioApiBridge.stack(result);
            if (stack.isEmpty()) continue;
            try {
                var registered = (Optional<?>) Registry.INSTANCE.lookup.invoke(null, stack.getItem());
                if (registered.isEmpty()) continue;
                pose.pushPose();
                try {
                    call.render(registered.get(), result, stack);
                } finally {
                    pose.popPose();
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                if (WARNED.add(stack.getItem())) {
                    AboveTheMemeMod.LOGGER.warn("Cannot render borrowed Curio {}", stack.getItem(), error);
                }
            }
        }
    }

    private static final class NativeLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
        private final RenderLayerParent<T, M> parent;

        NativeLayer(RenderLayerParent<T, M> parent) {
            super(parent);
            this.parent = parent;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T owner, float swing,
                           float amount, float partial, float age, float yaw, float pitch) {
            var slots = results(owner);
            if (slots.isEmpty()) return;
            draw(slots, pose, -1, (renderer, result, stack) -> Registry.INSTANCE.render.invoke(renderer,
                    stack, CurioApiBridge.context(result), pose, parent, buffers, light,
                    swing, amount, partial, age, yaw, pitch));
        }
    }

    // Cataclysm's first-person pass reads the physical hands array directly.
    // Its glove renderers expose the same public method and choose the arm by slot parity.
    private static final ClassValue<Optional<Method>> ARM = new ClassValue<>() {
        @Override protected Optional<Method> computeValue(Class<?> type) {
            try {
                return Optional.of(type.getMethod("renderFirstPersonArm", PoseStack.class, MultiBufferSource.class,
                        int.class, AbstractClientPlayer.class, HumanoidArm.class, boolean.class));
            } catch (NoSuchMethodException ignored) {
                return Optional.empty();
            }
        }
    };

    // Artifacts registers a private Curios wrapper. Its public glove resolver
    // exposes the real model, including the glowing and slim variants.
    private record ArtifactGloves(Method glove, Field config, Field client, Field visible,
                                  Method inventory, Method groups, Method cosmetics, Method equipment) {
        static final ArtifactGloves INSTANCE = load();

        static ArtifactGloves load() {
            try {
                var config = Class.forName("artifacts.Artifacts").getField("CONFIG");
                var client = config.getType().getField("client");
                var stacks = Class.forName("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
                return new ArtifactGloves(
                        Class.forName("artifacts.client.item.renderer.GloveArtifactRenderer")
                                .getMethod("getGloveRenderer", ItemStack.class),
                        config, client, client.getType().getField("showFirstPersonGloves"),
                        Class.forName("top.theillusivec4.curios.api.CuriosApi")
                                .getMethod("getCuriosInventory", LivingEntity.class),
                        Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler")
                                .getMethod("getCurios"),
                        stacks.getMethod("getCosmeticStacks"), stacks.getMethod("getStacks"));
            } catch (ReflectiveOperationException | LinkageError error) {
                AboveTheMemeMod.LOGGER.warn("Artifacts glove renderer unavailable", error);
                return null;
            }
        }

        Object resolve(AbstractClientPlayer player, ItemStack stack, int hand) throws ReflectiveOperationException {
            if (!visible.getBoolean(client.get(config.get(null)))) return null;
            var renderer = glove.invoke(null, stack);
            if (renderer == null) return null;
            // Inspect only real arrays. findCurios would include our own virtual
            // result. The native handler draws cosmetics instead of the real slot.
            var slots = ((java.util.Optional<?>) inventory.invoke(null, player));
            if (slots.isPresent()) {
                for (var group : ((Map<?, ?>) groups.invoke(slots.get())).values()) {
                    var worn = (IItemHandler) equipment.invoke(group);
                    var vanity = (IItemHandler) cosmetics.invoke(group);
                    for (int i = hand; i < worn.getSlots(); i += 2) {
                        var other = i < vanity.getSlots() ? vanity.getStackInSlot(i) : ItemStack.EMPTY;
                        if (other.isEmpty()) other = worn.getStackInSlot(i);
                        if (other.is(stack.getItem())) return null;
                    }
                }
            }
            return renderer;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void arm(RenderArmEvent event) {
        if (event.isCanceled()) return;
        var player = event.getPlayer();
        var slots = results(player);
        if (slots.isEmpty()) return;
        int hand = event.getArm() == player.getMainArm() ? 0 : 1;
        draw(slots, event.getPoseStack(), hand, (renderer, result, stack) -> {
            if (renderer.getClass().getName().startsWith("artifacts.")) {
                var adapter = ArtifactGloves.INSTANCE;
                if (adapter == null) return;
                renderer = adapter.resolve(player, stack, hand);
                if (renderer == null) return;
            } else if (!"hands".equals(CurioApiBridge.identifier(result))) return;
            var method = ARM.get(renderer.getClass());
            if (method.isPresent()) method.get().invoke(renderer, event.getPoseStack(), event.getMultiBufferSource(),
                    event.getPackedLight(), player, event.getArm(), stack.hasFoil());
        });
    }
}
