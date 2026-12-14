package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

import static com.abovethememe.core.conceptknife.TraitParts.Part.*;
import static net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.*;

/** Only edited machines take this path. Use their native inventory, Forge fuel callback,
 * recipe cache, burn method and experience ledger, even while mounted or carried. */
public final class FurnaceCycle {
    private FurnaceCycle() {}

    public interface Host {
        @Nullable CookingTime abovethememe$schedule();
        void abovethememe$schedule(@Nullable CookingTime clock);
        int abovethememe$missing();
        void abovethememe$missing(int missing);
        ContainerData abovethememe$timer();
        int abovethememe$burnTime(ItemStack fuel);
        @Nullable net.minecraft.world.item.crafting.RecipeHolder<? extends AbstractCookingRecipe> abovethememe$lookup(Level level);
        boolean abovethememe$finish(RegistryAccess registry, net.minecraft.world.item.crafting.RecipeHolder<? extends AbstractCookingRecipe> recipe);
    }

    public static int load(CompoundTag tag) { return tag.getInt(TraitParts.MISSING); }
    public static void save(CompoundTag tag, int missing) {
        if (missing == 0) tag.remove(TraitParts.MISSING);
        else tag.putInt(TraitParts.MISSING,missing);
    }

    static void resumeNative(ServerLevel level,Host host,int fallback) {
        var timer=host.abovethememe$timer();
        var recipe=host.abovethememe$lookup(level);
        int nativeTotal=recipe==null ? fallback : Math.max(1,recipe.value().getCookingTime());
        timer.set(DATA_COOKING_TOTAL_TIME,nativeTotal);
        // Vanilla finishes only at equality. Leave an already paid batch one tick from completion.
        if (timer.get(DATA_COOKING_PROGRESS)>=nativeTotal) timer.set(DATA_COOKING_PROGRESS,nativeTotal-1);
    }

    private static boolean kept(int missing, int bits) { return (missing & bits) == 0; }

    @Nullable private static net.minecraft.world.item.crafting.RecipeHolder<? extends AbstractCookingRecipe> recipe(ServerLevel level, AbstractFurnaceBlockEntity machine,
                                                         Host host, int missing) {
        var nativeRecipe = host.abovethememe$lookup(level);
        if (nativeRecipe != null || kept(missing,INPUT.first)) return nativeRecipe;
        var recipes = level.getRecipeManager();
        var regular = recipes.getRecipeFor(RecipeType.SMELTING,new net.minecraft.world.item.crafting.SingleRecipeInput(machine.getItem(0)),level);
        if (regular.isPresent()) return regular.get();
        var blast = recipes.getRecipeFor(RecipeType.BLASTING,new net.minecraft.world.item.crafting.SingleRecipeInput(machine.getItem(0)),level);
        if (blast.isPresent()) return blast.get();
        return recipes.getRecipeFor(RecipeType.SMOKING,new net.minecraft.world.item.crafting.SingleRecipeInput(machine.getItem(0)),level).orElse(null);
    }

