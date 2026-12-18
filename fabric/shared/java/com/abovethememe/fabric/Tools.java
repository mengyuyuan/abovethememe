package com.abovethememe.fabric;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.ToolWork;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

public final class Tools {
    public record Action(String name) {
        public static Action get(String name) { return new Action(name); }
    }
    public static final Action FISHING_ROD_CAST=Action.get("fishing_rod_cast");
    public static final Action SHEARS_HARVEST=Action.get("shears_harvest");
    public static boolean supports(ItemStack stack,Action action) {
        if (stack.isEmpty()) return false;
        if (ConceptItemGrafting.executeGraftedCanPerformAction(stack,action)) return true;
        var override=ToolWork.override(stack,action.name());
        if (override!=null) return override;
        if (ItemMechanicInspector.isSpecialSevered(stack)) return false;
        return nativeUse(stack,action);
    }
    public static boolean nativeUse(ItemStack stack,Action action) {
        var item=stack.getItem();
        var name=action.name();
        if (name.startsWith("axe_")) return item instanceof AxeItem;
        if (name.startsWith("pickaxe_")) return item instanceof PickaxeItem;
        if (name.startsWith("shovel_")) return item instanceof ShovelItem;
        if (name.equals("till") || name.startsWith("hoe_")) return item instanceof HoeItem;
        if (name.startsWith("shears_")) return item instanceof ShearsItem || stack.is(GameTags.Items.SHEARS);
        if (name.startsWith("sword_")) return item instanceof SwordItem;
        if (name.startsWith("fishing_")) return item instanceof FishingRodItem;
        return name.equals("shield_block") && item instanceof ShieldItem;
    }
    public static boolean fly(ItemStack stack) {
        return stack.getItem() instanceof ElytraItem && ElytraItem.isFlyEnabled(stack)
            && !ItemMechanicInspector.isSpecialSevered(stack);
    }
    public static boolean startBreak(ItemStack tool,BlockPos pos,Player player) {
        var level=player.level();
        return !tool.getItem().canAttackBlock(level.getBlockState(pos),level,pos,player);
    }
    private static final ThreadLocal<Boolean> PROXY=new ThreadLocal<>();
    public static boolean inProxy() { return PROXY.get()!=null; }
    public static InteractionResult first(UseOnContext ctx) {
        var p=ctx.getPlayer();
        if (p==null || inProxy()) return InteractionResult.PASS;
        PROXY.set(true);
        try {
            var hit=new BlockHitResult(ctx.getClickLocation(),ctx.getClickedFace(),ctx.getClickedPos(),ctx.isInside());
            return UseBlockCallback.EVENT.invoker().interact(p,ctx.getLevel(),ctx.getHand(),hit);
        } finally { PROXY.remove(); }
    }
    private Tools() {}
}
