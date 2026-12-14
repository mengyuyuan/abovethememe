package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** One representation for effect papers, held items, armor, projectile payloads and placed blocks. */
public final class CarrierEffects {
    static final String KIND = "equipped_effect";
    private static final String AMBIENT = "effect_ambient", VISIBLE = "effect_visible", ICON = "effect_icon";
    private static final EquipmentSlot[] SLOTS = { EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
    private CarrierEffects() {}
    private static final ThreadLocal<Boolean> APPLYING = new ThreadLocal<>();

    public static void appearance(CompoundTag out, MobEffectInstance effect) {
        out.putBoolean(AMBIENT, effect.isAmbient());
        out.putBoolean(VISIBLE, effect.isVisible());
        out.putBoolean(ICON, effect.showIcon());
    }

    static void copyAppearance(CompoundTag from, CompoundTag to) {
        for (String key : new String[]{AMBIENT, VISIBLE, ICON}) {
            if (from.contains(key, Tag.TAG_ANY_NUMERIC)) to.putBoolean(key, from.getBoolean(key));
        }
    }

    static MobEffectInstance instance(MobEffect type, int duration, int amplifier, CompoundTag tag) {
        int ticks = duration == MobEffectInstance.INFINITE_DURATION ? duration : Math.max(1, duration);
        return new MobEffectInstance(com.abovethememe.port.Port.effect(type), type.isInstantenous() ? 1 : ticks, Mth.clamp(amplifier, 0, 255),
                tag.getBoolean(AMBIENT), !tag.contains(VISIBLE) || tag.getBoolean(VISIBLE),
                !tag.contains(ICON) || tag.getBoolean(ICON));
    }

    @Nullable static MobEffectInstance read(CompoundTag paper, String fallbackId) {
        String id = paper.getString(TAG_EFFECT_ID);
        ResourceLocation key = ResourceLocation.tryParse(id.isEmpty() ? fallbackId : id);
        MobEffect type = key == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(key);
        if (type == null) return null;
        return instance(type, paper.contains(TAG_EFFECT_DUR) ? paper.getInt(TAG_EFFECT_DUR) : 200,
                paper.getInt(TAG_EFFECT_AMP), paper);
    }

    @Nullable static MobEffectInstance fromDescriptor(CompoundTag entry) {
        String id = entry.getString("effectId");
        if (id.isEmpty() && !KIND_EFFECT.equals(entry.getString("graftKind"))) return null;
        return read(entry.getCompound("paperTag"), id);
    }

    static String effectLabel(CompoundTag tag) {
        var spec=read(tag,"");
        if (spec==null) return tag.getString(TAG_EFFECT_ID);
        return spec.getEffect().value().getDisplayName().getString()+" "+(spec.getAmplifier()+1)+" 级 · "
                +durationLabel(spec)+FoodEffectTransfer.chanceLabel(tag);
    }

    static String durationLabel(MobEffectInstance spec) {
        if (spec.getEffect().value().isInstantenous()) return "瞬间";
        if (spec.isInfiniteDuration()) return "永久";
        int ticks = Math.max(1, spec.getDuration());
        if (ticks % 20 == 0) return ticks / 20 + " 秒";
        return ticks + " 刻";
    }

    static String itemInstructions(ItemStack stack, CompoundTag descriptor) {
        if (MealSkills.onFood(stack,descriptor)) return "吃完或喝完时由食用者朝视线施放，吃前可切回原纸";
        var tag = descriptor.getCompound("paperTag");
        if (UpgradePart.paper(tag)) return UpgradePart.hint(tag);
        if (MountArmor.paper(tag)) return MountArmor.hint(tag);
        if (LoomPattern.paper(tag)) return LoomPattern.hint(tag);
        if (NativeMeal.paper(tag)) return NativeMeal.hint(tag);
        if (ArmorShell.paper(tag)) return ArmorShell.hint(tag)+"\n切回保留当前损耗";
        if (IngredientPower.paper(tag)) return "按原材料的配方消耗这件物品 · 容器依配方返还\n切下可取回材料纸";
        if (ItemPowerActivation.lends(tag)) return ItemPowerActivation.loanHint(tag) + "\n切下保留当前物品状态";
        if (BlockEssence.isPaper(tag)) return BlockEssence.instructions(BlockEssence.family(tag), true) + "\n切下可取回原生方块特性";
        MobEffectInstance spec = fromDescriptor(descriptor);
        if (spec == null) return "切下即可无损拆回为特性纸";
        String meal = FoodEffectTransfer.instructions(stack);
        if (!meal.isEmpty()) return meal + FoodEffectTransfer.chanceLabel(tag) + "\n切下可取回原效果纸";
        String target = DirectionRules.selfTarget(descriptor,spec.getEffect().value().isBeneficial()) ? "自身" : "瞄准目标";
        return "手持或穿戴 · V 选择 · G 施放至" + target + "\n切下可取回原效果纸";
    }

    /** The skill key is an address, never a dose supplied by the client. Re-read the equipped slot on cast. */
    static void appendEquipped(LivingEntity entity, Set<String> out) {
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!StackData.hasTag(stack)) continue;
            var list = ConceptItemGrafting.getGraftedTraitsTag(stack);
            for (int i = 0; i < Math.min(64, list.size()); i++) {
                MobEffectInstance effect = fromDescriptor(list.getCompound(i));
                if (effect == null) continue;
                String name = effect.getEffect().value().getDisplayName().getString().replace('|', ' ');
                String label = switch (slot) {
                    case BODY -> "兽甲";
                    case MAINHAND -> "主手";
                    case OFFHAND -> "副手";
                    case HEAD -> "头部";
                    case CHEST -> "胸部";
                    case LEGS -> "腿部";
                    case FEET -> "脚部";
                };
                out.add(KIND + "|" + address(slot, i, effect) + "|" + label + " · " + name
                        + (effect.getAmplifier() == 0 ? "" : " " + (effect.getAmplifier() + 1))
                        + (DirectionRules.selfTarget(list.getCompound(i),effect.getEffect().value().isBeneficial()) ? " · 自身" : " · 瞄准"));
            }
        }
    }

    private static String address(EquipmentSlot slot, int i, MobEffectInstance spec) {
        return slot.getName() + ";" + i + ";" + net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(spec.getEffect().value())
                + ";" + spec.getAmplifier() + ";" + spec.getDuration();
    }

    static boolean cast(ServerLevel level, ServerPlayer actor, String address) {
        if (actor.level() != level || actor.isSpectator() || !actor.isAlive() || address.length() > 320) return false;
        String[] parts = address.split(";", 3);
        if (parts.length != 3) return false;
        int index;
        try { index = Integer.parseInt(parts[1]); }
        catch (NumberFormatException invalid) { return false; }
        if (index < 0 || index >= 64) return false;
        for (EquipmentSlot slot : SLOTS) {
            if (!slot.getName().equals(parts[0])) continue;
            var list = ConceptItemGrafting.getGraftedTraitsTag(actor.getItemBySlot(slot));
            if (index >= list.size()) return false;
            MobEffectInstance effect = fromDescriptor(list.getCompound(index));
            if (effect == null || !address(slot, index, effect).equals(address)) return false;
            LivingEntity target = actor;
            if (!DirectionRules.selfTarget(list.getCompound(index),effect.getEffect().value().isBeneficial())) {
                target = NativeMobMechanicEngine.findAimedLivingEntity(level, actor, 32, actor.getEyePosition(), actor.getLookAngle());
                if (target == null || KnifeCombatMemory.protectedTarget(actor, target)
                        || !ConceptKnifeDispatcher.canPlayerConceptAttack(actor, target)) {
                    ConceptSight.tell(actor, Component.literal("请瞄准 32 格内可见的非友方目标"), true);
                    return false;
                }
            }
            return apply(actor, target, effect);
        }
        return false;
    }

    /** Invoke the registered effect itself. Its real instant callback must run only once. */
    static boolean apply(@Nullable LivingEntity source, LivingEntity target, MobEffectInstance spec) {
        if (target == null || spec == null || !target.isAlive() || target.level().isClientSide || APPLYING.get() != null) return false;
        APPLYING.set(Boolean.TRUE);
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try {
            if (spec.getEffect().value().isInstantenous()) {
                spec.getEffect().value().applyInstantenousEffect(source, source, target, spec.getAmplifier(), 1.0);
                return true;
            }
            return target.addEffect(new MobEffectInstance(spec.getEffect(), spec.getDuration(), spec.getAmplifier(),
                    spec.isAmbient(), spec.isVisible(), spec.showIcon()), source);
        } finally {
            APPLYING.remove();
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }
    }
}
