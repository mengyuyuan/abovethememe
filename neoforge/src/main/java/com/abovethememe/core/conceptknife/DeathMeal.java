package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** The captured death leaves the original mob at graft time. The new carrier never
 * needs its former world, owner or entity to remain loaded. */
public final class DeathMeal {
    private static final String TAG = "abovethememe:death_meal";
    static final String KEY = "death_meal";

    private final ServerPlayer eater;
    private final ItemStack serving;
    private boolean finished;

    private DeathMeal(ServerPlayer eater,ItemStack serving) {
        this.eater=eater;
        this.serving=serving;
    }

    public static boolean has(ItemStack stack) {
        return StackData.hasTag(stack) && StackData.getTag(stack).hasUUID(TAG);
    }

    private static boolean canEat(ItemStack stack) {
        return NativeMeal.has(stack) || ConceptItemGrafting.hasGraftedFood(stack)
                || AuthorAnnotationManager.isEdibleOverride(stack)
                || (!NativeMeal.cut(stack) && FoodEffectTransfer.nativeMeal(stack));
    }

    static boolean bind(ItemStack food, UUID id) {
        if (food.getCount()!=1 || ConceptRules.special(food) || has(food) || !canEat(food)) return false;
        StackData.getOrCreateTag(food).putUUID(TAG,id);
        return true;
    }

    static ItemStack sever(ItemStack food) {
        if (food.getCount()!=1 || !has(food)) return ItemStack.EMPTY;
        var paper = ConceptRules.paper("process:"+KEY,"死亡 · 最后一息",
                "接给一份食物或饮品。玩家吃完或喝完立即死亡。");
        StackData.getOrCreateTag(paper).putUUID("id",StackData.getTag(food).getUUID(TAG));
        StackData.removeTagKey(food, TAG);
        return paper;
    }

    public static void describe(ItemStack stack,List<Component> tooltip) {
        if (has(stack)) tooltip.add(Component.literal("死亡 · 玩家食用完毕立即死亡")
                .withStyle(ChatFormatting.RED,ChatFormatting.BOLD));
    }

    // On normal use the bowl/bottle is put back into the hand *after* finishUsingItem.
    // Delay only until that same call to completeUsingItem returns, before the next tick.
    private static final ThreadLocal<DeathMeal> ACTIVE = new ThreadLocal<>();

    public static void complete(LivingEntity user, Runnable original) {
        var stack=user.getUseItem();
        if (!(user instanceof ServerPlayer player) || !has(stack) || !player.isUsingItem()
                || player.getItemInHand(player.getUsedItemHand())!=stack) {
            original.run();
            return;
        }
        var previous=ACTIVE.get();
        var meal=new DeathMeal(player,stack);
        ACTIVE.set(meal);
        try {
            original.run();
        } finally {
            if (previous==null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
        if (meal.finished) endLife(player);
    }

    public static ItemStack finish(ItemStack stack, LivingEntity user, Supplier<ItemStack> original) {
        if (!(user instanceof ServerPlayer player) || !has(stack) || player.isSpectator()
                || !player.isAlive() || NativeMeal.has(stack) || !canEat(stack)
                || ConceptItemGrafting.hasActiveProxyUse(stack)) return original.get();
        UUID id=StackData.getTag(stack).getUUID(TAG);
        var result=original.get();
        // A reusable food, a creative stack or a replacement item must not retain a second dose.
        unmark(stack,id);
        if (result!=stack) unmark(result,id);
        var meal=ACTIVE.get();
        if (meal!=null && meal.eater==player && meal.serving==stack) meal.finished=true;
        else endLife(player);
        return result;
    }

    // Native meals run through a borrowed item. Only settle after it has actually completed.
    static void settled(LivingEntity user,ItemStack carrier) {
        if (user instanceof ServerPlayer player && !player.isSpectator() && has(carrier)) {
            StackData.removeTagKey(carrier, TAG);
            endLife(player);
        }
    }

    private static void unmark(ItemStack stack,UUID id) {
        if (has(stack) && id.equals(StackData.getTag(stack).getUUID(TAG))) StackData.removeTagKey(stack, TAG);
    }

    private static void endLife(ServerPlayer eater) {
        if (!eater.isAlive() || eater.isSpectator()) return;
        var cause=new DamageSource(eater.damageSources().genericKill().typeHolder()) {
            @Override public Component getLocalizedDeathMessage(LivingEntity victim) {
                return Component.translatable("death.attack.abovethememe.last_breath",victim.getDisplayName());
            }
        };
        // A concept kill skips hurt(). Record the cause so the death screen does not blame an earlier hit.
        eater.getCombatTracker().recordDamage(cause,eater.getHealth());
        ModMechanicSeverHandler.forceConceptKill(eater,cause);
    }
}
