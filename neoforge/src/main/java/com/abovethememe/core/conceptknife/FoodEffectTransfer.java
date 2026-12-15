package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** One server-side dose per successfully completed meal. Retain only the effect data while
 * the source item is eaten, replaced by a container, or clears its native set of effects. */
public final class FoodEffectTransfer {
    public static final String CHANCE = "food_effect_chance";

    /** Preserve low and zero modifiers. A missing value on legacy sheets used the default. */
    public static float saturation(float value) {
        return Float.isFinite(value) ? Math.max(0.0f,value) : 0.0f;
    }

    public static float saturation(CompoundTag data, String key) {
        return data.contains(key,Tag.TAG_ANY_NUMERIC) ? saturation(data.getFloat(key)) : 0.2f;
    }
    // A fixed recipient uses the eater's draw exactly once. Ordinary doses are
    // shared with the eater and each accepted target of the meal's area.
    record Dose(MobEffectInstance effect, CompoundTag paper, @Nullable LivingEntity recipient) {}
    private static final ThreadLocal<Meal> ACTIVE = new ThreadLocal<>();

    private static final class Meal {
        final LivingEntity consumer;
        final ItemStack stack;
        final List<Dose> effects;
        final List<CompoundTag> skills;
        final CompoundTag hits;
        final int count;
        final net.minecraft.world.item.Item host;
        final BatchPlan.Meal batch;
        boolean confirmed;
        Meal(LivingEntity consumer, ItemStack stack, List<Dose> effects, List<CompoundTag> skills) {
            this.consumer = consumer;
            this.stack = stack;
            this.effects = effects;
            this.skills = skills;
            this.hits = MiningGrants.on(stack);
            this.count = stack.getCount();
            this.host = stack.getItem();
            this.batch = BatchPlan.Meal.capture(stack);
        }
        void apply(@Nullable LivingEntity source) {
            NativeHit.meal(consumer,source,hits,stack.getCount()<count,host,batch==null ? null : effects);
            MealSkills.finish(consumer,skills,stack.getCount()<count);
            if (batch==null) serve(source,consumer);
            else batch.distribute(consumer,consumer.getRandom()::nextFloat,target->serve(source,target));
        }
        private void serve(@Nullable LivingEntity source,LivingEntity target) {
            for (var dose : effects) {
                if (dose.recipient!=null && target!=consumer) continue;
                var recipient=dose.recipient==null ? target : dose.recipient;
                if (roll(consumer,chance(dose.paper)) && EffectRoutes.allowed(source==null ? consumer : source,recipient,dose.paper))
                    CarrierEffects.apply(source,recipient,dose.effect);
            }
        }
    }

    private FoodEffectTransfer() {}

    public static float chance(CompoundTag tag) {
        return tag.contains(CHANCE,Tag.TAG_ANY_NUMERIC) ? clamp(tag.getFloat(CHANCE)) : 1f;
    }

    static float clamp(float chance) {
        return Float.isFinite(chance) ? Math.min(1f,Math.max(0f,chance)) : 0f;
    }

    public static String chanceLabel(CompoundTag tag) {
        float chance = chance(tag);
        if (chance >= 1f) return "";
        var percent = new java.math.BigDecimal(Float.toString(chance)).movePointRight(2).stripTrailingZeros();
        return " · 食用概率 " + percent.toPlainString() + "%";
    }

    private static boolean roll(LivingEntity eater,float chance) {
        return chance >= 1f || chance > 0f && eater.getRandom().nextFloat() < chance;
    }

    public static boolean applyEaten(@Nullable LivingEntity source, LivingEntity eater, CompoundTag paper) {
        if (eater.level().isClientSide || !roll(eater,chance(paper))) return false;
        var spec = CarrierEffects.read(paper,"");
        return spec != null && CarrierEffects.apply(source,eater,spec);
    }

    /** FoodProperties bundles store ordinary, possibly modded instances and independent chances. */
    public static void applyIngredients(LivingEntity eater, ListTag ingredients) {
        if (eater.level().isClientSide) return;
        for (int i=0; i<ingredients.size(); i++) {
            var tag = ingredients.getCompound(i);
            if (!roll(eater,tag.contains("prob") ? clamp(tag.getFloat("prob")) : 1f)) continue;
            var effect = MobEffectInstance.load(tag);
            if (effect != null) CarrierEffects.apply(eater,eater,effect);
        }
    }

    public static boolean nativeMeal(ItemStack stack) {
        if (ItemMechanicInspector.isFoodSevered(stack) || ItemMechanicInspector.isSpecialSevered(stack)) return false;
        if (StackData.isEdible(stack)) return true;
        UseAnim animation = stack.getItem().getUseAnimation(stack);
        return animation == UseAnim.DRINK || animation == UseAnim.EAT;
    }

