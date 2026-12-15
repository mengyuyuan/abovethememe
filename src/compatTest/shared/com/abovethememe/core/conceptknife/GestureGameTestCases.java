package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.core.conceptknife.UseEmissions.Gesture;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Deliberately emit the same operation at different points in one action. */
final class GestureGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer owner,other;
    private final ItemStack tool=HeldPulseGameTest.donor();
    private final BlockPos origin;

    GestureGameTestCases(GameTestHelper h) {
        this.h=h;
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        other=player(h,owner.blockPosition().east(4));
        origin=owner.blockPosition().south(2);
        ConceptRules.write(tool).putString("mode","gesture_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
    }

    private void heal(Gesture action,int amount,boolean enabled) {
        boolean result=amount%2==0;
        owner.setHealth(4);
        boolean returned=UseEmissions.gesture(tool,owner,action,action==Gesture.LEFT ? other : null,
                UseEmissions.blockSite(action.suffix) ? origin : null,()->{
                    owner.heal(amount);
                    return result;
                });
        h.assertTrue(result==returned && owner.getHealth()==(enabled ? 4+amount : 4),
                "Gesture "+action+" returned "+returned+" health "+owner.getHealth());
    }

    void split() {
        var source=held(owner,tool);
        Gesture[] actions={Gesture.CHECK,Gesture.START,Gesture.MINE,Gesture.LEFT,Gesture.SWING};
        var papers=new ItemStack[actions.length];
        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(OFF_HAND,tool);
        heal(Gesture.SWING,5,true);
        owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        owner.setItemInHand(MAIN_HAND,tool);
        for (int i=0;i<4;i++) heal(actions[i],i+1,true);
        for (int i=0;i<actions.length;i++) {
            var action=actions[i];
            var slot="user/heal"+action.suffix;
            h.assertTrue(Part.USE_HEAL.label(slot).startsWith(action.label),"Unlabeled "+slot);
            papers[i]=reload(take(h,source,"use_heal/item",slot));
            for (int j=0;j<actions.length;j++) heal(actions[j],j+1,j>i);
        }
        for (int i=actions.length-1;i>=0;i--) {
            var stick=new ItemStack(Items.STICK);
            give(h,held(owner,stick),papers[i]);
            stick=reload(stick);
            other.setItemInHand(MAIN_HAND,stick);
            other.setHealth(4);
            stick.use(h.getLevel(),other,MAIN_HAND);
            h.assertTrue(other.getHealth()==5+i,"Wrong transferred value "+actions[i]);
            give(h,source,reload(take(h,held(owner,stick),"take/use_heal","")));
            for (int j=0;j<actions.length;j++) heal(actions[j],j+1,j>=i);
        }
        h.assertTrue(!ToolRatings.altered(tool),"Holes after restore");
        System.out.println("GESTURE_SPLIT check=1 start=2 mine=3 left=4 swing=5 offhand=yes mask=independent reload=paper,stick boolean=kept");
        h.succeed();
    }

    void isolation() {
        var source=held(owner,tool);
        heal(Gesture.SWING,3,true);
        var paper=take(h,source,"use_heal/item","user/heal@swing");
        h.assertTrue(ItemPowerActivation.enterCallback(new CompoundTag()),"Blocked proxy guard");
        try {
            heal(Gesture.SWING,3,false);
            heal(Gesture.LEFT,6,true);
        } finally { ItemPowerActivation.leaveCallback(); }
        give(h,source,reload(paper));
        UseEmissions.invoke(tool,owner,false,true,()->{
            heal(Gesture.CHECK,1,true);
            return true;
        });
        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        heal(Gesture.MINE,6,true);
        owner.setItemInHand(MAIN_HAND,tool);
        var slots=HitEffects.slots(h.getLevel(),tool,Part.USE_HEAL);
        h.assertTrue(slots.equals(java.util.Set.of("user/heal@swing")),"Unexpected borrowed or nested samples "+slots);
        boolean threw=false;
        try {
            UseEmissions.gesture(tool,owner,Gesture.START,null,origin,()->{
                owner.heal(1);
                throw new IllegalStateException("fixture");
            });
        } catch (IllegalStateException failure) { threw="fixture".equals(failure.getMessage()); }
        h.assertTrue(threw && AbilitySource.current(owner)==null && HitEffects.media()==null
                && slots.equals(HitEffects.slots(h.getLevel(),tool,Part.USE_HEAL)),"Leak after exception");
        heal(Gesture.LEFT,4,true);
        h.assertTrue(HitEffects.slots(h.getLevel(),tool,Part.USE_HEAL).contains("user/heal@left"),"Lost next operation");
        System.out.println("GESTURE_ISOLATION proxy=masked nested=ignored wrong_hand=ignored failure=discard next=learned");
        h.succeed();
    }
}
