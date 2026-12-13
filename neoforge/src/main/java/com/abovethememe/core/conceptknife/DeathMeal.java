package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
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

    private static final TagKey<Item> FEED=TagKey.create(Registries.ITEM,
            ResourceLocation.tryParse("abovethememe:animal_feed"));

    private final ServerPlayer eater;
    private final ItemStack serving;
    private boolean finished;

    private DeathMeal(ServerPlayer eater,ItemStack serving) {
        this.eater=eater;
        this.serving=serving;
    }

    public static boolean has(ItemStack stack) {
        return !stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).hasUUID(TAG);
    }

    private static boolean canEat(ItemStack stack) {
        return NativeMeal.has(stack) || ConceptItemGrafting.hasGraftedFood(stack)
                || AuthorAnnotationManager.isEdibleOverride(stack)
                || (!NativeMeal.cut(stack) && FoodEffectTransfer.nativeMeal(stack));
    }

    static boolean bind(RuleLayer.Focus f,UUID id,boolean fromHeldMob) {
        if (f.block()) return CakeBreath.bind(f,id,fromHeldMob);
        var food=f.stack();
        if (food.getCount()!=1 || ConceptRules.special(food) || has(food)
                || !(food.is(FEED) || canEat(food))) return false;
        UUID token=BreathLedger.get(f.level().getServer()).bind(id,fromHeldMob,null,f.actor().getUUID());
        if (token==null) return false;
        StackData.getOrCreateTag(food).putUUID(TAG,token);
        return true;
    }

    static ItemStack sever(ServerLevel level,ItemStack food) {
        if (food.getCount()!=1 || !has(food)) return ItemStack.EMPTY;
        var paper=paper(BreathLedger.get(level.getServer()).detach(StackData.getTag(food).getUUID(TAG)));
        StackData.removeTagKey(food, TAG);
        return paper;
    }

    static ItemStack paper(UUID id) {
        if (id==null) return ItemStack.EMPTY;
        var paper=ConceptRules.paper("process:"+KEY,"死亡 · 最后一息",
                "接给单份食物、饲料或已放下的蛋糕。仅第一次真正进食致死。拆掉蛋糕可持刀按 X 领回。");
        StackData.getOrCreateTag(paper).putUUID("id",id);
        return paper;
    }

    static InteractionResult feed(Animal animal,Player feeder,ItemStack food,Supplier<InteractionResult> original) {
        if (!(feeder instanceof ServerPlayer player) || !animal.isFood(food)) return original.get();
        if (!player.isAlive() || !PairRelations.near(player,animal) || animal.isInvulnerable())
            return InteractionResult.FAIL;
        int count=food.getCount();
        UUID id=StackData.getTag(food).getUUID(TAG);
        InteractionResult result=original.get();
        if (result.consumesAction() && food.getCount()<count && !player.getAbilities().instabuild) {
            unmark(food,id);
            if (BreathLedger.get(player.serverLevel().getServer()).consume(id)
                    && PairRelations.near(player,animal) && !animal.isInvulnerable()) endLife(animal);
        }
        return result;
    }

    public static void describe(ItemStack stack,List<Component> tooltip) {
        if (has(stack)) tooltip.add(Component.literal("死亡 · 食用或喂食成功后立即死亡")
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
        if (!BreathLedger.get(player.serverLevel().getServer()).consume(id)) return result;
        var meal=ACTIVE.get();
        if (meal!=null && meal.eater==player && meal.serving==stack) meal.finished=true;
        else endLife(player);
        return result;
    }

    // Native meals run through a borrowed item. Only settle after it has actually completed.
    static void settled(LivingEntity user,ItemStack carrier) {
        if (user instanceof ServerPlayer player && !player.isSpectator() && has(carrier)) {
            UUID id=StackData.getTag(carrier).getUUID(TAG);
            StackData.removeTagKey(carrier, TAG);
            if (BreathLedger.get(player.serverLevel().getServer()).consume(id)) endLife(player);
        }
    }

    private static void unmark(ItemStack stack,UUID id) {
        if (has(stack) && id.equals(StackData.getTag(stack).getUUID(TAG))) StackData.removeTagKey(stack, TAG);
    }

    static void endLife(LivingEntity eater) {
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
