package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ActionCustody;
import com.abovethememe.core.conceptknife.ActionRoutes;
import com.abovethememe.core.conceptknife.PistonDrive;
import com.abovethememe.core.conceptknife.SignalGrants;
import com.abovethememe.core.conceptknife.DeathMeal;
import com.abovethememe.core.conceptknife.AbilitySource;
import com.abovethememe.core.conceptknife.ObservedItemUse;
import com.abovethememe.core.conceptknife.UseEmissions;
import com.abovethememe.core.conceptknife.UseGrants;
import com.abovethememe.core.conceptknife.ObservedItemUse.Trigger;
import com.abovethememe.core.resonance.ActionMedia;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Bind an emission to the stack actually executing its callback, even for an offhand cast. */
@Mixin(ItemStack.class)
public abstract class ItemAbilitySourceMixin {
    @WrapMethod(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V")
    private void abovethememe$wear(int amount, net.minecraft.server.level.ServerLevel level, LivingEntity owner, java.util.function.Consumer<net.minecraft.world.item.Item> onBreak,
                                   Operation<Void> original) {
        if (com.abovethememe.core.conceptknife.ActionPower.replacesWear((ItemStack)(Object)this,amount)) return;
        var stack=(ItemStack)(Object)this;
        var loss=ActionCustody.watch(stack);
        try (var scope = AbilitySource.enter(owner,(ItemStack)(Object)this,-1)) {
            original.call(amount,level,owner,onBreak);
            if (loss!=null && owner!=null && stack.isEmpty()) ActionCustody.destroyed(owner,loss);
        }
    }

    @WrapMethod(method = "use")
    private InteractionResultHolder<ItemStack> abovethememe$sourceUse(Level level, Player player, InteractionHand hand,
                                                                      Operation<InteractionResultHolder<ItemStack>> original) {
        ItemStack stack=(ItemStack)(Object)this;
        if (level.isClientSide) return UseGrants.start(player,hand,stack,
                UseEmissions.predict(stack,player,-1,()->original.call(level,player,hand)));
        InteractionResultHolder<ItemStack> result;
        try (var context=AbilitySource.enter(player,stack,-1);
             var use=new ActionMedia.ItemUse(player,-1);
             var sample=ObservedItemUse.begin(stack,player,Trigger.USE,hand,-1,null,null)) {
            result=UseEmissions.invoke(stack,player,false,sample!=null,()->original.call(level,player,hand));
            if (sample!=null && result!=null) sample.complete(result.getResult(),result.getObject());
        }
        // Detached effects run after observation so a host cannot learn a copy.
        if (result!=null && result.getResult()!=InteractionResult.FAIL) {
            var started=UseGrants.start(player,hand,stack,result);
            boolean used=UseGrants.held(player,stack);
            if (result.getResult()==InteractionResult.PASS && (ActionRoutes.use(player,stack) || PistonDrive.use(player,stack)
                    || SignalGrants.use(player,stack,null) || used))
                return InteractionResultHolder.consume(stack);
            return started;
        }
        return result;
    }

    @WrapMethod(method="useOn")
    private InteractionResult abovethememe$blockUse(UseOnContext block,Operation<InteractionResult> original) {
        return abovethememe$observeBlock(block,Trigger.BLOCK,original);
    }

    @WrapMethod(method="onItemUseFirst",remap=false)
    private InteractionResult abovethememe$firstUse(UseOnContext block,Operation<InteractionResult> original) {
        return abovethememe$observeBlock(block,Trigger.FIRST,original);
    }

    @Unique
    private InteractionResult abovethememe$observeBlock(UseOnContext block,Trigger kind,Operation<InteractionResult> original) {
        if (block.getPlayer()==null) return original.call(block);
        ItemStack stack=(ItemStack)(Object)this;
        if (block.getLevel().isClientSide)
            return UseEmissions.interact(stack,block.getPlayer(),kind,null,block.getClickedPos(),false,()->original.call(block));
        try (var context=AbilitySource.enter(block.getPlayer(),stack,-1);
             var sample=ObservedItemUse.begin(stack,block.getPlayer(),kind,block.getHand(),-1,null,block)) {
            var result=UseEmissions.interact(stack,block.getPlayer(),kind,null,block.getClickedPos(),
                    sample!=null,()->original.call(block));
            if (sample!=null) sample.complete(result,stack);
            return result;
        }
    }

    @WrapMethod(method="interactLivingEntity")
    private InteractionResult abovethememe$sourceTouch(Player player,LivingEntity target,InteractionHand hand,
                                                        Operation<InteractionResult> original) {
        ItemStack stack=(ItemStack)(Object)this;
        if (player.level().isClientSide)
            return UseEmissions.interact(stack,player,Trigger.ENTITY,target,null,false,()->original.call(player,target,hand));
        try (var context=AbilitySource.enter(player,stack,-1);
             var sample=ObservedItemUse.begin(stack,player,Trigger.ENTITY,hand,-1,target,null)) {
            var result=UseEmissions.interact(stack,player,Trigger.ENTITY,target,null,
                    sample!=null,()->original.call(player,target,hand));
            if (sample!=null) sample.complete(result,stack);
            return result;
        }
    }

    @WrapMethod(method="finishUsingItem")
    private ItemStack abovethememe$sourceFinish(Level level,LivingEntity owner,Operation<ItemStack> original) {
        if (level.isClientSide) return original.call(level,owner);
        ItemStack stack=(ItemStack)(Object)this;
        try (var context=AbilitySource.enter(owner,stack,0);
             var sample=ObservedItemUse.begin(stack,owner,Trigger.FINISH,null,0,null,null)) {
            var meal=ActionRoutes.meal(owner,stack);
            int stroke=PistonDrive.meal(stack);
            var result=DeathMeal.has(stack)
                    ? DeathMeal.finish(stack,owner,()->original.call(level,owner))
                    : original.call(level,owner);
            if (meal!=null) ActionRoutes.eaten(owner,stack,result,meal);
            if (stroke!=0) PistonDrive.eaten(owner,stack,result,stroke);
            if (sample!=null) sample.complete(null,result);
            return result;
        }
    }

    @WrapMethod(method="releaseUsing")
    private void abovethememe$sourceRelease(Level level,LivingEntity owner,int remaining,Operation<Void> original) {
        ItemStack stack=(ItemStack)(Object)this;
        if (level.isClientSide) {
            UseEmissions.predict(stack,owner,remaining,()->original.call(level,owner,remaining));
            return;
        }
        try (var context=AbilitySource.enter(owner,stack,remaining);
             var use=new ActionMedia.ItemUse(owner,remaining);
             var sample=ObservedItemUse.begin(stack,owner,Trigger.RELEASE,null,remaining,null,null)) {
            UseEmissions.invoke(stack,owner,true,sample!=null,()->original.call(level,owner,remaining));
            if (sample!=null) sample.complete(null,stack);
        }
    }

    @WrapMethod(method = "onUseTick")
    private void abovethememe$sourceTick(Level level, LivingEntity owner, int remaining, Operation<Void> original) {
        ItemStack stack=(ItemStack)(Object)this;
        if (level.isClientSide) {
            UseEmissions.tick(stack,owner,remaining,()->original.call(level,owner,remaining));
            return;
        }
        try (var context=AbilitySource.enter(owner,stack,remaining);
             var use=new ActionMedia.ItemUse(owner,remaining)) {
            UseEmissions.tick(stack,owner,remaining,()->original.call(level,owner,remaining));
        }
    }
}
