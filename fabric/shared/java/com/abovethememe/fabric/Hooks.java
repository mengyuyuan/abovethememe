package com.abovethememe.fabric;

import com.abovethememe.fabric.Events.*;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

public final class Hooks {
    private static final Bus BUS=Platform.EVENT_BUS;
    private Hooks() {}
    public static int getBurnTime(ItemStack stack,RecipeType<?> type) {
        if (stack.isEmpty()) return 0;
        var fuel=FuelRegistry.INSTANCE.get(stack.getItem());
        return fuel(stack,fuel==null?0:fuel);
    }
    public static int fuel(ItemStack stack,int vanilla) {
        return BUS.fire(new FurnaceFuelBurnTimeEvent(stack,vanilla)).getBurnTime();
    }
    public static boolean canEntityGrief(Level level,Entity actor) {
        var event=BUS.fire(new EntityMobGriefingEvent(actor));
        return switch(event.getResult()) {
            case ALLOW -> true;
            case DENY -> false;
            case DEFAULT -> level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        };
    }
    public static boolean onBlockPlace(Entity owner,BlockSnapshot before,Direction face) {
        return BUS.post(new BlockEvent.EntityPlaceEvent(owner,before,before.getCurrentBlock()));
    }
    public static PlayerInteractEvent.RightClickBlock onRightClickBlock(Player p,InteractionHand hand,BlockPos at,BlockHitResult hit) {
        return BUS.fire(new PlayerInteractEvent.RightClickBlock(p,hand,hit));
    }
    public static int onItemUseStart(LivingEntity target,ItemStack meal,int duration) {
        var event=BUS.fire(new LivingEntityUseItemEvent.Start(target,meal,duration));
        return event.isCanceled()?0:event.getDuration();
    }
    public static ItemStack onItemUseFinish(LivingEntity target,ItemStack copy,int duration,ItemStack result) {
        return BUS.fire(new LivingEntityUseItemEvent.Finish(target,copy,result)).getResultStack();
    }
}
