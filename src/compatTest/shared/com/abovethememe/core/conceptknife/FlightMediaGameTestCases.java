package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.HitMediaGameTest.HitMediaWitness;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.core.resonance.ActionMedia;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Observe server sound events and real outgoing particle packets after the launch callback. */
final class FlightMediaGameTestCases {
    private static final String SOUND="minecraft:entity.arrow.shoot", CLOUD="minecraft:cloud";
    private static final String FOREIGN="minecraft:entity.guardian.flop", FEEDBACK="minecraft:item.shield.block";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool;
    private final Focus source;
    private final String suffix;

    FlightMediaGameTestCases(GameTestHelper h,String name) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        user=player(h,owner.blockPosition().south(4));
        user.setYRot(-90);
        user.setYHeadRot(-90);
        tool=HeldPulseGameTest.donor();
        ConceptRules.write(tool).putString("mode","flight_media_"+name);
        owner.setItemInHand(MAIN_HAND,tool);
        source=held(owner,tool);
        suffix=FlightImpact.suffix(tool,Part.USE_SHOT,"minecraft:arrow");
    }

    private AbstractArrow launch(boolean spectral) {
        AbstractArrow shot=spectral ? EntityType.SPECTRAL_ARROW.create(level) : EntityType.ARROW.create(level);
        shot.setOwner(owner);
        shot.setPos(owner.getX(),owner.getEyeY(),owner.getZ()+.5);
        shot.setDeltaMovement(0,0,1);
        try (var scope=AbilitySource.enter(owner,tool,-1)) {
            h.assertTrue(UseEmissions.invoke(tool,owner,false,true,()->level.addFreshEntity(shot)),"Launch failed");
        }
        return shot;
    }

    private AbstractArrow arrow() { return launch(false); }

    private ItemStack cut(Part part,String id) {
        return take(h,source,part.name+"/item",id+suffix);
    }

    private void check(HitMediaWitness probe,Vec3 at,boolean sound,boolean particles) {
        if (sound) h.assertTrue(probe.point!=null && probe.point.distanceToSqr(at)<.001
                && probe.volume==.75f && probe.pitch==1.25f,"Wrong shot sound "+probe.point+" expected "+at);
        if (particles) {
            var clouds=probe.particles.stream().filter(p->p.getParticle()==ParticleTypes.CLOUD).toList();
            h.assertTrue(clouds.size()==1,"Expected one cloud burst "+clouds);
            var p=clouds.get(0);
            h.assertTrue(p.getCount()==7 && p.getXDist()==.1f && p.getYDist()==.2f && p.getZDist()==.3f
                    && p.getMaxSpeed()==.04f && at.distanceToSqr(p.getX(),p.getY(),p.getZ())<.001,
                    "Wrong cloud burst at "+p.getX()+","+p.getY()+","+p.getZ()+" expected "+at);
        }
        probe.expect(h,particles ? 1 : 0,sound ? new String[]{SOUND} : new String[0]);
    }

    private void hit(AbstractArrow shot,Cow victim,Runnable extra) {
        shot.setPos(owner.getX(),owner.getY(),owner.getZ()+3);
        victim.setPos(shot.position());
        var previous=ActionMedia.swapEmitter(shot);
        try {
            FlightImpact.tick(shot,()->{
                FlightImpact.hit(shot,victim);
                extra.run();
                victim.hurt(level.damageSources().arrow(shot,owner),3);
                shot.playSound(SoundEvents.ARROW_SHOOT,.75f,1.25f);
                level.sendParticles(ParticleTypes.CLOUD,shot.getX(),shot.getY(),shot.getZ(),7,.1,.2,.3,.04);
            });
        } finally {
            ActionMedia.swapEmitter(previous);
            shot.discard();
        }
    }

    private void impact(HitMediaWitness probe,AbstractArrow shot,boolean sound,boolean particles,boolean damage) {
        var victim=EntityType.COW.create(level);
        hit(shot,victim,()->{});
        h.assertTrue(victim.getMaxHealth()-victim.getHealth()==(damage ? 3 : 0),"Unexpected damage "+victim.getHealth());
        check(probe,victim.position(),sound,particles);
    }

    private void stick(HitMediaWitness probe,ItemStack paper,Part part) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        var cow=EntityType.COW.create(level);
        cow.moveTo(user.getX()+3,user.getEyeY()-cow.getEyeHeight(),user.getZ(),90,0);
        try {
            h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,user,32)==cow,
                    "Missing new aim");
            stick.use(level,user,MAIN_HAND);
            check(probe,cow.position(),part==Part.SHOT_SOUND,part==Part.SHOT_PARTICLE);
            h.assertTrue(cow.getHealth()==cow.getMaxHealth() && level.getEntitiesOfClass(AbstractArrow.class,
                    user.getBoundingBox().inflate(4),a->a.getOwner()==user).isEmpty(),"Stick also replayed shot or damage");
            give(h,source,take(h,held(owner,stick),"take/"+part.name,""));
            stick.use(level,user,MAIN_HAND);
            probe.expect(h,0);
        } finally { cow.discard(); }
    }

    void channels() {
        try (var probe=new HitMediaWitness(owner)) {
            impact(probe,arrow(),true,true,true);
            var sound=cut(Part.SHOT_SOUND,SOUND);
            impact(probe,arrow(),false,true,true);
            var cloud=cut(Part.SHOT_PARTICLE,CLOUD);
            impact(probe,arrow(),false,false,true);
            stick(probe,sound,Part.SHOT_SOUND);
            impact(probe,arrow(),true,false,true);
            stick(probe,cloud,Part.SHOT_PARTICLE);
            impact(probe,arrow(),true,true,true);
            var damage=cut(Part.SHOT_DAMAGE,"target/minecraft:arrow");
            impact(probe,arrow(),true,true,false);
            give(h,source,damage);
            impact(probe,arrow(),true,true,true);
        }
        pass("CHANNELS controlled sound_particle_damage=111/011/001/101/111/110/111 stick=aimed volume=.75 pitch=1.25 cloud=7");
    }

    void snapshot() {
        try (var probe=new HitMediaWitness(owner)) {
            impact(probe,arrow(),true,true,true);
            var beforeCut=arrow();
            var sound=cut(Part.SHOT_SOUND,SOUND);
            var cloud=cut(Part.SHOT_PARTICLE,CLOUD);
            impact(probe,beforeCut,true,true,true);
            impact(probe,launch(true),true,true,true);
            var beforeReturn=arrow();
            give(h,source,sound);
            give(h,source,cloud);
            impact(probe,beforeReturn,false,false,true);
            impact(probe,arrow(),true,true,true);
        }
        pass("SNAPSHOT controlled before_cut=11 spectral=11 before_return=00 restored=11 damage=3");
    }

    private void feedback(HitMediaWitness probe,boolean cut) {
        var victim=new Cow(EntityType.COW,level) {
            @Override protected void playHurtSound(DamageSource cause) {
                playSound(SoundEvents.SHIELD_BLOCK,1,1);
                h.getLevel().sendParticles(ParticleTypes.CRIT,getX(),getY(),getZ(),2,0,0,0,.1);
            }
        };
        var bystander=EntityType.COW.create(level);
        hit(arrow(),victim,()->{
            // Same coordinates and even the same sound as the arrow, but a different emitter.
            bystander.setPos(victim.position());
            bystander.playSound(SoundEvents.GUARDIAN_FLOP,1,1);
            bystander.playSound(SoundEvents.ARROW_SHOOT,1,1);
        });
        h.assertTrue(victim.getMaxHealth()-victim.getHealth()==3 && probe.particles.stream()
                .anyMatch(p->p.getParticle()==ParticleTypes.CRIT && p.getCount()==2),"Lost hurt response");
        if (cut) probe.expect(h,0,FOREIGN,SOUND,FEEDBACK);
        else probe.expect(h,1,FOREIGN,SOUND,FEEDBACK,SOUND);
    }

    void scope() {
        try (var probe=new HitMediaWitness(owner)) {
            feedback(probe,false);
            var sounds=HitEffects.slots(level,tool,Part.SHOT_SOUND);
            var particles=HitEffects.slots(level,tool,Part.SHOT_PARTICLE);
            h.assertTrue(sounds.equals(Set.of(SOUND+suffix)) && particles.equals(Set.of(CLOUD+suffix)),
                    "Foreign emitter or victim feedback learned "+sounds+" "+particles);
            var sound=cut(Part.SHOT_SOUND,SOUND);
            var cloud=cut(Part.SHOT_PARTICLE,CLOUD);
            feedback(probe,true);
            give(h,source,cloud);
            give(h,source,sound);
            feedback(probe,false);
        }
        pass("SCOPE controlled same_position=isolated hurt_feedback=kept other_emitter=kept recorded=1+1");
    }

    private void pass(String result) {
        h.assertTrue(!ToolRatings.altered(tool),"Flight cuts remained");
        System.out.println("FLIGHT_MEDIA_"+result);
        h.succeed();
    }
}
