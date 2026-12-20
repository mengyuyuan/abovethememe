package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAnomalyArchiveRecord;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * System 6 — Custom OOB Anomaly Forge & Universal Mod Entity NBT / Phase Backend Editor.
 */
public final class AuthorNbtAndAnomalyManager {

    public record NbtFieldView(String path, String typeTag, String value) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(path, 96), 96);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(typeTag, 16), 16);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(value, 160), 160);
        }

        public static NbtFieldView read(FriendlyByteBuf buf) {
            return new NbtFieldView(buf.readUtf(96), buf.readUtf(16), buf.readUtf(160));
        }
    }

    private AuthorNbtAndAnomalyManager() {
    }

    public static List<NbtFieldView> inspectEntity(@Nullable LivingEntity entity) {
        if (entity == null) {
            return List.of();
        }
        CompoundTag full = new CompoundTag();
        entity.saveWithoutId(full);
        List<NbtFieldView> out = new ArrayList<>();

        // Curated universal fields first
        String[] priorityKeys = {
                "Health", "AbsorptionAmount", "NoAI", "Invulnerable", "Silent", "Glowing",
                "PersistenceRequired", "NoGravity", "CustomName",
                "Phase", "BossPhase", "AgeTicks", "DragonStage", "ModelDead", "Gender", "Size",
                "Kills", "Evolution", "Stage", "Variant"
        };
        for (String pk : priorityKeys) {
            if (full.contains(pk)) {
                Tag t = full.get(pk);
                String type = classifyTag(t);
                if (type != null) {
                    out.add(new NbtFieldView(pk, type, formatTagValue(t)));
                }
            }
        }
        // Remaining primitive top-level tags
        for (String key : full.getAllKeys()) {
            if (out.size() >= 48) break;
            if ("NeoForgeData".equals(key) || "UUID".equals(key) || containsPath(out, key)) {
                continue;
            }
            Tag t = full.get(key);
            String type = classifyTag(t);
            if (type != null) {
                out.add(new NbtFieldView(key, type, formatTagValue(t)));
            }
        }
        // NeoForgeData primitive tags
        if (full.contains("NeoForgeData", Tag.TAG_COMPOUND)) {
            CompoundTag fd = full.getCompound("NeoForgeData");
            for (String key : fd.getAllKeys()) {
                if (out.size() >= 64) break;
                if (key.startsWith("abovethememe:")) continue;
                Tag t = fd.get(key);
                String type = classifyTag(t);
                if (type != null) {
                    out.add(new NbtFieldView("NeoForgeData." + key, type, formatTagValue(t)));
                }
            }
        }
        return out;
    }

    public static boolean editEntityNbtField(ServerLevel level, LivingEntity entity, String path,
                                             String newValue, @Nullable ServerPlayer actor) {
        if (entity == null || path == null || path.isBlank() || newValue == null) {
            return false;
        }
        if (entity instanceof ServerPlayer targetPlayer) {
            return editPlayerSafeField(level, targetPlayer, path, newValue, actor);
        }
        if (entity instanceof net.minecraft.world.entity.player.Player) {
            return false;
        }
        if (RealityLogRewriter.isLockedAnomalyTarget(entity)
                && !com.abovethememe.config.ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.get()) {
            return false;
        }
        if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) {
            return false;
        }
        CompoundTag full = new CompoundTag();
        entity.saveWithoutId(full);
        CompoundTag backup = full.copy();

        CompoundTag container = full;
        String key = path.trim();
        if (key.startsWith("NeoForgeData.")) {
            key = key.substring("NeoForgeData.".length());
            if (!full.contains("NeoForgeData", Tag.TAG_COMPOUND)) {
                full.put("NeoForgeData", new CompoundTag());
            }
            container = full.getCompound("NeoForgeData");
        }

        Tag existing = container.get(key);
        Tag parsed = parseTagMatchingType(existing, newValue.trim());
        if (parsed == null) {
            return false;
        }
        if ("AbsorptionAmount".equalsIgnoreCase(key) && parsed instanceof NumericTag nt) {
            float abs = nt.getAsFloat();
            if (!Float.isFinite(abs)) {
                return false;
            }
            parsed = FloatTag.valueOf(Math.max(0.0f, Math.min(1000.0f, abs)));
        } else if ("Health".equalsIgnoreCase(key) && parsed instanceof NumericTag nt) {
            if (!Float.isFinite(nt.getAsFloat())) {
                return false;
            }
        }
        container.put(key, parsed);
        try {
            entity.load(full);
            entity.refreshDimensions();
        } catch (Throwable t) {
            try {
                entity.load(backup);
                entity.refreshDimensions();
            } catch (Throwable ignored) {
            }
            return false;
        }
        if ("Health".equals(key) && parsed instanceof NumericTag nt) {
            float hp = nt.getAsFloat();
            if (Float.isFinite(hp)) {
                SceneBody.makeRoom(entity, hp);
                entity.setHealth(Math.max(0.0f, hp));
            }
        }
        level.sendParticles(ParticleTypes.SQUID_INK, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(),
                14, 0.35, 0.45, 0.35, 0.04);
        RealityLogLedger.appendEntry(RealityLogEntry.Category.STORY,
                "宇宙后台改写 " + entity.getName().getString() + " " + path + "=" + newValue,
                false, level.dimension().location().toString(), entity.blockPosition(),
                java.util.List.of(entity.getUUID()), new CompoundTag());
        return true;
    }

    private static boolean editPlayerSafeField(ServerLevel level, ServerPlayer target, String path,
                                               String newValue, @Nullable ServerPlayer actor) {
        if (RealityLogRewriter.isLockedAnomalyTarget(target)
                && !com.abovethememe.config.ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.get()) {
            return false;
        }
        String key = path.trim();
        String trimmedVal = newValue.trim();
        boolean updated = false;
        if (key.startsWith("NeoForgeData.")) {
            String fdKey = key.substring("NeoForgeData.".length());
            if (fdKey.isEmpty() || fdKey.startsWith("abovethememe:")) {
                return false;
            }
            CompoundTag fd = target.getPersistentData();
            Tag parsed = parseTagMatchingType(fd.get(fdKey), trimmedVal);
            if (parsed == null) {
                return false;
            }
            if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) {
                return false;
            }
            fd.put(fdKey, parsed);
            updated = true;
        } else {
            String lower = key.toLowerCase(Locale.ROOT);
            try {
                if ("health".equals(lower)) {
                    float hp = Float.parseFloat(trimmedVal);
                    if (!Float.isFinite(hp)) return false;
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    SceneBody.makeRoom(target, hp);
                    float clampedHp = Math.max(0.0f, Math.min(target.getMaxHealth(), hp));
                    if (clampedHp <= 0.0f) {
                        ModMechanicSeverHandler.forceConceptKill(target, level.damageSources().genericKill());
                    } else {
                        ModMechanicSeverHandler.runWithArcaneBypass(target, () -> {
                            target.setHealth(clampedHp);
                            if (ModMechanicSeverHandler.isArcaneProtectedPlayer(target)) {
                                ModMechanicSeverHandler.suppressArcaneProtection(target, 100L, clampedHp, false);
                            }
                        });
                    }
                    updated = true;
                } else if ("fire".equals(lower)) {
                    int fireTicks = Integer.parseInt(trimmedVal);
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    target.setRemainingFireTicks(Math.max(0, fireTicks));
                    updated = true;
                } else if ("air".equals(lower)) {
                    int air = Integer.parseInt(trimmedVal);
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    target.setAirSupply(Math.max(0, Math.min(target.getMaxAirSupply(), air)));
                    updated = true;
                } else if ("foodlevel".equals(lower)) {
                    int food = Integer.parseInt(trimmedVal);
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    target.getFoodData().setFoodLevel(Math.max(0, Math.min(20, food)));
                    updated = true;
                } else if ("absorptionamount".equals(lower)) {
                    float abs = Float.parseFloat(trimmedVal);
                    if (!Float.isFinite(abs)) return false;
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    target.setAbsorptionAmount(Math.max(0.0f, Math.min(100.0f, abs)));
                    updated = true;
                } else if ("nogravity".equals(lower)) {
                    boolean ng = Boolean.parseBoolean(trimmedVal);
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    target.setNoGravity(ng);
                    updated = true;
                } else if ("invulnerable".equals(lower)) {
                    boolean inv = Boolean.parseBoolean(trimmedVal);
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    target.setInvulnerable(inv);
                    updated = true;
                } else if ("glowing".equals(lower)) {
                    boolean glow = Boolean.parseBoolean(trimmedVal);
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    target.setGlowingTag(glow);
                    updated = true;
                } else if ("silent".equals(lower)) {
                    boolean silent = Boolean.parseBoolean(trimmedVal);
                    if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) return false;
                    target.setSilent(silent);
                    updated = true;
                }
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        if (!updated) {
            if (actor != null) {
                actor.displayClientMessage(Component.literal(
                        "✦ 在线玩家仅支持安全字段改写 (Health/Fire/Air/FoodLevel/AbsorptionAmount/NoGravity/Invulnerable/Glowing/Silent/NeoForgeData.*)")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return false;
        }
        target.refreshDimensions();
        level.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                14, 0.35, 0.45, 0.35, 0.04);
        RealityLogLedger.appendEntry(RealityLogEntry.Category.STORY,
                "宇宙后台改写玩家 " + target.getName().getString() + " " + path + "=" + newValue,
                false, level.dimension().location().toString(), target.blockPosition(),
                java.util.List.of(target.getUUID()), new CompoundTag());
        return true;
    }

    @Nullable
    public static CustomAnomalyArchiveRecord forgeCustomAnomaly(ServerPlayer actor, String code, String title,
                                                                String tierLabel, String noteFlagsText,
                                                                String rightClickScript, String surfaceDesc,
                                                                String truthDesc) {
        if (!RealityLogRewriter.hasPermission(actor.getServer(), actor)
                || !RealityLogRewriter.consumeTension(actor, 24)) {
            return null;
        }
        InteractionHand targetHand = actor.getMainHandItem().getItem() instanceof AuthorBrushItem
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack stack = actor.getItemInHand(targetHand);
        if (stack.isEmpty() || stack.getItem() instanceof AuthorBrushItem) {
            actor.displayClientMessage(Component.literal("⚠ 请在副手持有一件用于承载新收容物的物品！")
                    .withStyle(ChatFormatting.RED), true);
            return null;
        }
        String cleanCode = (code == null || code.isBlank()) ? "OOB-X" : code.trim().toUpperCase(Locale.ROOT);
        String cleanTitle = (title == null || title.isBlank()) ? stack.getHoverName().getString() : title.trim();
        String cleanTier = (tierLabel == null || tierLabel.isBlank()) ? "自创收容级" : tierLabel.trim();

        int flags = AuthorAnnotationManager.applyExtendedAnnotation(
                stack,
                noteFlagsText == null ? "" : noteFlagsText,
                rightClickScript == null ? "" : rightClickScript,
                actor.getUUID()
        ) | AuthorAnnotationManager.FLAG_CUSTOM_ANOMALY;
        StackData.getOrCreateTag(stack).getCompound(AuthorAnnotationManager.TAG_AUTHOR_NOTE).putInt("flags", flags);

        CompoundTag customTag = new CompoundTag();
        customTag.putString("code", cleanCode);
        customTag.putString("title", cleanTitle);
        customTag.putString("tier", cleanTier);
        customTag.putString("author", actor.getName().getString());
        StackData.getOrCreateTag(stack).put(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY, customTag);
        StackData.setHoverName(stack, Component.literal(cleanCode + " " + cleanTitle).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        CustomAnomalyArchiveRecord record = new CustomAnomalyArchiveRecord(
                cleanCode,
                cleanTitle,
                cleanTier,
                0xC83E37,
                (surfaceDesc == null || surfaceDesc.isBlank()) ? ("由执笔人 " + actor.getName().getString() + " 亲手撰写成型的在案异常器物。") : surfaceDesc.trim(),
                (truthDesc == null || truthDesc.isBlank()) ? "收容物并不一定来自宇宙之外——有时只是作者在手稿空白处随手补上的一句批注。" : truthDesc.trim(),
                rl != null ? rl.toString() : "minecraft:stick",
                flags,
                rightClickScript == null ? "" : rightClickScript.trim()
        );
        AuthorManuscriptWorldData.get(actor.getServer()).addOrUpdateCustomAnomaly(record);
        actor.serverLevel().sendParticles(ParticleTypes.SQUID_INK, actor.getX(), actor.getY() + 1.0, actor.getZ(), 28, 0.5, 0.6, 0.5, 0.06);
        actor.serverLevel().playSound(null, actor.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1.0f, 1.05f);
        actor.displayClientMessage(Component.literal("✦ [收容物创作] 已签发「" + cleanCode + " " + cleanTitle + "」并登录至《OOB-异常档案书》！")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        return record;
    }

    private static boolean containsPath(List<NbtFieldView> list, String p) {
        for (NbtFieldView v : list) {
            if (v.path().equals(p)) return true;
        }
        return false;
    }

    @Nullable
    private static String classifyTag(@Nullable Tag t) {
        if (t instanceof ByteTag) return "byte";
        if (t instanceof ShortTag) return "short";
        if (t instanceof IntTag) return "int";
        if (t instanceof LongTag) return "long";
        if (t instanceof FloatTag) return "float";
        if (t instanceof DoubleTag) return "double";
        if (t instanceof StringTag) return "string";
        return null;
    }

    private static String formatTagValue(Tag t) {
        if (t instanceof StringTag st) return st.getAsString();
        return String.valueOf(((net.minecraft.nbt.NumericTag) t).getAsNumber());
    }

    @Nullable
    private static Tag parseTagMatchingType(@Nullable Tag existing, String raw) {
        if (existing != null && !(existing instanceof NumericTag) && !(existing instanceof StringTag)) {
            return null;
        }
        try {
            if (existing instanceof ByteTag) {
                if ("true".equalsIgnoreCase(raw)) return ByteTag.valueOf((byte) 1);
                if ("false".equalsIgnoreCase(raw)) return ByteTag.valueOf((byte) 0);
                return ByteTag.valueOf(Byte.parseByte(raw));
            }
            if (existing instanceof ShortTag) return ShortTag.valueOf(Short.parseShort(raw));
            if (existing instanceof IntTag) return IntTag.valueOf(Integer.parseInt(raw));
            if (existing instanceof LongTag) return LongTag.valueOf(Long.parseLong(raw));
            if (existing instanceof FloatTag) {
                float f = Float.parseFloat(raw);
                return Float.isFinite(f) ? FloatTag.valueOf(f) : null;
            }
            if (existing instanceof DoubleTag) {
                double d = Double.parseDouble(raw);
                return Double.isFinite(d) ? DoubleTag.valueOf(d) : null;
            }
            if (existing instanceof StringTag) return StringTag.valueOf(raw);
            // Infer for new NeoForgeData / custom keys
            if ("true".equalsIgnoreCase(raw) || "false".equalsIgnoreCase(raw)) {
                return ByteTag.valueOf((byte) ("true".equalsIgnoreCase(raw) ? 1 : 0));
            }
            if (raw.matches("-?\\d+")) {
                return IntTag.valueOf(Integer.parseInt(raw));
            }
            if (raw.matches("-?\\d+\\.\\d+")) {
                double d = Double.parseDouble(raw);
                return Double.isFinite(d) ? DoubleTag.valueOf(d) : null;
            }
            return StringTag.valueOf(raw);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
