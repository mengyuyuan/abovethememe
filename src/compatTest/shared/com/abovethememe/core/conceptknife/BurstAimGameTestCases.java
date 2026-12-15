package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** The donor supplies the use clock. Controlled callbacks heal 1, 2 and 3
 * points, so a skipped, duplicated or reordered frame changes the totals. */
final class BurstAimGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool=HeldPulseGameTest.donor();
    private final Focus source;
    private final Direction side;
    private int time;

    BurstAimGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        user=player(h,pos);
        owner=player(h,pos.south(8));
        side=(pos.getX()&15)<8 ? Direction.EAST : Direction.WEST;
        ConceptRules.write(tool).putString("mode","burst_aim_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
        source=held(owner,tool);
        time=level.getServer().getTickCount();
    }

    private void hp(LivingEntity who,int expected,String stage) {
        h.assertTrue(who.getHealth()==expected,stage+" expected "+expected+" got "+who.getHealth());
    }

    private void sequence(boolean enabled) {
        owner.startUsingItem(MAIN_HAND);
        h.assertTrue(owner.getUseItem()==tool,"No donor countdown");
        int[] ticks={1,4,8};
        for (int i=0;i<ticks.length;i++) {
            int amount=i+1;
            int remaining=duration(tool,owner)-ticks[i];
            owner.setHealth(4);
            try (var scope=AbilitySource.enter(owner,tool,remaining)) {
                UseEmissions.tick(tool,owner,remaining,()->owner.heal(amount));
            }
            hp(owner,enabled ? 4+amount : 4,"donor pulse "+i);
        }
        owner.stopUsingItem();
    }

    private void burst(Focus host) {
        var row=ConceptRules.entries(host).stream().filter(WavePicker::cadence).findFirst().orElseThrow();
        var packet=new SeverTraitRequestPacket(host.mode(),0,host.pos(),row.kind(),row.traitBit(),row.keyId(),0);
        h.assertTrue(row.keyId().endsWith("/0") && ConceptRules.cut(host,packet)
                && !ConceptRules.cut(host,packet),"Cannot select one full burst");
    }

    private void edit(Focus host,String axis,int before,int after) {
        String prefix=DirectionRules.EDIT+axis+":"+before+":direct/host/hold_heal/";
        var rows=ConceptRules.entries(host).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Missing "+prefix);
        String request=rows.get(0).keyId()+"/"+after;
        h.assertTrue(ActionRoutes.configure(host,request) && !ActionRoutes.configure(host,request),
                "Failed or stale edit "+request);
    }

    private Cow witness(BlockPos pos) {
        var cow=EntityType.COW.create(level);
        cow.moveTo(pos.getX()+.5,user.getEyeY()-cow.getEyeHeight(),pos.getZ()+.5,0,0);
        cow.setNoAi(true);
        cow.setHealth(4);
        h.assertTrue(level.addFreshEntity(cow) && level.getEntity(cow.getUUID())==cow,"Untracked witness");
        return cow;
    }

    private void aim(Direction facing,Cow expected) {
        user.setYRot(facing.toYRot());
        user.setYHeadRot(facing.toYRot());
        h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(level,user,32)==expected,"Wrong aim "+facing);
    }

    private void advance() {
        var runs=ActionSites.get(level).pulses;
        runs.tick(level,++time);
        runs.tick(level,time);
    }

    private void roundTrip() {
        var runs=ActionSites.get(level).pulses;
        var state=new CompoundTag();
        runs.save(state);
        var copy=new PulseRuns();
        copy.load(state.copy());
        var saved=new CompoundTag();
        copy.save(saved);
        h.assertTrue(!state.isEmpty() && state.equals(saved),"Active burst changed during reload");
        runs.load(saved);
    }

    private void shoot(ItemStack bow,Cow target,boolean changeAfterRelease) {
        user.setItemInHand(MAIN_HAND,bow);
        aim(Direction.SOUTH,target);
        int ammo=user.getOffhandItem().getCount(),wear=bow.getDamageValue();
        bow.use(level,user,MAIN_HAND);
        h.assertTrue(user.getUseItem()==bow,"No burst bow draw");
        bow.releaseUsing(level,user,duration(bow,user)-9);
        user.stopUsingItem();
        h.assertTrue(bow.getDamageValue()==wear+1 && user.getOffhandItem().getCount()==ammo-1,
                "Arrow did not pay its original cost");
        var shots=level.getEntitiesOfClass(AbstractArrow.class,user.getBoundingBox().inflate(2),
                arrow->!arrow.isRemoved() && arrow.getOwner()==user);
        h.assertTrue(shots.size()==1,"Missing or duplicate burst arrow");
        var arrow=shots.get(0);
        try {
            if (changeAfterRelease) edit(held(owner,bow),"recipient",2,1);
            hp(user,4,"release healed caster before contact");
            hp(target,6,"release healed target before contact");
            arrow.setDeltaMovement(0,0,1.2);
            for (int tick=0;tick<6 && !arrow.isRemoved();tick++) level.tickNonPassenger(arrow);
            var damage=target.getLastDamageSource();
            h.assertTrue(damage!=null && damage.is(DamageTypes.ARROW) && damage.getDirectEntity()==arrow
                    && damage.getEntity()==user,"Missing native burst impact");
        } finally { if (!arrow.isRemoved()) arrow.discard(); }
    }

    void arrow() {
        sequence(true);
        var suffix="user/heal"+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_HEAL));
        var paper=take(h,source,"hold_heal/item",suffix);
        var ticket=ConceptRules.key(paper);
        sequence(false);
        var pos=user.blockPosition().south(3);
        var bow=new ItemStack(Items.BOW);
        user.setItemInHand(OFF_HAND,new ItemStack(Items.ARROW,4));
        user.setHealth(4);
        level.addNewPlayer(user);
        var victim=witness(pos);
        try {
            victim.setHealth(6);
            shoot(bow,victim,false);
            int damage=6-(int)victim.getHealth();
            h.assertTrue(damage>=2 && damage<6,"Unexpected base arrow damage "+damage);
            victim.invulnerableTime=0;
            victim.setHealth(6);
            var host=held(owner,bow);
            give(h,host,reload(paper));
            burst(host);
            edit(host,"landing",0,1);
            edit(host,"recipient",0,2);
            bow=reload(bow);
            shoot(bow,victim,true);
            hp(victim,7-damage,"first impact");
            hp(user,4,"in-flight bow edit");
            // Leave a different living target in the exact impact position.
            victim.setPos(victim.getX()+side.getStepX()*2,victim.getY(),victim.getZ());
            var replacement=witness(pos);
            try {
                aim(Direction.SOUTH,replacement);
                roundTrip();
                for (int tick=1;tick<=9;tick++) {
                    advance();
                    hp(victim,(tick<3 ? 7 : tick<7 ? 9 : 12)-damage,"moving victim tick "+tick);
                    hp(replacement,4,"wrong victim at old position");
                    hp(user,4,"in-flight role changed");
                }
                replacement.setHealth(6);
                shoot(bow,replacement,false);
                for (int tick=0;tick<=9;tick++) {
                    if (tick>0) advance();
                    hp(user,tick<3 ? 5 : tick<7 ? 7 : 10,"next arrow tick "+tick);
                    hp(replacement,6-damage,"new target healed despite self role");
                    hp(victim,12-damage,"old shot repeated");
                }
                var back=take(h,held(owner,bow),"take/hold_heal","");
                h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(bow)==null,
                        "Shot duplicated or lost its ticket");
                give(h,source,reload(back));
                h.assertTrue(!ToolRatings.altered(tool) && bow.getDamageValue()==3
                        && user.getOffhandItem().getCount()==1,"Burst altered donor or shot cost");
                sequence(true);
                System.out.println("BURST_AIM_ARROW controlled=1,2,3 elapsed=0,3,7 damage="+damage
                        +" victim=moving old_site=0 in_flight=kept reload=1 next=self cost=3 ticket=1");
            } finally { replacement.discard(); }
        } finally {
            victim.discard();
            level.removePlayerImmediately(user,Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    void run(boolean melee) {
        sequence(true);
        var suffix="user/heal"+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_HEAL));
        var paper=take(h,source,"hold_heal/item",suffix);
        var ticket=ConceptRules.key(paper);
        sequence(false);
        var stick=new ItemStack(Items.STICK);
        var host=held(owner,stick);
        give(h,host,reload(paper));
        if (melee) edit(host,"landing",0,2);
        edit(host,"recipient",0,melee ? 2 : 3);
        burst(host); // Starting a burst must not clear the other two choices.
        stick=reload(stick);
        host=held(owner,stick);
        user.setItemInHand(MAIN_HAND,stick);
        user.setHealth(4);
        var front=witness(user.blockPosition().south(3));
        var other=witness(user.blockPosition().relative(side,2));
        level.addNewPlayer(user);
        try {
            h.assertTrue(level.getEntity(user.getUUID())==user,"Untracked caster");
            aim(Direction.SOUTH,front);
            stick.use(level,user,MAIN_HAND);
            hp(front,melee ? 4 : 5,"first use");
            hp(other,4,"bystander before hit");
            hp(user,4,"initial caster");
            if (melee) {
                h.assertTrue(other.hurt(level.damageSources().playerAttack(user),1),"Melee rejected");
                hp(other,4,"base hit and first pulse");
            } else aim(side,other);

            // This edit belongs to the next action. The running series must
            // retain the role, but only the melee role retains its victim.
            edit(host,"recipient",melee ? 2 : 3,1);
            advance();
            roundTrip();
            for (int tick=2;tick<=9;tick++) {
                if (tick==4) aim(Direction.SOUTH,front);
                advance();
                hp(front,melee ? 4 : tick<7 ? 5 : 8,"front tick "+tick);
                hp(other,4+(tick>=3 ? 2 : 0)+(melee && tick>=7 ? 3 : 0),"side tick "+tick);
                hp(user,4,"running edit tick "+tick);
                hp(owner,4,"donor tick "+tick);
            }
            if (melee) {
                other.invulnerableTime=0;
                h.assertTrue(other.hurt(level.damageSources().playerAttack(user),1),"Second hit rejected");
            } else stick.use(level,user,MAIN_HAND);
            for (int tick=0;tick<=9;tick++) {
                if (tick>0) advance();
                hp(user,tick<3 ? 5 : tick<7 ? 7 : 10,"next burst tick "+tick);
                hp(front,melee ? 4 : 8,"old gaze target");
                hp(other,melee ? 8 : 6,"old other target");
            }
            if (!melee) {
                edit(host,"recipient",1,3);
                front.setHealth(2);
                aim(Direction.SOUTH,front);
                stick.use(level,user,MAIN_HAND);
                hp(front,3,"First pulse before miss");
                user.setXRot(-90);
                for (int t=1;t<=7;t++) {
                    if (t==4) user.setXRot(0);
                    advance();
                    hp(front,t<7 ? 3 : 6,"Empty aim must skip only the middle wave");
                    hp(user,10,"Miss redirected to caster");
                }
                System.out.println("BURST_AIM_GAP applied=1,0,3 fallback=0 last_tick=7");
            }
            h.assertTrue(HitEffects.slots(level,stick,Part.HOLD_HEAL).isEmpty(),"Replay taught caster a heal");
            var back=take(h,host,"take/hold_heal","");
            h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(stick)==null,"Lost ticket");
            give(h,source,reload(back));
            h.assertTrue(!ToolRatings.altered(tool),"Donor remained cut");
            sequence(true);
        } finally {
            level.removePlayerImmediately(user,Entity.RemovalReason.DISCARDED);
            front.discard();
            other.discard();
        }
        System.out.println((melee ? "BURST_AIM_MELEE hit=side/side/side" : "BURST_AIM_LOOK aim=front/side/front")
                +" controlled=1,2,3 elapsed=0,3,7 reload=1 next=self/self/self restored=1 ticket=1");
        h.succeed();
    }
}