    private static boolean fits(AbstractFurnaceBlockEntity machine, ItemStack result, ItemStack current) {
        if (result.isEmpty()) return false;
        if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(result,current)) return false;
        int limit = Math.min(machine.getMaxStackSize(),result.getMaxStackSize());
        return result.getCount() <= limit - current.getCount();
    }

    private static boolean ignite(AbstractFurnaceBlockEntity machine, Host host, ContainerData clock, int missing) {
        if ((missing & FUEL.both) == FUEL.both) return true;
        var fuel = machine.getItem(1);
        int duration = fuel.isEmpty() ? 0 : host.abovethememe$burnTime(fuel);
        if (duration <= 0) return !kept(missing,FUEL.first);
        if (!kept(missing,FUEL.second)) return true;
        // A mod may supply stackable fuels with a remainder. Never overwrite the other units.
        if (fuel.hasCraftingRemainingItem()) {
            if (fuel.getCount()!=1) return false;
            machine.setItem(1,fuel.getCraftingRemainingItem());
        } else {
            fuel.shrink(1);
        }
        clock.set(DATA_LIT_TIME,duration);
        clock.set(DATA_LIT_DURATION,duration);
        return true;
    }

    private static void award(ServerLevel level, AbstractFurnaceBlockEntity machine,
                              net.minecraft.world.item.crafting.RecipeHolder<? extends AbstractCookingRecipe> recipe, int missing) {
        if (!kept(missing,XP.first)) return;
        if (kept(missing,XP.second)) {
            machine.setRecipeUsed(recipe);
            return;
        }
        // Settle this one recipe only. Never touch accumulated credit from earlier outputs.
        float xp = recipe.value().getExperience();
        int points = Mth.floor(xp);
        if (level.random.nextFloat() < xp - points) points++;
        if (points > 0) ExperienceOrb.award(level,Vec3.atCenterOf(machine.getBlockPos()),points);
    }

    private static void light(ServerLevel level, AbstractFurnaceBlockEntity machine, boolean lit) {
        BlockState state = machine.getBlockState();
        if (!state.hasProperty(BlockStateProperties.LIT) || state.getValue(BlockStateProperties.LIT) == lit) return;
        level.setBlock(machine.getBlockPos(),state.setValue(BlockStateProperties.LIT,lit),3);
    }

    /** Restore a real burn after a silent cycle, or extinguish a fuel-free one.
     * A mounted furnace must never change the host block's state. */
    static void restoreLight(ServerLevel level, AbstractFurnaceBlockEntity machine, boolean mounted) {
        boolean lit = ((Host)machine).abovethememe$timer().get(DATA_LIT_TIME) > 0;
        if (mounted) {
            VirtualMachineScope.call(level,machine.getBlockPos(),machine.getBlockState(),machine,() -> {
                light(level,machine,lit);
                return null;
            });
        } else light(level,machine,lit);
    }

    private static void display(ServerLevel level, AbstractFurnaceBlockEntity machine, int missing, boolean active) {
        // An intact display delegates to the original client animation. With a partial
        // display, suppress that combined hook and emit only the remaining channel.
        light(level,machine,active && kept(missing,DISPLAY.both));
        if (!active || kept(missing,DISPLAY.both) || (missing & DISPLAY.both)==DISPLAY.both) return;
        var pos = machine.getBlockPos();
        if (kept(missing,DISPLAY.first) && level.random.nextInt(7)==0) {
            var face = machine.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            var front = Vec3.atCenterOf(pos).relative(face,.54).add(0,-.22,0);
            level.sendParticles(ParticleTypes.FLAME,front.x,front.y,front.z,1,.04,.035,.04,.004);
            level.sendParticles(ParticleTypes.SMOKE,front.x,front.y,front.z,1,.04,.035,.04,.008);
        }
        if (kept(missing,DISPLAY.second) && level.random.nextInt(60)==0)
            level.playSound(null,pos,SoundEvents.FURNACE_FIRE_CRACKLE,SoundSource.BLOCKS,.8f,1f);
    }

    /** Advance one server tick. Missing output gates block before any debit, including
     * previously paid heat. A severed clock completes at most one real recipe per tick. */
    public static void tick(ServerLevel level, AbstractFurnaceBlockEntity machine, Host host, int missing) {
        var timer = host.abovethememe$timer();
        var input = machine.getItem(0);
        var output = machine.getItem(2);
        if (!kept(missing,output.isEmpty() ? OUTPUT.first : OUTPUT.second)) {
            light(level,machine,false);
            return;
        }
        int previousHeat = timer.get(DATA_LIT_TIME);
        int progress = timer.get(DATA_COOKING_PROGRESS);
        var recipe = input.isEmpty() ? null : recipe(level,machine,host,missing);
        boolean pass = recipe == null && !kept(missing,INPUT.second) && !input.isEmpty()
                && input.isStackable() && !StackData.hasTag(input) && !input.hasCraftingRemainingItem();
        var result = recipe != null ? recipe.value().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(machine.getItem(0)),level.registryAccess())
                : pass ? input.copyWithCount(1) : ItemStack.EMPTY;
        boolean ready = fits(machine,result,output);
        int heat = Math.max(0,previousHeat-1);
        timer.set(DATA_LIT_TIME,heat);
        boolean running = ready && (heat > 0 || ignite(machine,host,timer,missing));
        boolean finished = false;
        int next = progress;
        if (running) {
            int total = recipe != null ? Math.max(1,recipe.value().getCookingTime()) : BURN_TIME_STANDARD;
            var schedule=host.abovethememe$schedule();
            int target = schedule!=null ? schedule.ticks() : (kept(missing,TIME.first) ? (total+1)/2 : 0)
                    + (kept(missing,TIME.second) ? total/2 : 0);
            timer.set(DATA_COOKING_TOTAL_TIME,schedule==null ? total : target);
            if (++next >= Math.max(1,target)) {
                next = 0;
                if (pass) {
                    if (output.isEmpty()) machine.setItem(2,result);
                    else output.grow(1);
                    input.shrink(1);
                    finished = true;
                } else if (host.abovethememe$finish(level.registryAccess(),recipe)) {
                    award(level,machine,recipe,missing);
                    finished = true;
                }
            }
        } else {
            next = heat > 0 ? 0 : Math.max(0,progress - BURN_COOL_SPEED);
        }
        timer.set(DATA_COOKING_PROGRESS,next);
        // Free heat has no reserve. A closed portable furnace may stop ticking as soon as
        // its last item leaves, so don't wait for the next update to extinguish it.
        boolean freeHeat = running && !input.isEmpty() && (!finished || kept(missing,OUTPUT.second)
                && fits(machine,result,machine.getItem(2)));
        display(level,machine,missing,freeHeat || timer.get(DATA_LIT_TIME)>0);
        if (finished || previousHeat != timer.get(DATA_LIT_TIME) || progress != next) machine.setChanged();
    }
}
