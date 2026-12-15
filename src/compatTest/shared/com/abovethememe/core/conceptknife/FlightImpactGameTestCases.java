package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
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

/** Real projectile spawns with a controlled hit after the item callback has ended. */
final class FlightImpactGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer actor,other;
    private final ItemStack tool;
    private final Focus source;
    private final String mode;

    FlightImpactGameTestCases(GameTestHelper h,String name) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(3,4,3));
        actor=player(h,pos);
        other=player(h,pos.south(3));
        tool=HeldPulseGameTest.donor();
        ConceptRules.write(tool).putString("mode","flight_"+name);
        actor.setItemInHand(MAIN_HAND,tool);
        source=held(actor,tool);
        mode=ReleaseSamples.mode(ObservedItemUse.heldKey(tool));
    }

    private AbstractArrow launch(ServerPlayer owner,String stage,boolean spectral) {
        var level=h.getLevel();
        AbstractArrow shot=spectral ? EntityType.SPECTRAL_ARROW.create(level) : EntityType.ARROW.create(level);
        shot.setOwner(owner);
        shot.setPos(owner.getX(),owner.getEyeY(),owner.getZ()+.5);
        shot.setDeltaMovement(0,0,1);
        shot.setRemainingFireTicks(100);
        int remaining=stage.equals("use") ? -1 : duration(tool,owner)-5;
        boolean held=stage.equals("held");
        if (held) owner.startUsingItem(MAIN_HAND);
        try (var scope=AbilitySource.enter(owner,tool,remaining)) {
            Runnable spawn=()->h.assertTrue(level.addFreshEntity(shot),"Lost shot "+stage);
            if (held) UseEmissions.tick(tool,owner,remaining,spawn);
            else UseEmissions.invoke(tool,owner,stage.equals("release"),true,()->{spawn.run();return true;});
        } finally {
            if (held) owner.stopUsingItem();
        }
        return shot;
    }

    private AbstractArrow arrow() { return launch(actor,"use",false); }

    private ItemStack cut(String channel,String operation,String stage,String type) {
        String suffix="target/"+operation+"@shot/"+stage+"/minecraft:"+type+mode;
        return take(h,source,"shot_"+channel+"/item",suffix);
    }

    private void check(Cow v,int damage,boolean fire,boolean slow,double push) {
        var effect=v.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        var delta=v.getDeltaMovement();
        h.assertTrue(v.getMaxHealth()-v.getHealth()==damage && Math.max(0,v.getRemainingFireTicks())==(fire ? 80 : 0)
                && (slow ? effect!=null && effect.getDuration()==72 && effect.getAmplifier()==1 : effect==null)
                && (push<0 || Math.abs(delta.horizontalDistance()-push)<.001),
                "Unexpected impact hp="+v.getHealth()+" burn="+v.getRemainingFireTicks()+" effect="+effect+" movement="+delta);
    }

    private void impact(AbstractArrow shot,ServerPlayer owner,int damage,boolean fire,boolean slow,double push) {
        var level=h.getLevel();
        var v=EntityType.COW.create(level);
        v.moveTo(owner.getX(),owner.getY(),owner.getZ()+2,0,0);
        try {
            h.assertTrue(shot.getOwner()==owner && shot.isOnFire(),"Launch state changed");
            FlightImpact.tick(shot,()->{
                FlightImpact.hit(shot,v);
                ToolWorkHooks.ignite(v,4);
                v.hurt(level.damageSources().arrow(shot,owner),3);
                v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,72,1),owner);
                // Isolate the separate knockback from the vanilla recoil inside hurt.
                v.setDeltaMovement(Vec3.ZERO);
                v.knockback(.75,0,-1);
            });
            check(v,damage,fire,slow,push);
            if (damage>0) h.assertTrue(v.getLastHurtByMob()==owner,"Shot credited to wrong player");
        } finally { shot.discard(); }
    }

    private void full(AbstractArrow shot) { impact(shot,actor,3,true,true,.75); }

    void snapshot() {
        var level=h.getLevel();
        level.addNewPlayer(other);
        try {
            full(arrow());
            var beforeCut=arrow();
            var paper=cut("damage","minecraft:arrow","use","arrow");
            actor.setItemInHand(MAIN_HAND,new ItemStack(Items.STICK));
            other.setItemInHand(MAIN_HAND,tool);
            full(beforeCut);
            var beforeReturn=launch(other,"use",false);
            other.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            actor.setItemInHand(MAIN_HAND,tool);
            give(h,source,reload(paper));
            var tag=beforeReturn.saveWithoutId(new CompoundTag());
            beforeReturn.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            var loaded=EntityType.ARROW.create(level);
            loaded.load(tag);
            h.assertTrue(level.addFreshEntity(loaded),"Arrow reload failed");
            impact(loaded,other,0,true,true,.75);
            full(arrow());
            h.assertTrue(!ToolRatings.altered(tool),"Snapshot donor still cut");
        } finally { level.removePlayerImmediately(other,Entity.RemovalReason.DISCARDED); }
        pass("SNAPSHOT controlled handoff=1 before_cut=3 before_return_reloaded=0 restored=3");
    }

    private void stick(ItemStack paper,String channel,int damage,boolean slow,double push) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),reload(paper));
        stick=reload(stick);
        other.setItemInHand(MAIN_HAND,stick);
        other.setYRot(-90);
        other.setYHeadRot(-90);
        var v=EntityType.COW.create(h.getLevel());
        v.moveTo(other.getX()+3,other.getEyeY()-v.getEyeHeight(),other.getZ(),90,0);
        try {
            h.assertTrue(h.getLevel().addFreshEntity(v)
                    && ConceptKnifeDispatcher.findAimedLiving(h.getLevel(),other,32)==v,"Missing aimed cow");
            stick.use(other.level(),other,MAIN_HAND);
            check(v,damage,false,slow,push);
            if (damage>0) h.assertTrue(v.getLastHurtByMob()==other,"Graft retained original owner");
            if (push>0) h.assertTrue(v.getDeltaMovement().x>.74,"Graft retained original heading");
            give(h,source,take(h,held(actor,stick),"take/shot_"+channel,""));
            h.assertTrue(MiningGrants.on(stick)==null,"Sticky impact after return");
        } finally { v.discard(); }
    }

    void channels() {
        full(arrow());
        var slow=cut("status","minecraft:slowness","use","arrow");
        impact(arrow(),actor,3,true,false,.75);
        var push=cut("push","push","use","arrow");
        impact(arrow(),actor,3,true,false,0);
        var damage=cut("damage","minecraft:arrow","use","arrow");
        impact(arrow(),actor,0,true,false,0);
        stick(slow,"status",0,true,0);
        impact(arrow(),actor,0,true,true,0);
        stick(push,"push",0,false,.75);
        stick(damage,"damage",3,false,-1);
        full(arrow());
        h.assertTrue(!ToolRatings.altered(tool),"Channel cuts remained");
        pass("CHANNELS controlled split=slowness,push,damage fire=80 aimed_stick=72t_II,.75_east,3 new_owner=1 restored=1");
    }

    void phases() {
        full(arrow());
        full(launch(actor,"use",true));
        full(launch(actor,"release",false));
        full(launch(actor,"held",false));
        var fire=cut("fire","fire","use","arrow");
        impact(arrow(),actor,3,false,true,.75);
        full(launch(actor,"use",true));
        full(launch(actor,"release",false));
        full(launch(actor,"held",false));
        var heldFire=cut("fire","fire","held","arrow");
        impact(launch(actor,"held",false),actor,3,false,true,.75);
        full(launch(actor,"release",false));
        give(h,source,heldFire);
        full(launch(actor,"held",false));
        var at=other.blockPosition().below();
        h.getLevel().setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(actor,at);
        give(h,floor,fire);
        other.move(MoverType.SELF,new Vec3(0,-.1,0));
        h.assertTrue(other.getRemainingFireTicks()==80 && !actor.isOnFire(),"Wrong floor recipient");
        other.clearFire();
        ActionSites.stepped(h.getLevel(),at,other);
        h.assertTrue(!other.isOnFire(),"Repeated floor contact");
        give(h,source,take(h,floor,"take/shot_fire",""));
        full(arrow());
        h.assertTrue(!ToolRatings.altered(tool),"Stage cuts remained");
        pass("PHASES controlled fire_use=80/0/80 spectral=80 held=80/0/80 release=80 step=80/0");
    }

    private void pass(String result) {
        System.out.println("FLIGHT_IMPACT_"+result);
        h.succeed();
    }
}
