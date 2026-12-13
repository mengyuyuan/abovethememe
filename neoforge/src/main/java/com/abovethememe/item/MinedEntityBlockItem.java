package com.abovethememe.item;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.OobFrameConcept;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.registry.ModBlocks;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;
import java.util.function.Consumer;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class MinedEntityBlockItem extends BlockItem {

    public MinedEntityBlockItem() {
        super(ModBlocks.MINED_ENTITY_BLOCK.get(), new Properties().stacksTo(16).rarity(Rarity.RARE));
    }

    public static ItemStack createFromEntity(LivingEntity target, String mimicBlockId) {
        ItemStack stack = new ItemStack(ModItems.MINED_ENTITY_BLOCK.get());
        CompoundTag bet = new CompoundTag();
        String typeId;
        if (target instanceof Player p) {
            typeId = "minecraft:player";
            bet.putString("playerName", p.getGameProfile().getName());
            bet.putUUID("playerUuid", p.getUUID());
            ListTag armorList = new ListTag();
            EquipmentSlot[] armorSlots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
            for (EquipmentSlot slot : armorSlots) {
                armorList.add(StackData.save(p.getItemBySlot(slot), new CompoundTag()));
            }
            bet.put("playerArmorNbt", armorList);
            ItemStack main = p.getMainHandItem();
            if (!main.isEmpty() && !(main.getItem() instanceof MinedEntityBlockItem)) {
                bet.put("playerMainHandNbt", StackData.save(main, new CompoundTag()));
            }
        } else {
            ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
            typeId = key != null ? key.toString() : "minecraft:zombie";
            CompoundTag full = new CompoundTag();
            try {
                target.saveWithoutId(full);
                full.remove("UUID");
                full.remove("Pos");
                full.remove("Motion");
                full.remove("Rotation");
                full.remove("Dimension");
                full.remove("Passengers");
                full.remove("Leash");
                full.remove("PortalCooldown");
                full.remove("HurtTime");
                full.remove("DeathTime");
                full.remove("HurtByTimestamp");
                full.remove("FallDistance");
                if (full.contains("NeoForgeData", Tag.TAG_COMPOUND)) {
                    full.getCompound("NeoForgeData").remove("abovethememe:sever_killed");
                }
                stripNestedMinedEntityBlocks(full, 0);
                if (estimateNbtBytes(full) > 48 * 1024) {
                    for (String heavyKey : new String[]{
                            "TrackedEntities", "IgnoredEntities", "IgnoredTargets", "ConsumedPets",
                            "PlayingJukeboxes", "EvolutionProfiler", "Memories", "Brain", "Gossips", "Offers"
                    }) {
                        full.remove(heavyKey);
                    }
                    if (estimateNbtBytes(full) > 48 * 1024) {
                        full.remove("Items");
                        full.remove("Inventory");
                        full.remove("ArmorItems");
                        full.remove("HandItems");
                        if (estimateNbtBytes(full) > 48 * 1024) {
                            full = JsonTraitPaperItem.extractSafeAppearanceNbt(target);
                        }
                    }
                }
            } catch (Throwable ignored) {
                full = new CompoundTag();
            }
            if (!full.isEmpty()) {
                bet.put("fullEntityNbt", full);
            }
        }
        if (com.abovethememe.core.conceptknife.TraitReactions.loose(target))
            bet.putBoolean("inheritedGravity", true);
        bet.putString("entityType", typeId);
        String dispName = target.getDisplayName().getString();
        if (!(target instanceof Player) && com.abovethememe.util.EntityUtils.isModelDeadCorpse(target)) {
            dispName = dispName + " (遗骸/龙骨)";
        }
        bet.putString("entityName", dispName);
        bet.putString("mimicBlockId", (mimicBlockId == null || mimicBlockId.isEmpty()) ? "minecraft:stone" : mimicBlockId);
        CompoundTag app = JsonTraitPaperItem.extractSafeAppearanceNbt(target);
        if (!app.isEmpty()) {
            bet.put("appearanceNbt", app);
        }
        bet.putFloat("facingYaw", target.getYRot());
        StackData.addTagElement(stack, "BlockEntityTag", bet);
        return stack;
    }

    private static int estimateNbtBytes(CompoundTag tag) {
        try {
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.writeCompressed(tag, baos);
            return baos.size();
        } catch (Throwable ignored) {
            return Integer.MAX_VALUE;
        }
    }

    private static void stripNestedMinedEntityBlocks(CompoundTag tag, int depth) {
        if (tag == null || depth > 8) {
            return;
        }
        for (String key : List.copyOf(tag.getAllKeys())) {
            Tag child = tag.get(key);
            if (child instanceof CompoundTag ct) {
                if ("abovethememe:mined_entity_block".equals(ct.getString("id"))) {
                    tag.put(key, new CompoundTag());
                } else {
                    stripNestedMinedEntityBlocks(ct, depth + 1);
                }
            } else if (child instanceof ListTag lt && lt.getElementType() == Tag.TAG_COMPOUND) {
                for (int i = lt.size() - 1; i >= 0; i--) {
                    CompoundTag itemTag = lt.getCompound(i);
                    if ("abovethememe:mined_entity_block".equals(itemTag.getString("id"))) {
                        lt.remove(i);
                    } else {
                        stripNestedMinedEntityBlocks(itemTag, depth + 1);
                    }
                }
            }
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        CompoundTag bet = com.abovethememe.port.StackData.blockEntityData(stack);
        if (bet != null && bet.contains("entityName") && !bet.getString("entityName").isEmpty()) {
            return Component.translatable("item.abovethememe.statue");
        }
        return super.getName(stack);
    }

    // The block item itself is tangible. Its captured player and grafted rules require the viewer's blade.
    @SubscribeEvent
    public static void describeBlock(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof MinedEntityBlockItem) || !ConceptSight.canSee(event.getEntity())) return;
        List<Component> tooltip = event.getToolTip();
        CompoundTag bet = com.abovethememe.port.StackData.blockEntityData(stack);
        if (bet != null) {
            String entityName = bet.getString("entityName");
            if (!entityName.isEmpty() && !StackData.hasCustomHoverName(stack) && !tooltip.isEmpty()) {
                tooltip.set(0, Component.literal("被挖下的「" + entityName + "」方块").withStyle(tooltip.get(0).getStyle()));
            }
            String mimic = bet.getString("mimicBlockId");
            if (!entityName.isEmpty()) {
                tooltip.add(Component.literal("形态原型：" + entityName + (mimic.isEmpty() ? "" : " · 材质 " + mimic))
                        .withStyle(ChatFormatting.GOLD));
            }
            if (bet.contains("appearanceNbt", Tag.TAG_COMPOUND)) {
                CompoundTag app = bet.getCompound("appearanceNbt");
                if (app.getBoolean("ModelDead")) {
                    tooltip.add(Component.literal("阶段/形态：龙骨遗骸 (DeathStage=" + app.getInt("DeathStage") + ")")
                            .withStyle(ChatFormatting.YELLOW));
                } else if (app.contains("Phase", Tag.TAG_ANY_NUMERIC) && app.getInt("Phase") > 0) {
                    tooltip.add(Component.literal("阶段/形态：Phase " + app.getInt("Phase"))
                            .withStyle(ChatFormatting.YELLOW));
                } else if (app.contains("BossPhase", Tag.TAG_ANY_NUMERIC) && app.getInt("BossPhase") > 0) {
                    tooltip.add(Component.literal("阶段/形态：BossPhase " + app.getInt("BossPhase"))
                            .withStyle(ChatFormatting.YELLOW));
                } else if (app.contains("AgeTicks", Tag.TAG_ANY_NUMERIC) && app.getInt("AgeTicks") >= 24000 * 25) {
                    int days = app.getInt("AgeTicks") / 24000;
                    int stage = Math.min(5, 1 + days / 25);
                    tooltip.add(Component.literal("阶段/形态：Stage " + stage + " (" + days + " 天)")
                            .withStyle(ChatFormatting.YELLOW));
                } else if (app.contains("State", Tag.TAG_ANY_NUMERIC) && app.getInt("State") > 0) {
                    tooltip.add(Component.literal("阶段/形态：State " + app.getInt("State"))
                            .withStyle(ChatFormatting.YELLOW));
                } else if (app.contains("age", Tag.TAG_ANY_NUMERIC) && app.getInt("age") > 1) {
                    tooltip.add(Component.literal("阶段/形态：Age Stage " + app.getInt("age"))
                            .withStyle(ChatFormatting.YELLOW));
                } else if (app.contains("evolution", Tag.TAG_ANY_NUMERIC) && app.getInt("evolution") > 0) {
                    tooltip.add(Component.literal("阶段/形态：Evolution " + app.getInt("evolution"))
                            .withStyle(ChatFormatting.YELLOW));
                } else if (app.contains("mutation", Tag.TAG_STRING) && !app.getString("mutation").isEmpty()) {
                    tooltip.add(Component.literal("阶段/形态：变异 " + app.getString("mutation"))
                            .withStyle(ChatFormatting.YELLOW));
                }
            }
            if (bet.hasUUID(PlayerBlockCaptivityManager.TAG_CAPTURED_TOKEN)
                    || bet.getBoolean(PlayerBlockCaptivityManager.TAG_LIVE_CAPTURED_PLAYER)) {
                tooltip.add(Component.literal("✦ [活体玩家方块] 玩家「" + (entityName.isEmpty() ? "目标" : entityName) + "」正身处此方块内！")
                        .withStyle(ChatFormatting.AQUA));
            }
            boolean loose = bet.getBoolean("inheritedGravity") || !bet.getString("addedGravity").isEmpty();
            tooltip.add(Component.literal(loose ? "失去支撑会下落堆叠 · 活塞可推，黏性活塞可拉回"
                    : "可由活塞推动 · 嫁接沙子重力后会下落堆叠").withStyle(ChatFormatting.GOLD));
            boolean hasCustomScale = bet.contains("modelScale") && Math.abs(bet.getFloat("modelScale") - 1.0f) > 0.02f;
            boolean hiddenBase = bet.contains("showBase") && !bet.getBoolean("showBase");
            if (hasCustomScale || hiddenBase) {
                String scaleTag = hasCustomScale ? String.format(java.util.Locale.ROOT, "缩放 %.2fx", bet.getFloat("modelScale")) : "";
                String baseTag = hiddenBase ? "底座已隐藏" : "";
                String sep = (!scaleTag.isEmpty() && !baseTag.isEmpty()) ? " · " : "";
                tooltip.add(Component.literal("外观设定：" + scaleTag + sep + baseTag).withStyle(ChatFormatting.AQUA));
            }
        }
        tooltip.add(Component.literal("摆下后直接右键调整外观（隐藏底座 / 放大缩小 / 朝向）；持【OOB-概念刀】右键可切掉其方块特性变回活体")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.abovethememe.client.render.MinedEntityItemRenderer.getInstance();
            }
        });
    }
}
