package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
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
import net.minecraftforge.registries.ForgeRegistries;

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
            buf.writeUtf(path, 96);
            buf.writeUtf(typeTag, 16);
            buf.writeUtf(value, 160);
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
            if ("ForgeData".equals(key) || "UUID".equals(key) || containsPath(out, key)) {
                continue;
            }
            Tag t = full.get(key);
            String type = classifyTag(t);
            if (type != null) {
                out.add(new NbtFieldView(key, type, formatTagValue(t)));
            }
        }
        // ForgeData primitive tags
        if (full.contains("ForgeData", Tag.TAG_COMPOUND)) {
            CompoundTag fd = full.getCompound("ForgeData");
            for (String key : fd.getAllKeys()) {
                if (out.size() >= 64) break;
                if (key.startsWith("abovethememe:")) continue;
                Tag t = fd.get(key);
                String type = classifyTag(t);
                if (type != null) {
                    out.add(new NbtFieldView("ForgeData." + key, type, formatTagValue(t)));
                }
            }
        }
        return out;
    }

    public static boolean editEntityNbtField(ServerLevel level, LivingEntity entity, String path,
                                             String newValue, @Nullable ServerPlayer actor) {
        if (entity == null || entity instanceof net.minecraft.world.entity.player.Player
                || path == null || path.isBlank()) {
            return false;
        }
        if (RealityLogRewriter.isLockedAnomalyTarget(entity)) {
            return false;
        }
        if (actor != null && !RealityLogRewriter.consumeTension(actor, 14)) {
            return false;
        }
        CompoundTag full = new CompoundTag();
        entity.saveWithoutId(full);

        CompoundTag container = full;
        String key = path.trim();
        if (key.startsWith("ForgeData.")) {
            key = key.substring("ForgeData.".length());
            if (!full.contains("ForgeData", Tag.TAG_COMPOUND)) {
                full.put("ForgeData", new CompoundTag());
            }
            container = full.getCompound("ForgeData");
        }

        Tag existing = container.get(key);
        Tag parsed = parseTagMatchingType(existing, newValue.trim());
        if (parsed == null) {
            return false;
        }
        container.put(key, parsed);
        entity.load(full);
        entity.refreshDimensions();
        if ("Health".equals(key) && parsed instanceof net.minecraft.nbt.NumericTag nt) {
            entity.setHealth(nt.getAsFloat());
        }
        level.sendParticles(ParticleTypes.SQUID_INK, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(),
                14, 0.35, 0.45, 0.35, 0.04);
        RealityLogLedger.appendEntry(RealityLogEntry.Category.STORY,
                "宇宙后台改写 " + entity.getName().getString() + " " + path + "=" + newValue,
                false, level.dimension().location().toString(), entity.blockPosition(),
                java.util.List.of(entity.getUUID()), new CompoundTag());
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
        stack.getOrCreateTag().getCompound(AuthorAnnotationManager.TAG_AUTHOR_NOTE).putInt("flags", flags);

        CompoundTag customTag = new CompoundTag();
        customTag.putString("code", cleanCode);
        customTag.putString("title", cleanTitle);
        customTag.putString("tier", cleanTier);
        customTag.putString("author", actor.getName().getString());
        stack.getOrCreateTag().put(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY, customTag);
        stack.setHoverName(Component.literal(cleanCode + " " + cleanTitle).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        ResourceLocation rl = ForgeRegistries.ITEMS.getKey(stack.getItem());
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
        try {
            if (existing instanceof ByteTag) {
                if ("true".equalsIgnoreCase(raw)) return ByteTag.valueOf((byte) 1);
                if ("false".equalsIgnoreCase(raw)) return ByteTag.valueOf((byte) 0);
                return ByteTag.valueOf(Byte.parseByte(raw));
            }
            if (existing instanceof ShortTag) return ShortTag.valueOf(Short.parseShort(raw));
            if (existing instanceof IntTag) return IntTag.valueOf(Integer.parseInt(raw));
            if (existing instanceof LongTag) return LongTag.valueOf(Long.parseLong(raw));
            if (existing instanceof FloatTag) return FloatTag.valueOf(Float.parseFloat(raw));
            if (existing instanceof DoubleTag) return DoubleTag.valueOf(Double.parseDouble(raw));
            if (existing instanceof StringTag) return StringTag.valueOf(raw);
            // Infer for new ForgeData / custom keys
            if ("true".equalsIgnoreCase(raw) || "false".equalsIgnoreCase(raw)) {
                return ByteTag.valueOf((byte) ("true".equalsIgnoreCase(raw) ? 1 : 0));
            }
            if (raw.matches("-?\\d+")) {
                return IntTag.valueOf(Integer.parseInt(raw));
            }
            if (raw.matches("-?\\d+\\.\\d+")) {
                return DoubleTag.valueOf(Double.parseDouble(raw));
            }
            return StringTag.valueOf(raw);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
