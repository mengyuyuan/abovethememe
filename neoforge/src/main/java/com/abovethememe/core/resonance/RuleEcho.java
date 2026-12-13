package com.abovethememe.core.resonance;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.RuleEchoPacket;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** One small visual event per interaction. Only registry-backed identifiers may leave the server. */
public final class RuleEcho {
    private RuleEcho() {}

    public static void cast(ServerLevel level, ServerPlayer player, String kind, String param) {
        cast(level, player, kind, param, player.getLookAngle());
    }

    public static void cast(ServerLevel level, LivingEntity host, String kind, String param, Vec3 look) {
        if (host.level() != level || level.players().isEmpty()) return;
        ResourceLocation id = resolve(level, param);
        if (id == null) return;
        send(level, RuleEchoPacket.CAST, id, host.getEyePosition().add(look.scale(1.72)).add(0, -0.18, 0),
                look, 0.78f);
    }

    public static void extract(ServerLevel level, ServerPlayer actor, LivingEntity target, String key) {
        ResourceLocation id = resolve(level, key);
        if (id == null) id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        atTarget(level, target, RuleEchoPacket.EXTRACT, id, actor.getLookAngle());
    }

    public static void brush(ServerLevel level, LivingEntity target, String sourceId) {
        ResourceLocation id = resolve(level, sourceId);
        if (id == null) id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        atTarget(level, target, RuleEchoPacket.BRUSH, id, target.getLookAngle());
    }

    public static void graft(ServerLevel level, LivingEntity target, ItemStack paper) {
        CompoundTag tag = StackData.getTag(paper);
        if (tag == null) return;
        ResourceLocation id = null;
        for (String k : new String[]{JsonTraitPaperItem.TAG_EFFECT_ID, JsonTraitPaperItem.TAG_KEY_ID,
                JsonTraitPaperItem.TAG_ENTITY_TYPE, JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,
                JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID, JsonTraitPaperItem.TAG_ITEM_ENCH_ID}) {
            if (tag.contains(k) && (id = resolve(level, tag.getString(k))) != null) break;
        }
        if (id == null) id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        atTarget(level, target, RuleEchoPacket.GRAFT, id, target.getLookAngle());
    }

    private static ResourceLocation resolve(ServerLevel sl, String key) {
        return EchoSource.firstId(key, id -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id)
                || net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.containsKey(id) || net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)
                || net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id) || net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.containsKey(id)
                || Port.enchantments().containsKey(id) || net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.containsKey(id)
                || sl.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).containsKey(id));
    }

    private static void atTarget(ServerLevel level, LivingEntity target, int mode, ResourceLocation id, Vec3 dir) {
        if (target.level() != level) return;
        send(level, mode, id, target.position().add(0, Math.min(4, target.getBbHeight() * 0.55), 0),
                dir, Math.max(0.66f, target.getBbWidth() * 0.65f + 0.27f));
    }

    private static void send(ServerLevel level, int mode, ResourceLocation id, Vec3 center, Vec3 dir, float radius) {
        if (id == null || id.toString().length() > RuleEchoPacket.MAX_ID) return;
        MobEffect effect = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
        int color = effect != null ? effect.getColor() : EchoSource.color(id);
        RuleEchoPacket packet = new RuleEchoPacket(mode, id, center, dir, radius, color);
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(center) >= 64 * 64) continue;
            if ((mode == RuleEchoPacket.EXTRACT || mode == RuleEchoPacket.GRAFT) && !ConceptSight.canSee(viewer)) continue;
            ModNetwork.sendToPlayer(viewer, packet);
        }
    }
}
