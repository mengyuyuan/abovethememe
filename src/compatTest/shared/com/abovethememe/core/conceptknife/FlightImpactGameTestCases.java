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

    // Three distinct frames exercise the primary launcher and both variants.
    private ItemStack burstStick() {
        var level=h.getLevel();
        actor.startUsingItem(MAIN_HAND);
        try {
            for (int n=0;n<3;n++) {
                var shot=EntityType.ARROW.create(level);
                shot.setOwner(actor);
                shot.setPos(actor.getX(),actor.getEyeY(),actor.getZ()+.5);
                shot.setDeltaMovement(0,0,1+n*.25);
                shot.setRemainingFireTicks(100);
                int left=duration(tool,actor)-n*2;
                try (var scope=AbilitySource.enter(actor,tool,left)) {
                    UseEmissions.tick(tool,actor,left,()->h.assertTrue(level.addFreshEntity(shot),"No held arrow"));
                }
                full(shot);
            }
        } finally { actor.stopUsingItem(); }
        var part=ToolRatings.Part.HOLD_SHOT;
        var launch=take(h,source,"hold_shot/item","minecraft:arrow"+HeldPulse.suffix(UseEmissions.key(tool,part)));
        var paper=held(actor,launch);
        var row=ConceptRules.entries(paper).stream().filter(WavePicker::cadence).findFirst().orElseThrow();
        h.assertTrue(ToolRatings.configure(paper,row.keyId()),"Cannot enable burst");
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),reload(launch));
        return reload(stick);
    }

    private AbstractArrow current(ServerPlayer owner,int n) {
        var arrows=h.getLevel().getEntitiesOfClass(AbstractArrow.class,owner.getBoundingBox().inflate(2),
                e->!e.isRemoved() && KnifeCombatMemory.isReplay(e));
        h.assertTrue(arrows.size()==1 && arrows.get(0).getOwner()==owner
                && Math.abs(arrows.get(0).getDeltaMovement().length()-(1+n*.25))<1e-5,
                "Wrong burst arrow, variant or owner at "+n+" "+arrows);
        return arrows.get(0);
    }

    private void rest(ServerPlayer owner,int damage) {
        var level=h.getLevel();
        var runs=ActionSites.get(level).pulses;
        int start=level.getServer().getTickCount();
        for (int t=1;t<=5;t++) {
            runs.tick(level,start+t);
            if (t%2==0) impact(current(owner,t/2),owner,damage,true,true,.75);
            h.assertTrue(level.getEntitiesOfClass(AbstractArrow.class,actor.getBoundingBox().inflate(6),
                    e->!e.isRemoved() && KnifeCombatMemory.isReplay(e)).isEmpty(),"Extra arrow at "+t);
        }
    }

    void preserveBurstImpacts() {
        var level=h.getLevel();
        level.addNewPlayer(actor);
        level.addNewPlayer(other);
        try {
            var stick=burstStick();
            other.setItemInHand(MAIN_HAND,stick);
            var mounted=MiningGrants.on(stick);
            var state=mounted.getCompound(mounted.getAllKeys().iterator().next());
            var fake=new CompoundTag();
            var group=new CompoundTag();
            group.putUUID("target/minecraft:arrow@shot/held/minecraft:arrow"+mode,java.util.UUID.randomUUID());
            fake.put(ToolRatings.Part.SHOT_DAMAGE.field,group);
            // A prefilled snapshot on the carrier must not suppress the first volley.
            state.put("above$burstImpacts",fake);
            stick.use(level,other,MAIN_HAND);
            var first=current(other,0);
            var damage=cut("damage","minecraft:arrow","held","arrow");
            var tail=take(h,ConceptRules.self(other),"rest","");
            impact(first,other,3,true,true,.75);
            give(h,ConceptRules.self(actor),reload(tail));
            rest(actor,3);

            // This burst starts with damage detached. Reattaching mid-run and
            // loading its saved cursor must not restore damage on frames 2 or 3.
            state.put("above$burstImpacts",new CompoundTag());
            stick.use(level,other,MAIN_HAND);
            first=current(other,0);
            give(h,source,reload(damage));
            impact(first,other,0,true,true,.75);
            var saved=new CompoundTag();
            var runs=ActionSites.get(level).pulses;
            runs.save(saved);
            runs.load(saved.copy());
            rest(other,0);

            stick.use(level,other,MAIN_HAND);
            impact(current(other,0),other,3,true,true,.75);
            rest(other,3);

            // Old unfinished runs never recorded an impact snapshot. Only
            // those saved runs keep the pre-upgrade, per-projectile lookup.
            stick.use(level,other,MAIN_HAND);
            first=current(other,0);
            var legacy=new CompoundTag();
            runs.save(legacy);
            var entries=legacy.getList("above$bursts",net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i=0;i<entries.size();i++)
                entries.getCompound(i).getCompound("sample").remove("above$burstImpacts");
            runs.load(legacy);
            var detached=cut("damage","minecraft:arrow","held","arrow");
            impact(first,other,3,true,true,.75);
            rest(other,0);
            give(h,source,detached);
            give(h,source,take(h,held(actor,stick),"take/hold_shot",""));
            h.assertTrue(!ToolRatings.altered(tool),"Launcher not restored");
        } finally {
            level.removePlayerImmediately(other,Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(actor,Entity.RemovalReason.DISCARDED);
        }
        System.out.println("SPLIT_REST_IMPACT controlled cut=3/3/3 transfer=1+2 restore=0/0/0 next=3/3/3 variants=3 forged=ignored saved=1 legacy=3/0/0");
        h.succeed();
    }

    private void pass(String result) {
        System.out.println("FLIGHT_IMPACT_"+result);
        h.succeed();
    }
}
