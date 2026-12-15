package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class ExtraHitGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer donor,friend;

    ExtraHitGameTestCases(GameTestHelper h) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(4,4,2));
        donor=player(h,pos);
        friend=player(h,pos.south(4));
    }

    private Cow cow(ServerPlayer user,double x,double z) {
        var victim=EntityType.COW.create(h.getLevel());
        victim.moveTo(user.getX()+x,user.getY(),user.getZ()+z,0,0);
        victim.setHealth(5);
        h.assertTrue(h.getLevel().addFreshEntity(victim),"Missing sweep witness");
        return victim;
    }

    private void flip(Focus f,boolean reverse) {
        String prefix=DirectionRules.EDIT+"harm:"+(reverse ? 0 : 1)+":";
        var edits=ConceptRules.entries(f).stream().filter(row->row.keyId().startsWith(prefix)).toList();
        h.assertTrue(edits.size()==1,"Expected one direction on the detached sweep");
        String request=edits.get(0).keyId()+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(f,request) && !ActionRoutes.configure(f,request),
                "Could not flip sweep or accepted stale edit");
    }

    // The native sweep hits neither the wielder nor the primary target. One
    // witness is close to the target but too far from the user. Another is in
    // reach of the user but clear of the target's expanded bounding box.
    private float attack(ServerPlayer user,ItemStack held,int delta,boolean nativeSword) {
        var main=cow(user,0,1.8);
        var left=cow(user,-1.1,1.8);
        var right=cow(user,1.1,1.8);
        var far=cow(user,0,3.25);
        var side=cow(user,2.2,1.8);
        try {
            user.setItemInHand(MAIN_HAND,held);
            user.setOnGround(false); // Exclude the player's ordinary sweeping attack.
            user.resetAttackStrengthTicker();
            user.setHealth(12);
            int before=held.getDamageValue();
            user.attack(main);
            float hit=5-main.getHealth();
            h.assertTrue(hit>0 && main.getLastHurtByMob()==user && user.getHealth()==12,
                    "Primary hit changed or wielder swept: "+hit+"/"+user.getHealth());
            h.assertTrue(held.getDamageValue()==before+(nativeSword ? 1 : 0),
                    "Wrong wear on "+held+" from "+before+" to "+held.getDamageValue());
            h.assertTrue(far.getHealth()==5 && side.getHealth()==5,"Swept outside reach or area");
            for (var neighbor:List.of(left,right)) {
                h.assertTrue(neighbor.getHealth()==5+delta,
                        "Sweep "+held+" expected delta "+delta+" got "+(neighbor.getHealth()-5));
                if (delta<0) {
                    var source=neighbor.getLastDamageSource();
                    h.assertTrue(source!=null && source.is(DamageTypes.PLAYER_ATTACK)
                            && source.getEntity()==user && source.getDirectEntity()==user,"Wrong sweep attribution");
                } else h.assertTrue(neighbor.getLastDamageSource()==null,"Unexpected additional damage");
                if (nativeSword) h.assertTrue(neighbor.getDeltaMovement().horizontalDistanceSqr()>.01,
                        "Native knockback was cut with sweep damage");
                else if (delta>=0) h.assertTrue(neighbor.getDeltaMovement().horizontalDistanceSqr()<.0001,
                        "Stick borrowed unrelated native knockback");
            }
            return hit;
        } finally {
            for (var victim:List.of(main,left,right,far,side)) victim.discard();
        }
    }

    void sweep() {
        var sword=tool("iceandfire:hippogryph_sword");
        ConceptRules.write(sword).putString("mode","extra_hit_"+donor.getStringUUID());
        var source=held(donor,sword);
        float direct=attack(donor,sword,-1,true);
        var paper=take(h,source,"hit_damage/item","nearby/minecraft:player_attack");
        String ticket=ConceptRules.key(paper);
        h.assertTrue(attack(donor,sword,0,true)==direct,"Cut changed primary damage");
        var stick=new ItemStack(Items.STICK);
        give(h,held(donor,stick),reload(paper));
        stick=reload(stick);
        float base=attack(friend,stick,-1,false);
        flip(held(donor,stick),true);
        h.assertTrue(attack(friend,stick,1,false)==base,"Reversed the main hit");
        var back=take(h,held(donor,stick),"take/hit_damage","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(stick)==null,
                "Changed sweep ticket or duplicate left on stick");
        h.assertTrue(attack(friend,stick,0,false)==base,"Stale stick");
        give(h,source,reload(back));
        h.assertTrue(attack(donor,sword,1,true)==direct,"Lost primary hit after reversed return");
        var again=take(h,source,"hit_damage/item","nearby/minecraft:player_attack");
        flip(held(donor,again),false);
        give(h,source,reload(again));
        h.assertTrue(attack(donor,sword,-1,true)==direct && !ToolRatings.altered(sword),"Sweep not restored");
        System.out.println("HIT_COST_SWEEP iceandfire:hippogryph_sword main="+direct+" nearby=2 native=-1/0/+1/-1 stick=-1/+1/0 far=0 side=0 knockback=kept wear=4 owner=new");
        h.succeed();
    }
}
