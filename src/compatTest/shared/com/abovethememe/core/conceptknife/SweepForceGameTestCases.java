package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class SweepForceGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer donor,friend;

    SweepForceGameTestCases(GameTestHelper h) {
        this.h=h;
        var at=h.absolutePos(new BlockPos(4,4,2));
        donor=player(h,at);
        friend=player(h,at.south(4));
        friend.setYRot(-90);
        friend.setYHeadRot(-90);
    }

    private Cow cow(ServerPlayer user,Vec3 offset) {
        var cow=EntityType.COW.create(h.getLevel());
        var at=user.position().add(offset);
        cow.moveTo(at.x,at.y,at.z,0,0);
        cow.setOnGround(false);
        cow.setHealth(5);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"Missing force witness");
        return cow;
    }

    private void flip(Focus focus,boolean reverse) {
        String prefix=DirectionRules.EDIT+"push:"+(reverse ? 0 : 1)+":direct/";
        var edits=ConceptRules.entries(focus).stream().filter(row->row.keyId().startsWith(prefix)).toList();
        h.assertTrue(edits.size()==1,"Missing sweep direction "+prefix);
        String request=edits.get(0).keyId()+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(focus,request) && !ActionRoutes.configure(focus,request),
                "Could not flip sweep or accepted stale edit");
    }

    // Ice and Fire pushes both bystanders along the wielder's facing, then
    // hurts them. The vanilla hurt impulse halves the preceding velocity and
    // adds its own radial kick. Only the first component belongs on the paper.
    private float hit(ServerPlayer user,ItemStack item,int force,boolean damage) {
        var forward=user==donor ? new Vec3(0,0,1) : new Vec3(1,0,0);
        var across=new Vec3(forward.z,0,-forward.x);
        var center=forward.scale(1.8);
        var primary=cow(user,center);
        var left=cow(user,center.add(across.scale(1.1)));
        var right=cow(user,center.add(across.scale(-1.1)));
        var far=cow(user,forward.scale(3.25));
        var side=cow(user,center.add(across.scale(2.2)));
        try {
            user.setItemInHand(MAIN_HAND,item);
            user.setOnGround(false);
            user.resetAttackStrengthTicker();
            user.setDeltaMovement(Vec3.ZERO);
            int wear=item.getDamageValue();
            user.attack(primary);
            float direct=5-primary.getHealth();
            h.assertTrue(direct>0 && primary.getLastHurtByMob()==user,"Lost original attack");
            expect(h,primary,forward.scale(.4),"Primary kick");
            expect(h,user,Vec3.ZERO,"Swept own wielder");
            h.assertTrue(item.getDamageValue()==wear+(user==donor ? 1 : 0),"Unexpected wear "+item);
            for (var other:List.of(far,side)) {
                expect(h,other,Vec3.ZERO,"Outside reach or area");
                h.assertTrue(other.getHealth()==5,"Damaged distant cow");
            }
            for (var other:List.of(left,right)) {
                h.assertTrue(other.getHealth()==(damage ? 4 : 5),"Extra damage changed "+item);
                var push=forward.scale(.4*force);
                var kick=other.position().subtract(user.position()).normalize().scale(.4);
                expect(h,other,damage ? push.scale(.5).add(kick) : push,
                        "Sweep "+item+" force="+force+" damage="+damage);
            }
            return direct;
        } finally {
            for (var cow:List.of(primary,left,right,far,side)) cow.discard();
        }
    }

    void transfer() {
        var sword=tool("iceandfire:hippogryph_sword");
        ConceptRules.write(sword).putString("mode","sweep_force_"+donor.getStringUUID());
        var source=held(donor,sword);
        float direct=hit(donor,sword,1,true);
        var push=take(h,source,"sweep_push/item","nearby/push");
        String ticket=ConceptRules.key(push);
        h.assertTrue(hit(donor,sword,0,true)==direct,"Removing push changed primary damage");
        var damage=take(h,source,"hit_damage/item","nearby/minecraft:player_attack");
        h.assertTrue(hit(donor,sword,0,false)==direct,"Both cuts changed primary damage");

        var stick=new ItemStack(Items.STICK);
        give(h,held(donor,stick),reload(push));
        stick=reload(stick);
        float base=hit(friend,stick,1,false);
        flip(held(donor,stick),true);
        h.assertTrue(hit(friend,stick,-1,false)==base,"Reverse changed stick damage");
        var back=take(h,held(donor,stick),"take/sweep_push","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(stick)==null,
                "Lost sweep ticket or duplicate left behind");
        h.assertTrue(hit(friend,stick,0,false)==base,"Detached stick changed base attack");

        give(h,source,reload(back));
        h.assertTrue(hit(donor,sword,-1,false)==direct,"Returned force changed primary damage");
        var again=take(h,source,"sweep_push/item","nearby/push");
        flip(held(donor,again),false);
        give(h,source,reload(again));
        h.assertTrue(hit(donor,sword,1,false)==direct,"Second flip changed primary damage");
        give(h,source,reload(damage));
        h.assertTrue(hit(donor,sword,1,true)==direct && !ToolRatings.altered(sword),"Sword not restored");
        System.out.println("SWEEP_FORCE_TRANSFER iceandfire:hippogryph_sword nearby=2 facing=south/east stick=.4/-.4/0 native=1/0/0/-1/1/1 damage=1/1/0/0/0/1 radial=kept wear=6");
        h.succeed();
    }
}
