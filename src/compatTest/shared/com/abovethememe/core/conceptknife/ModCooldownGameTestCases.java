package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class ModCooldownGameTestCases {
    private static void use(GameTestHelper h,ServerPlayer p,ItemStack stack,boolean source,int ticks) {
        p.setItemInHand(MAIN_HAND,stack);
        h.assertTrue(!p.getCooldowns().isOnCooldown(stack.getItem()),"Unexpected old cooldown on "+stack);
        int wear=stack.getDamageValue();
        ModCooldownGameTest.activate(h,p,stack,source);
        h.assertTrue(stack.getCount()==1 && stack.getDamageValue()==wear+(source ? 1 : 0),
                "Incorrect count or wear after using "+stack);
        int actual=ItemPowerActivation.cooldownTicks(p,stack.getItem());
        h.assertTrue(actual==ticks,"Expected "+ticks+" ticks on "+stack+" but got "+actual);
        for (int i=1;i<=ticks;i++) {
            p.getCooldowns().tick();
            h.assertTrue(p.getCooldowns().isOnCooldown(stack.getItem())==(i<ticks),"Wrong expiry at "+i);
        }
    }

    static void transfer(GameTestHelper h,ServerPlayer owner,ServerPlayer other,String id,String phase,int ticks) {
        var tool=tool(id);
        use(h,owner,tool,true,ticks);
        var paper=reload(take(h,held(owner,tool),"use_cooldown/item",id+phase));
        tool=reload(tool);
        use(h,owner,tool,true,0);

        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),paper);
        stick=reload(stick);
        use(h,other,stick,false,ticks);
        h.assertTrue(!other.getCooldowns().isOnCooldown(tool.getItem())
                && !owner.getCooldowns().isOnCooldown(Items.STICK),"Wrong cooldown recipient");
        var book=new ItemStack(Items.BOOK);
        give(h,held(other,book),reload(take(h,held(other,stick),"take/use_cooldown","")));
        use(h,other,stick,false,0);
        use(h,owner,book,false,ticks);
        h.assertTrue(!owner.getCooldowns().isOnCooldown(tool.getItem()),"Cooldown followed source type");
        give(h,held(owner,tool),reload(take(h,held(owner,book),"take/use_cooldown","")));
        use(h,owner,book,false,0);
        use(h,owner,tool,true,ticks);
        h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.on(stick)==null && MiningGrants.on(book)==null,
                "Cooldown transfer left stale grants or cut marks");
    }
}
