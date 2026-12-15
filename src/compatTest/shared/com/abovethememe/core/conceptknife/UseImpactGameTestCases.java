package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Exercise real hurt, ignition and knockback inside controlled item callbacks. */
final class UseImpactGameTestCases {
    private static final String ATTACK="target/minecraft:player_attack", GENERIC="target/minecraft:generic";
    private static final String FIRE="target/fire", PUSH="target/push";
    private final GameTestHelper h;
    private final ServerPlayer actor,other;
    private final ItemStack tool;
    private final Focus source;

    UseImpactGameTestCases(GameTestHelper h,String mode) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(3,4,3));
        actor=player(h,pos);
        other=player(h,pos.south(3));
        other.setYRot(-90);
        other.setYHeadRot(-90);
        tool=HeldPulseGameTest.donor();
        ConceptRules.write(tool).putString("mode","impact_"+mode);
        actor.setItemInHand(MAIN_HAND,tool);
        source=held(actor,tool);
    }

    private void invoke(int tick,boolean held,Runnable action) {
        int remaining=tick<0 ? -1 : duration(tool,actor)-tick;
        try (var scope=AbilitySource.enter(actor,tool,remaining)) {
            if (held) UseEmissions.tick(tool,actor,remaining,action);
            else UseEmissions.invoke(tool,actor,tick>=0,true,()->{action.run();return true;});
        }
    }

    private Cow cow() {
        var v=EntityType.COW.create(h.getLevel());
        v.moveTo(actor.getX(),actor.getY(),actor.getZ()+2,0,0);
        return v;
    }

    // Native actions face south. A transferred action must now aim east.
    private Cow aimed() {
        var v=cow();
        v.moveTo(other.getX()+3,other.getEyeY()-v.getEyeHeight(),other.getZ(),90,0);
        h.assertTrue(h.getLevel().addFreshEntity(v)
                && ConceptKnifeDispatcher.findAimedLiving(h.getLevel(),other,32)==v,"Missing aimed cow");
        return v;
    }

    private void check(Cow v,int damage,int fire,double push,boolean east) {
        var delta=v.getDeltaMovement();
        h.assertTrue(v.getMaxHealth()-v.getHealth()==damage && Math.max(0,v.getRemainingFireTicks())==fire*20
                && (push<0 || Math.abs(delta.x-(east ? push : 0))<.001 && Math.abs(delta.z-(east ? 0 : push))<.001),
                "Expected damage/fire/push "+damage+"/"+fire+"/"+push+" got hp="+v.getHealth()
                        +" burn="+v.getRemainingFireTicks()+" movement="+delta);
    }

    private void nativeCast(int tick,boolean held,int amount,boolean damage,boolean fire,boolean push) {
        var v=cow();
        var sources=h.getLevel().damageSources();
        invoke(tick,held,()->{
            v.hurt(tick<0 ? sources.playerAttack(actor) : sources.generic(),amount);
            // Isolate the explicit push from the recoil built into hurt.
            v.setDeltaMovement(Vec3.ZERO);
            ToolWorkHooks.ignite(v,amount+2);
            v.knockback(amount*.25,0,-1);
        });
        check(v,damage ? amount : 0,fire ? amount+2 : 0,push ? amount*.25 : 0,false);
    }

    private ItemStack mount(ItemStack paper) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),reload(paper));
        stick=reload(stick);
        other.setItemInHand(MAIN_HAND,stick);
        stick.use(other.level(),other,MAIN_HAND);
        return stick;
    }

    private void returnFrom(ItemStack stick,String part) {
        give(h,source,take(h,held(actor,stick),"take/"+part,""));
        h.assertTrue(MiningGrants.on(stick)==null,"Former stick kept "+part);
    }

    private void single(ItemStack paper,String part,int damage,int seconds,double push) {
        var v=aimed();
        try {
            var stick=mount(paper);
            check(v,damage,seconds,push,true);
            if (part.equals("use_damage")) h.assertTrue(v.getLastHurtByMob()==other,"Original attribution retained");
            h.assertTrue(!other.isUsingItem(),"A single effect became a repeating stream");
            returnFrom(stick,part);
            v.setHealth(v.getMaxHealth());
            v.invulnerableTime=0;
            v.clearFire();
            v.setDeltaMovement(Vec3.ZERO);
            stick.use(other.level(),other,MAIN_HAND);
            check(v,0,0,0,true);
        } finally { v.discard(); }
    }

    private void melee() {
        var stick=new ItemStack(Items.STICK);
        var focus=held(actor,stick);
        give(h,focus,take(h,source,"use_damage/item",ATTACK));
        var route=ConceptRules.entries(focus).stream()
                .filter(r->r.keyId().startsWith(DirectionRules.EDIT+"landing:0:direct/host/use_damage/"))
                .findFirst().orElseThrow();
        h.assertTrue(!ActionRoutes.configure(focus,route.keyId()+"/6")
                && ActionRoutes.configure(focus,route.keyId()+"/2"),"Bad melee option");
        other.setItemInHand(MAIN_HAND,stick);
        var target=cow();
        var direct=h.getLevel().damageSources().playerAttack(other);
        h.assertTrue(target.hurt(direct,2) && target.getMaxHealth()-target.getHealth()==5
                && target.getLastHurtByMob()==other && target.invulnerableTime>10,
                "Melee expected 2+3, got "+(target.getMaxHealth()-target.getHealth()));
        h.assertTrue(!target.hurt(direct,2) && target.getMaxHealth()-target.getHealth()==5,
                "Damage fired on a rejected hit");
        returnFrom(stick,"use_damage");
        target.invulnerableTime=0;
        h.assertTrue(target.hurt(direct,2) && target.getMaxHealth()-target.getHealth()==7,"Old effect remained");
        System.out.println("EDGE_MELEE_DAMAGE hit=2+3 immune=0 return=2 attribution=1");
    }

    void press() {
        nativeCast(-1,false,3,true,true,true);
        var damage=take(h,source,"use_damage/item",ATTACK);
        var data=ConceptRules.data(tool);
        h.assertTrue(ItemPowerActivation.portable(data),"A cut named player_attack blocked subsequent cuts");
        var invalid=data.copy();
        invalid.getCompound(Part.USE_DAMAGE.field).putUUID("player",actor.getUUID());
        h.assertTrue(!ItemPowerActivation.portable(invalid),"An unrelated player binding passed as a ticket");
        invalid=data.copy();
        invalid.getCompound(Part.USE_DAMAGE.field).putString(ATTACK,"not a UUID");
        h.assertTrue(!ItemPowerActivation.portable(invalid),"A fake cut passed as a ticket");
        nativeCast(-1,false,3,false,true,true);
        var fire=take(h,source,"use_fire/item",FIRE);
        nativeCast(-1,false,3,false,false,true);
        var push=take(h,source,"use_push/item",PUSH);
        nativeCast(-1,false,3,false,false,false);
        // A replayed player attack still has vanilla recoil.
        single(damage,"use_damage",3,0,-1);
        nativeCast(-1,false,3,true,false,false);
        melee();
        single(push,"use_push",0,0,.75);
        nativeCast(-1,false,3,true,false,true);
        var at=other.blockPosition().below();
        var floor=ConceptRules.block(actor,at);
        h.getLevel().setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        give(h,floor,fire);
        other.move(MoverType.SELF,new Vec3(0,-.1,0));
        h.assertTrue(other.getRemainingFireTicks()==100 && !actor.isOnFire(),"Wrong floor recipient");
        other.clearFire();
        ActionSites.stepped(h.getLevel(),at,other);
        h.assertTrue(!other.isOnFire(),"Repeated contact");
        give(h,source,take(h,floor,"take/use_fire",""));
        nativeCast(-1,false,3,true,true,true);
        h.assertTrue(!ToolRatings.altered(tool),"Press not restored");
        var apple=new ItemStack(Items.APPLE);
        give(h,held(actor,apple),take(h,source,"use_fire/item",FIRE));
        other.getFoodData().setFoodLevel(8);
        other.setItemInHand(MAIN_HAND,apple);
        apple.use(other.level(),other,MAIN_HAND);
        other.stopUsingItem();
        h.assertTrue(!other.isOnFire() && !apple.isEmpty(),"Interrupted meal fired");
        finish(other,apple);
        h.assertTrue(apple.isEmpty() && other.getRemainingFireTicks()==100 && !actor.isOnFire(),"Apple missed eater");
        pass("PRESS controlled damage=3 fire=100 push=.75 native=111/011/001/000/100/101/111 owner=new turn=east step=1/0 eat=0/1");
    }

    private void sources(boolean acceptAttack) {
        var src=h.getLevel().damageSources();
        var own=cow();
        var blocked=cow();
        blocked.setInvulnerable(true);
        invoke(-1,false,()->{
            own.hurt(src.playerAttack(actor),2);
            h.assertTrue(cow().hurt(src.generic(),1),"Unrelated damage type disabled");
            h.assertTrue(cow().hurt(src.playerAttack(other),5),"Foreign attacker suppressed");
            var ball=EntityType.SNOWBALL.create(h.getLevel());
            ball.setOwner(actor);
            h.assertTrue(cow().hurt(src.thrown(ball,actor),3),"Projectile suppressed");
            h.assertTrue(!blocked.hurt(src.magic(),4),"Test expected rejected hurt");
            ToolWorkHooks.ignite(actor,2);
        });
        check(own,acceptAttack ? 2 : 0,0,-1,false);
    }

    void scope() {
        sources(true);
        var slots=HitEffects.slots(h.getLevel(),tool,Part.USE_DAMAGE);
        h.assertTrue(slots.equals(java.util.Set.of(ATTACK,GENERIC))
                && HitEffects.slots(h.getLevel(),tool,Part.USE_PUSH).isEmpty(),"Leaked source or nested recoil "+slots);
        h.assertTrue(actor.getRemainingFireTicks()==40,"Missing self ignition");
        actor.clearFire();
        var paper=take(h,source,"use_damage/item",ATTACK);
        var burn=take(h,source,"use_fire/item","user/fire");
        sources(false);
        h.assertTrue(!actor.isOnFire(),"Self ignition remained");
        var v=aimed();
        try {
            var stick=mount(burn);
            h.assertTrue(other.getRemainingFireTicks()==40 && !v.isOnFire(),"Self fire used the target");
            returnFrom(stick,"use_fire");
        } finally { v.discard(); }
        give(h,source,paper);
        sources(true);
        h.assertTrue(!ToolRatings.altered(tool),"Source markers remained");
        pass("SCOPE controlled player=2/0/2 generic=1 foreign=5 projectile=3 rejected=ignored recoil=ignored self=40");
    }

    private void stream(boolean cut) {
        actor.startUsingItem(MAIN_HAND);
        h.assertTrue(actor.getUseItem()==tool,"Missing held item");
        nativeCast(1,true,1,!cut,true,true);
        nativeCast(4,true,2,true,!cut,true);
        nativeCast(8,true,3,true,true,!cut);
        actor.stopUsingItem();
    }

    void waves() {
        stream(false);
        String tag=HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_DAMAGE));
        var damage=take(h,source,"hold_damage/item",GENERIC+tag+"!1");
        var fire=take(h,source,"hold_fire/item",FIRE+tag+"!4");
        var push=take(h,source,"hold_push/item",PUSH+tag+"!8");
        stream(true);
        single(damage,"hold_damage",1,0,-1);
        single(fire,"hold_fire",0,4,0);
        single(push,"hold_push",0,0,.75);
        stream(false);
        var whole=take(h,source,"hold_damage/item",GENERIC+tag);
        var v=aimed();
        try {
            var stick=mount(whole);
            h.assertTrue(other.getUseItem()==stick,"No continuous use");
            check(v,0,0,0,true);
            for (int i=1;i<=8;i++) {
                v.invulnerableTime=0;
                v.setHealth(v.getMaxHealth());
                stick.onUseTick(other.level(),other,duration(stick,other)-i+1);
                check(v,switch (i) {case 1 -> 1; case 4 -> 2; case 8 -> 3; default -> 0;},0,-1,true);
            }
            other.stopUsingItem();
            returnFrom(stick,"hold_damage");
        } finally { v.discard(); }
        h.assertTrue(!ToolRatings.altered(tool),"Wave markers remained");
        pass("WAVES controlled ticks=1,4,8 cuts=damage,fire,push single=1,80,.75 restored=1 held_stick=1,2,3");
    }

    void release() {
        nativeCast(5,false,2,true,true,true);
        nativeCast(9,false,4,true,true,true);
        String tag="@5"+ReleaseSamples.mode(UseEmissions.key(tool,Part.RELEASE_DAMAGE));
        var damage=take(h,source,"release_damage/item",GENERIC+tag);
        var fire=take(h,source,"release_fire/item",FIRE+tag);
        var push=take(h,source,"release_push/item",PUSH+tag);
        nativeCast(5,false,2,false,false,false);
        nativeCast(9,false,4,true,true,true);
        nativeCast(-1,false,3,true,true,true);
        single(damage,"release_damage",2,0,-1);
        single(fire,"release_fire",0,4,0);
        single(push,"release_push",0,0,.5);
        nativeCast(5,false,2,true,true,true);
        h.assertTrue(!ToolRatings.altered(tool),"Release markers remained");
        pass("RELEASE controlled 5t=111/000/111 9t=111 press=111 stick=2,80,.5");
    }

    private void pass(String result) {
        System.out.println("USE_IMPACT_"+result);
        h.succeed();
    }
}
