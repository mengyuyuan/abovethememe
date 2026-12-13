package com.abovethememe.port;

import java.util.*;
import net.minecraft.world.item.trading.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.effect.MobEffect;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

public final class Port {
    private static final RegistryAccess STATIC = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    public static RegistryAccess registries() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && (server.isSameThread() || FMLEnvironment.dist == Dist.DEDICATED_SERVER))
            return server.registryAccess();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            var current = Client.access();
            if (current != null) return current;
        }
        return server == null ? STATIC : server.registryAccess();
    }
    private static class Client {
        static RegistryAccess access() {
            var client = net.minecraft.client.Minecraft.getInstance();
            return client != null && client.level != null ? client.level.registryAccess() : null;
        }
    }
    public static Registry<Enchantment> enchantments() { return registries().registryOrThrow(Registries.ENCHANTMENT); }
    public static void unsafeRunWhenOn(Dist dist, Supplier<Runnable> call) {
        if (FMLEnvironment.dist == dist) call.get().run();
    }
    public static LivingEntity living(EntityTickEvent.Pre event) { return (LivingEntity) event.getEntity(); }
    public static void cancelDamage(LivingDamageEvent.Pre e,boolean cancel) {
        if (cancel) e.setNewDamage(0);
    }
    public static boolean canceledDamage(LivingDamageEvent.Pre e) { return e.getNewDamage() <= 0; }
    public static boolean post(IEventBus bus, Event event) {
        bus.post(event);
        return event instanceof ICancellableEvent c && c.isCanceled();
    }
    public static void interactionResult(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent event, net.minecraft.world.InteractionResult result) {
        if (event instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific specific) specific.setCancellationResult(result);
        else if (event instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e) e.setCancellationResult(result);
        else if (event instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock block) block.setCancellationResult(result);
        else if (event instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem item) item.setCancellationResult(result);
    }
    public static ResourceLocation id(UUID id) {
        return ResourceLocation.fromNamespaceAndPath("abovethememe",id.toString());
    }
    public static AttributeModifier modifier(UUID uuid, String name, double amount, AttributeModifier.Operation op) {
        return new AttributeModifier(id(uuid), amount, op);
    }
    public static AttributeModifier getModifier(AttributeInstance inst,UUID uuid) { return inst.getModifier(id(uuid)); }
    public static boolean removeModifier(AttributeInstance inst,UUID uuid) { return inst.removeModifier(id(uuid)); }
    public static CompoundTag saveEffect(MobEffectInstance inst,CompoundTag target) {
        return target.merge((CompoundTag)inst.save());
    }
    public static <T> Optional<T> getCapability(BlockEntity entity, BlockCapability<T, Direction> type) {
        return getCapability(entity,type,null);
    }
    public static <T> Optional<T> getCapability(BlockEntity entity, BlockCapability<T, Direction> type, Direction side) {
        var level = entity.getLevel();
        return level == null ? Optional.empty() : Optional.ofNullable(
                level.getCapability(type, entity.getBlockPos(), entity.getBlockState(), entity, side));
    }
    public static CompoundTag saveWithId(BlockEntity e) { return e.saveWithId(registries()); }
    public static CompoundTag saveWithFullMetadata(BlockEntity e) { return e.saveWithFullMetadata(registries()); }
    public static CompoundTag saveWithoutMetadata(BlockEntity e) { return e.saveWithoutMetadata(registries()); }
    public static void load(BlockEntity e, CompoundTag nbt) { e.loadWithComponents(nbt,registries()); }
    public static void saveToItem(BlockEntity e, ItemStack item) { e.saveToItem(item,registries()); }
    public static void invalidateCaps(BlockEntity e) { e.invalidateCapabilities(); }
    public static void reviveCaps(BlockEntity e) { e.invalidateCapabilities(); }
    public static Holder<MobEffect> effect(MobEffect raw) { return BuiltInRegistries.MOB_EFFECT.wrapAsHolder(raw); }
    public static Holder<MobEffect> effect(Holder<MobEffect> holder) { return holder; }
    public static Holder<Attribute> attribute(Attribute raw) { return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(raw); }
    public static Holder<Attribute> attribute(Holder<Attribute> holder) { return holder; }
    public static AttributeModifier getModifier(AttributeInstance instance,ResourceLocation id) { return instance.getModifier(id); }
    public static void removeModifier(AttributeInstance instance,AttributeModifier value) { instance.removeModifier(value.id()); }
    public static ItemCost cost(ItemStack stack) {
        var criteria = net.minecraft.core.component.DataComponentPredicate.allOf(stack.getComponentsPatch().split().added());
        return new ItemCost(stack.getItemHolder(),stack.getCount(),criteria);
    }
    public static MerchantOffer offer(ItemStack first,ItemStack second,ItemStack result,int limit,int xp,float factor) {
        return new MerchantOffer(cost(first),second.isEmpty() ? Optional.empty() : Optional.of(cost(second)),result,limit,xp,factor);
    }
    public static MerchantOffers offers(CompoundTag tag) {
        return MerchantOffers.CODEC.parse(registries().createSerializationContext(NbtOps.INSTANCE),tag).getOrThrow();
    }
    public static CompoundTag saveOffers(MerchantOffers offers) {
        return (CompoundTag)MerchantOffers.CODEC.encodeStart(registries().createSerializationContext(NbtOps.INSTANCE),offers).getOrThrow();
    }
    public static boolean curse(Enchantment e) {
        return enchantments().wrapAsHolder(e).is(net.minecraft.tags.EnchantmentTags.CURSE);
    }
    public static net.minecraft.world.InteractionResult use(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.Level level,net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        var result=state.useItemOn(player.getItemInHand(hand),level,player,hand,hit);
        if (result==net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand==net.minecraft.world.InteractionHand.MAIN_HAND)
            return state.useWithoutItem(level,player,hit);
        return result.result();
    }

    /** 1.21 stores saturation points. Concept papers store the multiplier used by FoodData.eat. */
    public static float saturationModifier(net.minecraft.world.food.FoodProperties food) {
        return food.nutrition() > 0 ? food.saturation() / (2.0F * food.nutrition()) : 0.0F;
    }

}