    public static boolean consumable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (StackData.isEdible(stack) || ConceptItemGrafting.hasGraftedFood(stack) || AuthorAnnotationManager.isEdibleOverride(stack)) return true;
        var animation = stack.getUseAnimation();
        return animation == UseAnim.EAT || animation == UseAnim.DRINK;
    }

    public static String instructions(ItemStack stack) {
        if (FoodBlockEffects.isFood(stack)) return "放下后，每成功吃一口，效果作用于吃的人";
        if (consumable(stack)) {
            var grants=MiningGrants.on(stack);
            if (grants!=null) for (String key:grants.getAllKeys()) {
                var state=grants.getCompound(key);
                if (TriggerRoutes.mode(state)!=TriggerRoutes.DEFAULT || RecipientRoutes.mode(state)!=RecipientRoutes.ORIGINAL)
                    return "吃完时按每条特性的接法结算。未改接的效果仍给食用者。";
            }
            return "吃完或喝完后，所有附加效果作用于食用者，包括负面效果";
        }
        return "";
    }

    @Nullable private static Meal snapshot(LivingEntity consumer,ItemStack stack) {
        if (consumer.level().isClientSide) return null;
        boolean hits=NativeHit.present(MiningGrants.on(stack));
        if (!hits && !ConceptItemGrafting.hasAnyGraft(stack)) return null;
        var list = ConceptItemGrafting.getGraftedTraitsTag(stack);
        List<Dose> doses = new ArrayList<>();
        List<CompoundTag> skills = new ArrayList<>();
        for (int i=0;i<list.size();i++) {
            var descriptor = list.getCompound(i);
            if (MealSkills.attached(descriptor)) skills.add(descriptor.getCompound("paperTag").copy());
            var effect = CarrierEffects.fromDescriptor(descriptor);
            if (effect != null) doses.add(new Dose(effect,descriptor.getCompound("paperTag").copy(),null));
        }
        return !hits && doses.isEmpty() && skills.isEmpty() ? null : new Meal(consumer,stack,doses,skills);
    }

    private static void restore(@Nullable Meal previous) {
        if (previous == null) ACTIVE.remove();
        else ACTIVE.set(previous);
    }

    /** For vanilla eat() and mods calling it directly, with no outer finishUsingItem call. */
    public static void consumed(LivingEntity consumer, ItemStack stack) {
        Meal current = ACTIVE.get();
        if (current != null && current.consumer == consumer && (current.stack == stack
                || ItemStack.isSameItemSameComponents(current.stack,stack))) {
            current.confirmed = true;
            return;
        }
        Meal meal = snapshot(consumer,stack);
        if (meal != null) meal.apply(consumer);
    }

    public static ItemStack finish(LivingEntity consumer,ItemStack stack,Supplier<ItemStack> original) {
        Meal previous = ACTIVE.get();
        if (previous != null && previous.stack == stack && previous.consumer == consumer) return original.get();
        var meal = snapshot(consumer,stack);
        // A nutrition sheet on an actual food must not replace its finish hook, lose the
        // serving bowl or make a one-use meal infinitely reusable.
        CompoundTag nutrition = ConceptItemGrafting.hasGraftedFood(stack) && nativeMeal(stack)
                ? StackData.getTag(stack).getCompound(ConceptItemGrafting.TAG_GRAFTED_FOOD).copy() : null;
        if (meal == null && nutrition == null || !consumable(stack)) return original.get();
        int hunger = consumer instanceof Player p ? p.getFoodData().getFoodLevel() : 0;
        float saturation = consumer instanceof Player p ? p.getFoodData().getSaturationLevel() : 0;
        if (meal != null) ACTIVE.set(meal);
        ItemStack result;
        try {
            result = original.get();
        } finally {
            restore(previous);
        }
        if (nutrition != null && consumer.isAlive()) {
            if (consumer instanceof Player player) {
                var food = player.getFoodData();
                int base = Math.min(20,Math.max(0,nutrition.getInt("nutrition")));
                int more = Math.min(20,hunger + base) - food.getFoodLevel();
                if (more > 0) food.eat(more,0);
                float extra = Math.min(food.getFoodLevel(),saturation + base * 2 * saturation(nutrition,"saturation"));
                if (extra > food.getSaturationLevel() && food.getFoodLevel() > hunger) food.setSaturation(extra);
            }
            applyIngredients(consumer,nutrition.getList("effects",Tag.TAG_COMPOUND));
        }
        if (meal != null) meal.apply(consumer);
        return result;
    }

    /** Enclose the actual mob interaction, not arbitrary right-clicks or food held nearby.
     * Species with custom feeding code can consume directly instead of calling Animal.usePlayerItem. */
    public static InteractionResult feed(Animal animal,Player feeder,InteractionHand hand,
                                         Supplier<InteractionResult> original) {
        ItemStack food = feeder.getItemInHand(hand);
        return OrbRelations.feed(animal,food,()->DeathMeal.has(food)
                ? DeathMeal.feed(animal,feeder,food,() -> feedEffects(animal,feeder,food,original))
                : feedEffects(animal,feeder,food,original));
    }

    private static InteractionResult feedEffects(Animal animal,Player feeder,ItemStack food,
                                                  Supplier<InteractionResult> original) {
        var meal = snapshot(animal,food);
        if (meal == null || !animal.isFood(food)) return original.get();
        int before = food.getCount(), age = animal.getAge();
        boolean love = animal.isInLove();
        float health = animal.getHealth();
        Meal previous = ACTIVE.get();
        ACTIVE.set(meal);
        InteractionResult result;
        try {
            result = original.get();
        } finally {
            restore(previous);
        }
        if (result.consumesAction() && (meal.confirmed || food.getCount() < before
                || animal.getHealth() > health || animal.getAge() > age || (!love && animal.isInLove())))
            meal.apply(feeder);
        return result;
    }

    public static void acceptedFeed(Animal animal,Player feeder,ItemStack food,Runnable original) {
        Meal current = ACTIVE.get();
        if (current != null && current.stack == food && current.consumer == animal) {
            original.run();
            current.confirmed = true;
            return;
        }
        var meal = snapshot(animal,food);
        original.run();
        if (meal != null) meal.apply(feeder);
    }
}
