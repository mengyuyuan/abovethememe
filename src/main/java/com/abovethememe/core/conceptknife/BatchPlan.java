package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/** A draw belongs to the current batch. Moving its paper moves the pending result with it. */
public final class BatchPlan {
    static final String ROLL="abovethememe:batch_roll", COUNT="abovethememe:batch_volley",
            RADIUS="abovethememe:batch_radius", REMOVED="abovethememe:cut_beacon_range";

    public interface BeaconLevels { int above$levels(); }

    public static double beaconRadius(Level level,BlockPos pos,double vanilla) {
        return level.getBlockEntity(pos) instanceof BeaconBlockEntity beacon
                && beacon.getPersistentData().getBoolean(REMOVED) ? 0 : vanilla;
    }

    public static final String[][] OPTIONS={{"原值","25%","50%","75%","100%"},{"每次 / 每波","逐个目标"}};
    public static boolean valid(int bits) { return bits>=0 && bits<16 && (bits&7)<OPTIONS[0].length; }
    public static String preview(int bits) {
        return ((bits&8)==0 ? "每次产蛋或整波食用只抽一次" : "每个目标独立抽取，产蛋只有一个目标")
                +" · "+OPTIONS[0][bits&7];
    }
    static float chance(CompoundTag roll) {
        int choice=roll.getInt("mode")&7;
        return choice==0 ? FoodEffectTransfer.clamp(roll.getFloat("base")) : choice*.25f;
    }
    static String percent(float value) {
        return new java.math.BigDecimal(Float.toString(value)).movePointRight(2).stripTrailingZeros().toPlainString()+"%";
    }
    private static boolean hit(CompoundTag roll,DoubleSupplier random) {
        if (roll.isEmpty()) return true;
        if (roll.hasUUID("batch")) return roll.getBoolean("hit");
        float rate=chance(roll);
        return rate>=1 || rate>0 && random.getAsDouble()<rate;
    }

    public static void prepare(Chicken hen) {
        if (hen.level().isClientSide || !hen.isAlive() || hen.isBaby() || hen.isChickenJockey()) return;
        var data=hen.getPersistentData();
        if (!data.contains(ROLL) || !data.contains(COUNT)) return;
        var roll=data.getCompound(ROLL);
        if (!roll.hasUUID("batch")) start(roll,hen.getRandom()::nextFloat);
    }

    static void start(CompoundTag roll,DoubleSupplier random) {
        if (roll.hasUUID("batch")) return;
        roll.putBoolean("hit",hit(roll,random));
        roll.putUUID("batch",UUID.randomUUID());
    }

    /** Only change the one actual egg drop. Other mods can suppress or replace it. */
    public static void laid(Chicken hen,ItemEntity drop) {
        if (hen.level().isClientSide) return;
        var data=hen.getPersistentData();
        // EggClockMixin passes the actual output of the laying call. A mod can
        // replace the vanilla egg, so finish this batch against that stack.
        if (!data.contains(COUNT) || drop==null || drop.getItem().isEmpty()) return;
        if (data.contains(ROLL)) {
            var roll=data.getCompound(ROLL);
            start(roll,hen.getRandom()::nextFloat);
            boolean won=roll.getBoolean("hit");
            roll.remove("batch");
            roll.remove("hit");
            if (!won) return;
        }
        var result=drop.getItem();
        if (result.getCount()==1 && result.getMaxStackSize()>=3) drop.setItem(result.copyWithCount(3));
    }

    /** Snapshot before the last bite empties the stack. Keep the original, independent ingredient rolls. */
    record Meal(CompoundTag roll,int radius) {
        static Meal capture(ItemStack stack) {
            var data=ConceptRules.data(stack);
            if (data==null || !data.contains(ROLL) && !data.contains(RADIUS)) return null;
            return new Meal(data.getCompound(ROLL).copy(),Math.max(0,Math.min(50,data.getInt(RADIUS))));
        }

        void distribute(LivingEntity eater,DoubleSupplier random,Consumer<LivingEntity> serve) {
            if (!(eater.level() instanceof ServerLevel level)) return;
            boolean each=(roll.getInt("mode")&8)!=0;
            if (!each && !hit(roll,random)) return;
            List<LivingEntity> targets=new ArrayList<>();
            targets.add(eater);
            if (radius>0) {
                var around=level.getEntitiesOfClass(LivingEntity.class,eater.getBoundingBox().inflate(radius),
                        e->e!=eater && e.isAlive() && !e.isSpectator() && eater.distanceToSqr(e)<=radius*radius);
                around.sort(Comparator.comparingDouble((LivingEntity e)->eater.distanceToSqr(e)).thenComparing(LivingEntity::getUUID));
                targets.addAll(around);
            }
            for (var target:targets) {
                if (!each || hit(roll,random)) serve.accept(target);
                if (each && roll.hasUUID("batch")) roll.remove("batch");
            }
        }
    }
}
