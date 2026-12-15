package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class MeleeTriggerGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer owner,user;
    private final ItemStack sword=tool("iceandfire:dragonbone_sword_fire");

    MeleeTriggerGameTestCases(GameTestHelper h) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(3,4,2));
        owner=player(h,pos);
        user=player(h,pos.east(3));
        ConceptRules.write(sword).putString("mode","melee_edge_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,sword);
    }

    private void route(Focus f,int before,int after) {
        String prefix=DirectionRules.EDIT+"landing:"+before+":direct/host/hit_fire/";
        var choices=ConceptRules.entries(f).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(choices.size()==1,"Missing fire trigger at "+before);
        String key=choices.get(0).keyId()+"/"+after;
        h.assertTrue(ActionRoutes.configure(f,key) && !ActionRoutes.configure(f,key),"Stale or rejected fire edit "+key);
    }

    private Cow cow(ServerPlayer actor,double distance) {
        var victim=EntityType.COW.create(h.getLevel());
        victim.moveTo(actor.getX(),actor.getEyeY()-victim.getEyeHeight(),actor.getZ()+distance,0,0);
        return victim;
    }

    private void source(boolean lit) {
        var victim=cow(owner,1);
        sword.hurtEnemy(victim,owner);
        h.assertTrue((lit ? victim.getRemainingFireTicks()==100 : !victim.isOnFire())
                && Math.abs(victim.getDeltaMovement().z-1)<.001,"Wrong native fire or push after transfer");
    }

    // A real melee hit on a different cow must not invoke the aimed action.
    private void attack(boolean lit) {
        var victim=cow(user,1);
        user.resetAttackStrengthTicker();
        user.attack(victim);
        h.assertTrue(victim.getHealth()<victim.getMaxHealth()
                && (lit ? victim.getRemainingFireTicks()==100 : !victim.isOnFire()),"Wrong melee trigger "+lit);
    }

    private void aim(Cow target,Cow behind,boolean lit) {
        h.assertTrue((lit ? target.getRemainingFireTicks()==100 : !target.isOnFire())
                && !user.isOnFire() && !behind.isOnFire() && target.getHealth()==target.getMaxHealth()
                && target.getDeltaMovement().lengthSqr()<1e-8,"Wrong directed fire recipient or extra damage/push");
        target.clearFire();
    }

    void exchange() {
        var level=h.getLevel();
        source(true);
        var donor=held(owner,sword);
        var paper=take(h,donor,"hit_fire/item","");
        String ticket=ConceptRules.key(paper);
        source(false);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        route(held(owner,stick),0,3);
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        var target=cow(user,4);
        var behind=cow(user,6);
        try {
            h.assertTrue(level.addFreshEntity(target) && level.addFreshEntity(behind)
                    && ConceptKnifeDispatcher.findAimedLiving(level,user,32)==target,"No aimed cow");
            attack(false);
            aim(target,behind,false);
            stick.use(level,user,MAIN_HAND);
            aim(target,behind,true);
            route(held(owner,stick),3,2);
            stick.use(level,user,MAIN_HAND);
            aim(target,behind,false);
            attack(true);
            var back=take(h,held(owner,stick),"take/hit_fire","");
            h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(stick)==null,"Stick fire ticket lost");
            attack(false);

            var body=ConceptRules.entity(owner,user);
            give(h,body,reload(back));
            attack(true);
            route(body,0,3);
            user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            attack(false);
            var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                    .filter(UseGrants::skill).findFirst().orElseThrow();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"No body fire skill");
            aim(target,behind,true);
            var returned=take(h,body,"take/hit_fire","");
            h.assertTrue(ticket.equals(ConceptRules.key(returned)) && MiningGrants.read(body)==null,"Body fire ticket lost");
            give(h,donor,reload(returned));
            h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill)
                    && NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream().noneMatch(UseGrants::skill),
                    "Stale fire skill after return");
            aim(target,behind,false);
            attack(false);
        } finally {
            behind.discard();
            target.discard();
        }
        source(true);
        h.assertTrue(!ToolRatings.altered(sword) && MiningGrants.on(sword)==null,"Sword retained a grant or cut");
        System.out.println("EDGE_MELEE_FIRE fire_sword=100/0/100 push=kept stick_use=100/0 melee=0/100/0 body=100/0 skill=100 stale=off behind=0 ticket=1");
        h.succeed();
    }
}
