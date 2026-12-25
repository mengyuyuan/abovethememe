package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.EventHooks;

import java.util.function.Consumer;

/** Outside a callback the real carrier remains in hand. Inside, vanilla and
 * Forge see the original food, including its changing NBT and return stack. */
public final class NativeMealUse {
    public interface Access {
        NativeMealUse abovethememe$meal();
        void abovethememe$meal(NativeMealUse session);
    }
    private static final ThreadLocal<NativeMealUse> ACTIVE=new ThreadLocal<>();
    private final ItemStack host, source;
    private final CompoundTag descriptor;
    private final InteractionHand hand;
    private boolean completed;

    private NativeMealUse(ItemStack host,ItemStack source,InteractionHand hand) {
        this.host=host;
        this.source=source;
        this.hand=hand;
        this.descriptor=NativeMeal.row(host).copy();
    }
    static boolean replaying() { return ACTIVE.get()!=null; }
    public static boolean busy(ItemStack host) {
        return ACTIVE.get()!=null && ACTIVE.get().host==host;
    }
    private static BorrowedEquipment open(LivingEntity user,InteractionHand hand,ItemStack meal) {
        int slot=BorrowedEquipment.index(user,hand==InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        return BorrowedEquipment.open(user,slot,meal);
    }

    public static InteractionResultHolder<ItemStack> start(Player user,InteractionHand hand,ItemStack host) {
        var meal=NativeMeal.preview(host);
        if (meal.isEmpty() || user.getItemInHand(hand)!=host || user.isUsingItem()
                || user.getCooldowns().isOnCooldown(meal.getItem()) || ACTIVE.get()!=null)
            return InteractionResultHolder.fail(host);
        var session=new NativeMealUse(host,meal,hand);
        ACTIVE.set(session);
        try (var scope=open(user,hand,meal)) {
            var result=meal.use(user.level(),user,hand);
            if (user.isUsingItem() && user.getUseItem()==meal && scope.result()==meal && !meal.isEmpty()) {
                ((Access)user).abovethememe$meal(session);
                return new InteractionResultHolder<>(result.getResult(),host);
            }
            if (user.isUsingItem()) user.stopUsingItem();
        } catch (RuntimeException | LinkageError e) {
            user.stopUsingItem();
            AboveTheMemeMod.LOGGER.warn("Cannot start native meal {}",meal,e);
        } finally {
            BorrowedUseAccess.substitute(user,meal,host);
            ACTIVE.remove();
        }
        return InteractionResultHolder.fail(host);
    }

    /** Run the real use loop, including the Forge Finish event and any edits to
     * its result. Only the outer callback settles the returned bowl or bottle. */
    public static boolean drive(LivingEntity user,ItemStack held,boolean finish,Consumer<ItemStack> action) {
        var current=ACTIVE.get();
        if (current!=null) {
            if (finish && current.source==held) {
                action.accept(held);
                current.completed=!user.isUsingItem();
                return true;
            }
            return false;
        }
        var access=(Access)user;
        var session=access.abovethememe$meal();
        if (session==null && !NativeMeal.has(held)) return false;
        var hand=user.getUsedItemHand();
        if (held!=user.getItemInHand(hand) || held.getCount()!=1 || user.getUseItem()!=held
                || session!=null && (session.hand!=hand || session.host!=held && !user.level().isClientSide
                        || !session.descriptor.equals(NativeMeal.row(held)))) {
            user.stopUsingItem();
            return true;
        }
        if (session==null) {
            var source=NativeMeal.preview(held);
            if (source.isEmpty()) {
                user.stopUsingItem();
                return true;
            }
            session=new NativeMealUse(held,source,hand);
            access.abovethememe$meal(session);
        }
        var meal=session.source;
        ItemStack result;
        ACTIVE.set(session);
        BorrowedUseAccess.substitute(user,held,meal);
        try (var slot=open(user,hand,meal)) {
            action.accept(meal);
            if (finish) session.completed=!user.isUsingItem();
            result=slot.result();
        } catch (RuntimeException | LinkageError e) {
            user.stopUsingItem();
            if (meal.isEmpty() && !user.level().isClientSide && !creative(user)
                    && session.descriptor.equals(NativeMeal.row(held)))
                ConceptItemGrafting.discardConsumedPower(held,NativeMeal.row(held));
            AboveTheMemeMod.LOGGER.warn("Native meal callback failed for {}",meal,e);
            return true;
        } finally {
            BorrowedUseAccess.substitute(user,meal,held);
            ACTIVE.remove();
        }
        if (session.completed) session.settle(user,held,result);
        return true;
    }

    public static void direct(LivingEntity user,ItemStack host) {
        if (ACTIVE.get()!=null || user.level().isClientSide) return;
        var meal=NativeMeal.preview(host);
        if (meal.isEmpty()) return;
        var hand=user.getOffhandItem()==host ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        var session=new NativeMealUse(host,meal,hand);
        ACTIVE.set(session);
        ItemStack result;
        try (var slot=open(user,hand,meal)) {
            result=meal.finishUsingItem(user.level(),user);
        } finally { ACTIVE.remove(); }
        session.settle(user,host,result);
    }

    private void settle(LivingEntity user,ItemStack carrier,ItemStack result) {
        if (user.level().isClientSide || !descriptor.equals(NativeMeal.row(carrier))) return;
        if (!creative(user)) {
            var row=NativeMeal.row(carrier);
            if (returned(user,result,row.getCompound("paperTag"))==Serving.USED)
                ConceptItemGrafting.discardConsumedPower(carrier,row);
        }
        ConceptItemGrafting.applyAllGraftedEffectsOnConsume(user.level(),user,carrier);
        DeathMeal.settled(user,carrier);
    }

    static boolean creative(LivingEntity user) {
        return user instanceof Player p && p.getAbilities().instabuild;
    }

    public enum Serving { FAILED, USED, RETAINED }

    /** The source mod decides whether food runs out. Reusable provisions can
     * return themselves, with updated NBT. Never mint a second physical item. */
    private static Serving returned(LivingEntity user,ItemStack result,CompoundTag data) {
        if (result==null || result.isEmpty()) return Serving.USED;
        var key=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(result.getItem());
        if (key!=null && key.toString().equals(data.getString(com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID))) {
            return NativeMeal.remember(data,result) ? Serving.RETAINED : Serving.USED;
        }
        var remainder=result.copy();
        if (user instanceof Player p) {
            if (!p.getInventory().add(remainder)) p.drop(remainder,false);
        } else user.spawnAtLocation(remainder);
        return Serving.USED;
    }

    public static Serving feed(LivingEntity target,ItemStack paper) {
        if (target.isSpectator() || !NativeMeal.paper(StackData.getTag(paper)) || ConceptItemGrafting.hasAnyGraft(paper))
            return Serving.FAILED;
        return serve(target,StackData.getTag(paper));
    }

    /** Hand feeding and sharing from a block are immediate. Apply hunger
     * restrictions first and give event listeners the original result. */
    static Serving serve(LivingEntity target,CompoundTag paper) {
        if (target.level().isClientSide || !target.isAlive() || target.isUsingItem() || ACTIVE.get()!=null) return Serving.FAILED;
        var meal=NativeMeal.proxy(paper);
        if (meal.isEmpty()) return Serving.FAILED;
        var food=meal.getFoodProperties(target);
        if (food==null || target instanceof Player p && (!p.canEat(food.canAlwaysEat())
                || p.getCooldowns().isOnCooldown(meal.getItem()))) return Serving.FAILED;
        ItemStack result;
        try (var slot=open(target,InteractionHand.MAIN_HAND,meal)) {
            var copy=meal.copy();
            // Instant foods can declare zero use ticks. Hand feeding is already immediate,
            // but still let a cancelled start event veto the meal before finishUsingItem.
            int duration = meal.getUseDuration(target);
            if (duration < 0 || EventHooks.onItemUseStart(target,meal,Math.max(1,duration)) <= 0) return Serving.FAILED;
            result=EventHooks.onItemUseFinish(target,copy,0,meal.finishUsingItem(target.level(),target));
        } catch (RuntimeException | LinkageError e) {
            AboveTheMemeMod.LOGGER.warn("Cannot serve native meal {}",meal,e);
            return meal.isEmpty() && !creative(target) ? Serving.USED : Serving.FAILED;
        }
        return creative(target) ? Serving.RETAINED : returned(target,result,paper);
    }
}
