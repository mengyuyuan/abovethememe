package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.HitMediaGameTest.HitMediaWitness;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** A stick fires a borrowed arrow. Its two independent effects can be
 * observed at the new shooter's feet or at the actual surface hit. */
final class MediaLandingGameTestCases {
    private static final String FLOP="minecraft:entity.guardian.flop";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack donor=HeldPulseGameTest.donor();
    private final ItemStack bow=new ItemStack(Items.BOW);
    private final Vec3 landing;
    private ItemStack stick=new ItemStack(Items.STICK);

    MediaLandingGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(2,4,2));
        owner=player(h,pos);
        user=player(h,pos.east(4));
        var floor=pos.east(4).south(5).below();
        level.setBlock(floor,Blocks.STONE.defaultBlockState(),3);
        landing=Vec3.atBottomCenterOf(floor.above());
        ConceptRules.write(donor).putString("mode","landing_media_"+owner.getStringUUID());
        ConceptRules.write(bow).putString("mode","landing_bow_"+owner.getStringUUID());
    }

    private AbstractArrow arrow(ServerPlayer shooter) {
        var list=level.getEntitiesOfClass(AbstractArrow.class,shooter.getBoundingBox().inflate(3),
                a->!a.isRemoved() && a.getOwner()==shooter);
        h.assertTrue(list.size()==1 && list.get(0).getDeltaMovement().lengthSqr()>0,"Lost or duplicated shot "+list);
        return list.get(0);
    }

    private void arm() {
        owner.setItemInHand(MAIN_HAND,bow);
        owner.setItemInHand(OFF_HAND,new ItemStack(Items.ARROW,2));
        bow.use(level,owner,MAIN_HAND);
        bow.releaseUsing(level,owner,duration(bow,owner)-12);
        owner.stopUsingItem();
        arrow(owner).discard();
        give(h,held(owner,stick),take(h,held(owner,bow),"release_shot/item","minecraft:arrow"));
    }

    private void check(HitMediaWitness probe,Vec3 point,boolean sound,boolean cloud) {
        if (sound) h.assertTrue(probe.point!=null && probe.point.distanceToSqr(point)<.001
                && probe.volume==.75f && probe.pitch==1.25f,"Sound at "+probe.point+" expected "+point);
        if (cloud) h.assertTrue(probe.particles.stream().anyMatch(p->p.getParticle()==ParticleTypes.CLOUD
                && p.getCount()==7 && p.getXDist()==.1f && p.getYDist()==.2f && p.getZDist()==.3f
                && p.getMaxSpeed()==.04f && point.distanceToSqr(p.getX(),p.getY(),p.getZ())<.001),
                "Missing original cloud packet at "+point);
        probe.expect(h,cloud ? 1 : 0,sound ? new String[]{FLOP} : new String[0]);
    }

    // Controlled use with a real sound event and particles, no projectile.
    private void emit(HitMediaWitness probe,boolean present) {
        owner.setItemInHand(MAIN_HAND,donor);
        try (var ignored=AbilitySource.enter(owner,donor,-1)) {
            UseEmissions.invoke(donor,owner,false,true,()->{
                level.playSound(null,owner.getX(),owner.getY(),owner.getZ(),SoundEvents.GUARDIAN_FLOP,
                        SoundSource.PLAYERS,.75f,1.25f);
                level.sendParticles(ParticleTypes.CLOUD,owner.getX(),owner.getY(),owner.getZ(),7,.1,.2,.3,.04);
                return true;
            });
        }
        check(probe,owner.position(),present,present);
    }

    private void route(Focus host,Part part,boolean onImpact) {
        String prefix=DirectionRules.EDIT+"landing:"+(onImpact ? 0 : 1)+":direct/host/"+part.name+"/";
        var options=ConceptRules.entries(host).stream().filter(e->e.keyId().startsWith(prefix)).toList();
        h.assertTrue(options.size()==1,"Missing distinct route "+prefix);
        var request=options.get(0).keyId()+(onImpact ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(host,request) && !ActionRoutes.configure(host,request),
                "Route failed or stale route still accepted "+prefix);
    }

    private void soundRecipient(Focus host,int before,int after) {
        String prefix=DirectionRules.EDIT+"recipient:"+before+":direct/host/use_sound/";
        var row=ConceptRules.entries(host).stream().filter(e->e.keyId().startsWith(prefix)).findFirst().orElseThrow();
        h.assertTrue(ActionRoutes.configure(host,row.keyId()+"/"+after),"No separate sound recipient");
    }

    private void split(HitMediaWitness probe,Focus host) {
        soundRecipient(host,0,1);
        var shot=launch(probe,false,false);
        soundRecipient(host,1,0);
        try {
            shot.setPos(landing.x,landing.y+.25,landing.z);
            shot.setDeltaMovement(0,-.75,0);
            level.tickNonPassenger(shot);
            h.assertTrue(probe.point!=null && probe.point.distanceToSqr(user.position())<.001
                    && probe.volume==.75f && probe.pitch==1.25f,"Sound did not follow the selected shooter");
            h.assertTrue(probe.particles.stream().anyMatch(p->p.getParticle()==ParticleTypes.CLOUD
                    && p.getCount()==7 && landing.distanceToSqr(p.getX(),p.getY(),p.getZ())<.001),
                    "Sound selection moved the cloud");
            probe.expect(h,1,FLOP);
            System.out.println("RECIPIENT_MEDIA_SPLIT sound=shooter cloud=impact count=7 in_flight=kept");
        } finally { shot.discard(); }
    }

    private AbstractArrow launch(HitMediaWitness probe,boolean sound,boolean cloud) {
        user.setItemInHand(MAIN_HAND,stick);
        stick.use(level,user,MAIN_HAND);
        check(probe,user.position(),sound,cloud);
        return arrow(user);
    }

    private void land(HitMediaWitness probe,AbstractArrow shot,boolean sound,boolean cloud) {
        try {
            shot.setPos(landing.x,landing.y+.25,landing.z);
            shot.setDeltaMovement(0,-.75,0);
            level.tickNonPassenger(shot);
            check(probe,landing,sound,cloud);
            if (!shot.isRemoved()) level.tickNonPassenger(shot);
            probe.expect(h,0);
        } finally {
            shot.discard();
        }
    }

    void transfer() {
        arm();
        var source=held(owner,donor);
        try (var probe=new HitMediaWitness(owner)) {
            emit(probe,true);
            give(h,held(owner,stick),take(h,source,"use_sound/item",FLOP));
            give(h,held(owner,stick),take(h,source,"use_particle/item","minecraft:cloud"));
            emit(probe,false);
            land(probe,launch(probe,true,true),false,false);
            route(held(owner,stick),Part.USE_SOUND,true);
            land(probe,launch(probe,false,true),true,false);
            route(held(owner,stick),Part.USE_PARTICLE,true);
            stick=reload(stick);
            split(probe,held(owner,stick));
            var both=launch(probe,false,false);
            var host=held(owner,stick);
            route(host,Part.USE_SOUND,false);
            land(probe,both,true,true);
            var last=launch(probe,true,false);
            give(h,source,take(h,host,"take/use_sound",""));
            give(h,source,take(h,host,"take/use_particle",""));
            land(probe,last,false,true);
            land(probe,launch(probe,false,false),false,false);
            give(h,held(owner,bow),take(h,host,"take/release_shot",""));
            h.assertTrue(MiningGrants.read(host)==null && !ToolRatings.altered(bow)
                    && !ToolRatings.altered(donor),"Residual landing changes after return");
            emit(probe,true);
        }
        System.out.println("LANDING_MEDIA_BORROWED controlled=flop+7 stick=release_arrow press=11/01/00/10/00 hit=00/10/11/01/00 snapshot=kept restored=1");
        h.succeed();
    }
}
