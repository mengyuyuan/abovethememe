package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorEntityProfileManager;
import com.abovethememe.core.authorbrush.AuthorWorldLawManager;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * Author Manuscript Page ("作者手稿页"): stores a serialized entity draft captured by Author's Brush,
 * preserving full NBT/mod phase/equipment, ready to be re-inscribed anywhere (even across saves).
 */
public class ManuscriptPageItem extends Item {

    public static final String TAG_DRAFT_ENTITY = "abovethememe:draft_entity";

    public ManuscriptPageItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.RARE).fireResistant());
    }

    public static ItemStack createEntityDraft(LivingEntity entity) {
        ItemStack page = new ItemStack(com.abovethememe.registry.ModItems.MANUSCRIPT_PAGE.get());
        CompoundTag root = StackData.getOrCreateTag(page);
        CompoundTag draft = new CompoundTag();

        ResourceLocation typeKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        draft.putString("entity_type", typeKey != null ? typeKey.toString() : "minecraft:pig");
        draft.putString("display_name", entity.getName().getString());
        draft.putString("mod_id", typeKey != null ? typeKey.getNamespace() : "minecraft");
        draft.putFloat("hp", entity.getHealth());
        draft.putFloat("max_hp", entity.getMaxHealth());

        CompoundTag entityNbt = new CompoundTag();
        entity.saveWithoutId(entityNbt);
        entityNbt.remove("UUID");
        entityNbt.remove("Pos");
        entityNbt.remove("Motion");
        entityNbt.remove("Dimension");
        entityNbt.remove("PortalCooldown");
        entityNbt.remove("HurtTime");
        entityNbt.remove("DeathTime");
        draft.put("entity_nbt", entityNbt);

        root.put(TAG_DRAFT_ENTITY, draft);
        StackData.setHoverName(page, Component.literal("手稿页【" + entity.getName().getString() + "】")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        return page;
    }

    public static boolean hasDraftEntity(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack)
                && StackData.getTag(stack).contains(TAG_DRAFT_ENTITY, Tag.TAG_COMPOUND);
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        if (!hasDraftEntity(stack)) {
            tooltip.add(Component.literal("空白作者手稿页：可用【OOB-作者之笔】收纳任意生物/Boss 写入此页。")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        CompoundTag draft = StackData.getTag(stack).getCompound(TAG_DRAFT_ENTITY);
        String name = draft.getString("display_name");
        String typeId = draft.getString("entity_type");
        float hp = draft.getFloat("hp");
        float maxHp = draft.getFloat("max_hp");

        tooltip.add(Component.literal("■ 人物草稿页 · 完整 NBT 归档").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tooltip.add(Component.literal("• 原型实体：" + name + " (" + typeId + ")").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal(String.format(Locale.ROOT, "• 封存生命：%.1f / %.1f HP", hp, maxHp))
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.literal("• 右键方块：按原始阶段/装备/人设重新写回现实世界").withStyle(ChatFormatting.YELLOW));
        if (AuthorAnnotationManager.isInfinite(stack)) {
            tooltip.add(Component.literal("• [朱批·永不消耗]：可无限次写回降临").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();
        if (!hasDraftEntity(stack)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide || !(level instanceof ServerLevel sl)) {
            return InteractionResult.SUCCESS;
        }
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        CompoundTag draft = StackData.getTag(stack).getCompound(TAG_DRAFT_ENTITY);
        ResourceLocation typeRl = ResourceLocation.tryParse(draft.getString("entity_type"));
        EntityType<?> et = typeRl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(typeRl).orElse(null) : null;
        if (et == null) {
            return InteractionResult.FAIL;
        }

        final LivingEntity[] spawnedRef = new LivingEntity[1];
        AuthorWorldLawManager.withAuthorSpawning(() -> {
            Entity e = et.create(sl);
            if (e instanceof LivingEntity living) {
                CompoundTag nbt = draft.getCompound("entity_nbt").copy();
                nbt.remove("UUID");
                try {
                    living.load(nbt);
                } catch (Throwable ignored) {
                }
                living.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                        player != null ? (player.getYRot() + 180.0f) : 0.0f, 0.0f);
                living.refreshDimensions();
                // Sneak + Use releases as Author's ally automatically if not already specified
                if (player != null && player.isShiftKeyDown() && !AuthorEntityProfileManager.hasProfile(living)) {
                    AuthorEntityProfileManager.applyProfile(living, "ALLY", "", "", "", "", player.getUUID());
                }
                if (sl.addFreshEntity(living)) {
                    spawnedRef[0] = living;
                }
            }
        });

        if (spawnedRef[0] == null) {
            return InteractionResult.FAIL;
        }
        LivingEntity spawned = spawnedRef[0];
        sl.sendParticles(ParticleTypes.SQUID_INK, spawned.getX(), spawned.getY() + 0.8, spawned.getZ(), 24, 0.45, 0.6, 0.45, 0.06);
        sl.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.9f);
        RealityLogLedger.catalogEntity(sl, spawned, player instanceof net.minecraft.server.level.ServerPlayer sp ? sp : null);

        if (player != null && !player.getAbilities().instabuild && !AuthorAnnotationManager.isInfinite(stack)) {
            stack.shrink(1);
        }
        if (player != null) {
            player.displayClientMessage(Component.literal("✦ [落墨还原] 已将「" + spawned.getName().getString() + "」重新写回现实！")
                    .withStyle(ChatFormatting.GOLD), true);
        }
        return InteractionResult.CONSUME;
    }

    public static String getModIdHint(ItemStack stack) {
        if (!hasDraftEntity(stack)) {
            return AboveTheMemeMod.MOD_ID;
        }
        return StackData.getTag(stack).getCompound(TAG_DRAFT_ENTITY).getString("mod_id");
    }
}
