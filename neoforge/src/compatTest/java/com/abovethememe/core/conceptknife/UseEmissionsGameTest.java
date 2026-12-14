package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.particles.ParticleTypes;
import com.abovethememe.core.conceptknife.HitMediaGameTest.HitMediaWitness;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class UseEmissionsGameTest {
    private static final String SOUND="minecraft:entity.zombie.infect";
    private static final String SHOT="iceandfire:dread_lich_skull";
    private static final ToolRatings LAYER=new ToolRatings();

    private static ItemStack tool(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:"+name)).orElseThrow());
    }
    private static ItemStack take(GameTestHelper h,Focus f,String path,String id) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+path+"/")
                && r.keyId().endsWith(id)).findFirst().orElseThrow(()->new AssertionError(
                        "Missing "+path+" "+id+" from "+rows.stream().map(r->r.keyId()).toList()));
        String key=row.keyId().substring(ToolRatings.PREFIX.length());
        var paper=LAYER.cut(f,key);
        h.assertTrue(!paper.isEmpty() && LAYER.cut(f,key).isEmpty(),"Duplicate "+key);
        return paper;
    }
    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Cannot apply "+ConceptRules.key(paper));
    }

    private static ItemStack staff(ServerPlayer p,String mode) {
        var s=tool("lich_staff");
        ConceptRules.write(s).putString("mode",mode);
        p.setItemInHand(MAIN_HAND,s);
        p.setYRot(0);
        p.setXRot(0);
        return s;
    }
    private static void use(ServerPlayer p,ItemStack stack) {
        p.setItemInHand(MAIN_HAND,stack);
        p.getCooldowns().removeCooldown(stack.getItem());
        stack.use(p.level(),p,MAIN_HAND);
    }
    private static AbstractArrow collect(GameTestHelper h,Vec3 at,String id,int count) {
        var shots=h.getLevel().getEntitiesOfClass(AbstractArrow.class,new AABB(at,at).inflate(3),
                a->!a.isRemoved() && BuiltInRegistries.ENTITY_TYPE.getKey(a.getType()).toString().equals(id));
        shots.forEach(AbstractArrow::discard);
        h.assertTrue(shots.size()==count,"Expected "+count+" "+id+" got "+shots.size()+" near "+at);
        return shots.isEmpty() ? null : shots.get(0);
    }
    private static AbstractArrow skull(GameTestHelper h,LivingEntity actor,boolean replay) {
        var shot=collect(h,actor.position(),SHOT,1);
        h.assertTrue(shot.getOwner()==actor && shot.getBaseDamage()==6 && KnifeCombatMemory.isReplay(shot)==replay,
                "Ownership/damage "+shot.getOwner()+" base="+shot.getBaseDamage()+" replay="+KnifeCombatMemory.isReplay(shot));
        return shot;
    }
    private static ItemStack move(GameTestHelper h,Focus f) {
        return take(h,f,"take/use_shot","");
    }

    @GameTest(template="arena",batch="use_emissions",timeoutTicks=160)
    public static void staffSoundAndShotMoveSeparately(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=staff(p,"active_staff");
            var source=held(p,s);
            try (var sounds=new HitMediaWitness(p)) {
                use(p,s);
                var velocity=skull(h,p,false).getDeltaMovement();
                sounds.expect(h,0,SOUND);
                var shot=take(h,source,"use_shot/item",SHOT);
                int spent=s.getDamageValue();
                use(p,s);
                collect(h,p.position(),SHOT,0);
                sounds.expect(h,0,SOUND);
                h.assertTrue(s.getDamageValue()==spent+1 && p.getCooldowns().isOnCooldown(s.getItem()),"Donor resources changed");
                var tone=take(h,source,"use_sound/item",SOUND);
                use(p,s);
                collect(h,p.position(),SHOT,0);
                sounds.expect(h,0);
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),shot);
                stick=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(stick));
                q.setYRot(-90);
                q.setXRot(-30);
                use(q,stick);
                var fired=skull(h,q,true);
                var rotated=velocity.xRot((float)Math.toRadians(30)).yRot((float)Math.toRadians(90));
                h.assertTrue(fired.getDeltaMovement().distanceToSqr(rotated)<1e-6,
                        "Used pre-spawn velocity "+fired.getDeltaMovement()+" expected "+rotated);
                h.assertTrue(Math.abs(fired.getYRot()-Math.toDegrees(Math.atan2(rotated.x,rotated.z)))<.01
                                && Math.abs(fired.getXRot()-Math.toDegrees(Math.atan2(rotated.y,rotated.horizontalDistance())))<.01,
                        "Skull rotation disagrees with its initial motion");
                sounds.expect(h,0);
                h.assertTrue(HitEffects.slots(h.getLevel(),stick,ToolRatings.Part.USE_SHOT).isEmpty(),"Host learned a duplicate");
                var bone=new ItemStack(Items.BONE);
                give(h,held(p,bone),tone);
                use(q,bone);
                collect(h,q.position(),SHOT,0);
                sounds.expect(h,0,SOUND);
                give(h,source,move(h,held(p,stick)));
                use(p,s);
                skull(h,p,false);
                sounds.expect(h,0);
                give(h,source,take(h,held(p,bone),"take/use_sound",""));
                use(p,s);
                skull(h,p,false);
                sounds.expect(h,0,SOUND);
                h.assertTrue(!ToolRatings.altered(s),"Holes survived restoration");
                System.out.println("CAST_STAFF real=iceandfire:lich_staff skull=6 sound=infect stick=yaw+pitch bone=sound wear=kept cooldown=kept restored=one");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="use_emissions",timeoutTicks=160)
    public static void skillBirdStickPowerAndMeal(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=staff(p,"active_hosts");
            use(p,s);
            skull(h,p,false);
            var friend=ConceptRules.entity(p,q);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            give(h,friend,take(h,held(p,s),"use_shot/item",SHOT));
            var spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(q).stream()
                    .filter(UseGrants::skill).findFirst().orElseThrow();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(h.getLevel(),q,spec),"Skill failed");
            skull(h,q,true);
            var chicken=EntityType.CHICKEN.create(h.getLevel());
            chicken.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
            var bird=ConceptRules.entity(p,chicken);
            give(h,bird,move(h,friend));
            h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(h.getLevel(),q,spec)
                    && !NativeMobMechanicEngine.collectAllAvailableActiveSkills(q).contains(spec),"Former owner can still cast");
            ActionRoutes.natural(chicken,true);
            collect(h,chicken.position(),SHOT,0);
            ActionRoutes.natural(chicken,false);
            skull(h,chicken,true);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),move(h,bird));
            ActionRoutes.natural(chicken,false);
            collect(h,chicken.position(),SHOT,0);
            use(q,stick);
            skull(h,q,true);
            var level=h.getLevel();
            level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
            var wall=ConceptRules.block(p,pos).on(Direction.EAST);
            give(h,wall,move(h,held(p,stick)));
            level.setBlockAndUpdate(pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            ActionSites.power(level,pos);
            ActionSites.power(level,pos);
            var projectile=collect(h,Vec3.atCenterOf(pos),SHOT,1);
            h.assertTrue(projectile.getX()>pos.getX()+1 && projectile.getDeltaMovement().x>0 &&
                    KnifeCombatMemory.isReplay(projectile),"Outlet wrong "+projectile.position()+" "+projectile.getDeltaMovement());
            level.removeBlock(pos.west(),false);
            ActionSites.power(level,pos);
            var apple=new ItemStack(Items.APPLE);
            give(h,held(p,apple),move(h,wall));
            level.setBlockAndUpdate(pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            ActionSites.power(level,pos);
            q.setItemInHand(MAIN_HAND,apple);
            q.getFoodData().setFoodLevel(8);
            apple.use(level,q,MAIN_HAND);
            q.stopUsingItem();
            collect(h,q.position(),SHOT,0);
            finish(q,apple);
            skull(h,q,true);
            h.assertTrue(apple.isEmpty(),"Meal not consumed");
            System.out.println("CAST_FIVE player=selector chicken=egg_event stick=right_click brick=east_once apple=finish_only stale=off");
            h.succeed();
        });
    }

    private static void release(GameTestHelper h,ServerPlayer p,ItemStack bow,int duration) {
        p.setItemInHand(MAIN_HAND,bow);
        var ammo=bow.is(Items.BOW) ? new ItemStack(Items.ARROW) : tool("dragonbone_arrow");
        ammo.setCount(3);
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ammo);
        bow.use(h.getLevel(),p,MAIN_HAND);
        h.assertTrue(p.isUsingItem(),"Bow draw failed");
        bow.releaseUsing(h.getLevel(),p,bow.getUseDuration(p)-duration);
        p.stopUsingItem();
    }

    @GameTest(template="arena",batch="use_emissions",timeoutTicks=160)
    public static void releaseAndUseAreIndependent(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var bow=new ItemStack(Items.BOW);
            ConceptRules.write(bow).putString("mode","active_release");
            release(h,p,bow,1);
            h.assertTrue(HitEffects.slots(h.getLevel(),bow,ToolRatings.Part.RELEASE_SHOT).isEmpty(),"Unfired release learned");
            release(h,p,bow,20);
            String id="minecraft:arrow";
            var motion=collect(h,p.position(),id,1).getDeltaMovement();
            h.assertTrue(HitEffects.slots(h.getLevel(),bow,ToolRatings.Part.USE_SHOT).isEmpty(),"Mixed draw and release");
            var source=held(p,bow);
            var arrow=take(h,source,"release_shot/item",id);
            release(h,p,bow,20);
            collect(h,p.position(),id,0);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),arrow);
            use(p,stick);
            var out=collect(h,p.position(),id,1);
            h.assertTrue(out.getOwner()==p && out.getDeltaMovement().distanceToSqr(motion)<1e-6 &&
                    out.pickup==AbstractArrow.Pickup.DISALLOWED,"Arrow ownership or velocity");
            give(h,source,take(h,held(p,stick),"take/release_shot",""));
            release(h,p,bow,20);
            collect(h,p.position(),id,1);
            System.out.println("CAST_RELEASE bow=20 abort=empty extracted=release stick=arrow restored=one");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="use_emissions",timeoutTicks=160)
    public static void useParticlesDoNotSilenceReleaseOrHit(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var s=staff(p,"active_particles");
            var source=held(p,s);
            try (var witness=new HitMediaWitness(p)) {
                java.util.function.Supplier<Integer> emit=()->h.getLevel().sendParticles(ParticleTypes.CLOUD,
                        p.getX(),p.getEyeY(),p.getZ(),0,.25,.15,0,1);
                UseEmissions.invoke(s,p,false,true,emit);
                UseEmissions.invoke(s,p,true,true,emit);
                witness.expect(h,2);
                var first=take(h,source,"use_particle/item","minecraft:cloud");
                UseEmissions.invoke(s,p,false,true,emit);
                witness.expect(h,0);
                UseEmissions.invoke(s,p,true,true,emit);
                witness.expect(h,1);
                var second=take(h,source,"release_particle/item","minecraft:cloud");
                UseEmissions.invoke(s,p,true,true,emit);
                witness.expect(h,0);
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),first);
                use(p,stick);
                witness.expect(h,1);
                give(h,source,second);
                UseEmissions.invoke(s,p,true,false,emit);
                witness.expect(h,1);
                UseEmissions.invoke(s,p,false,false,emit);
                witness.expect(h,0);
                give(h,source,take(h,held(p,stick),"take/use_particle",""));
                UseEmissions.invoke(s,p,false,true,emit);
                witness.expect(h,1);
                System.out.println("CAST_PARTICLES same=cloud press=1 release=1 borrowed_cut=quiet restored=both");
            }
            h.succeed();
        });
    }

    private static final String ARROW="iceandfire:dragon_arrow";
    private static final String DRAW="minecraft:entity.arrow.shoot";
    private static final ToolRatings.Part RELEASE=ToolRatings.Part.RELEASE_SHOT;

    private static ItemStack dragonBow(String variant) {
        var bow=tool("dragonbone_bow");
        ConceptRules.write(bow).putString("mode",variant);
        return bow;
    }

    private static AbstractArrow draw(GameTestHelper h,ServerPlayer p,ItemStack bow,int ticks,int count) {
        release(h,p,bow,ticks);
        var shot=collect(h,p.position(),ARROW,count);
        if (shot!=null) h.assertTrue(shot.getOwner()==p && shot.isCritArrow()==(ticks>=20)
                && !KnifeCombatMemory.isReplay(shot),"Wrong original draw "+ticks);
        return shot;
    }

    private static String detail(ItemStack stack,String id,String ticks) {
        return id+"@"+ticks+ReleaseSamples.mode(UseEmissions.key(stack,true));
    }

    private static String key(Focus src,String slot) {
        return ConceptRules.entries(src).stream().map(row->row.keyId())
                .filter(k->k.startsWith(ToolRatings.PREFIX+"release_shot/item/") && k.endsWith("/"+slot))
                .map(k->k.substring(ToolRatings.PREFIX.length())).findFirst().orElseThrow();
    }

    @GameTest(template="arena",batch="use_emissions",timeoutTicks=160)
    public static void splitTwoDrawsOfOneModBow(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var bow=dragonBow("n28_red");
            var src=held(p,bow);
            var quick=detail(bow,ARROW,"5");
            var full=detail(bow,ARROW,"20+");
            double fast=0;
            for (String variant:java.util.List.of("n28_red","n28_blue")) {
                var fresh=dragonBow(variant);
                h.assertTrue(HitEffects.slots(h.getLevel(),fresh,RELEASE).isEmpty(),"Variant learned another mode");
                for (var user:java.util.List.of(p,q)) {
                    var donor=user==p && variant.equals("n28_red") ? bow : dragonBow(variant);
                    int light=variant.equals("n28_red") ? 5 : 9;
                    int before=donor.getDamageValue();
                    draw(h,user,donor,light,1);
                    var hard=draw(h,user,donor,user==p ? 20 : 32,1);
                    var soft=draw(h,user,donor,light,1);
                    h.assertTrue(donor.getDamageValue()==before+3,"Unexpected original wear");
                    h.assertTrue(HitEffects.slots(h.getLevel(),donor,RELEASE).equals(java.util.Set.of(
                            ARROW,detail(donor,ARROW,""+light),detail(donor,ARROW,"20+"))),
                            "Draws merged or leaked between modes "+HitEffects.slots(h.getLevel(),donor,RELEASE));
                    h.assertTrue(soft.getDeltaMovement().length()<hard.getDeltaMovement().length(),"Draws had same speed");
                    if (variant.equals("n28_red")) fast=hard.getDeltaMovement().length();
                }
            }
            var backup=new CompoundTag();
            ObservedItemUse.get(h.getLevel()).hits.save(backup);
            var reloaded=ObservedItemUse.load(backup);
            var again=new CompoundTag();
            reloaded.hits.save(again);
            h.assertTrue(backup.equals(again),"Charge history did not round-trip");
            var allKey=key(src,ARROW);
            var entry=ConceptRules.entries(src).stream().filter(e->e.keyId().endsWith("/"+full)).findFirst().orElseThrow();
            h.assertTrue(entry.title().contains("20") && entry.detail().contains("初速"),"Missing charge preview");
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),take(h,src,"release_shot/item",full));
            h.assertTrue(LAYER.cut(src,allKey).isEmpty(),"Whole cut duplicated detached full draw");
            draw(h,p,bow,27,0);
            ConceptRules.write(bow).putString("mode","n28_blue");
            draw(h,p,bow,27,1);
            ConceptRules.write(bow).putString("mode","n28_red");
            draw(h,p,bow,27,0);
            // Each release has its own random spread. The cut must replay the latest sample of this draw.
            double slow=draw(h,p,bow,5,1).getDeltaMovement().length();
            var bone=new ItemStack(Items.BONE);
            give(h,held(p,bone),take(h,src,"release_shot/item",quick));
            draw(h,p,bow,5,0);
            draw(h,p,bow,20,0);
            draw(h,p,bow,9,1);
            stick=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(stick));
            use(q,stick);
            var strong=collect(h,q.position(),ARROW,1);
            use(q,bone);
            var weak=collect(h,q.position(),ARROW,1);
            h.assertTrue(strong.isCritArrow() && !weak.isCritArrow() && strong.getOwner()==q && weak.getOwner()==q
                    && Math.abs(strong.getDeltaMovement().length()-fast)<1e-5
                    && Math.abs(weak.getDeltaMovement().length()-slow)<1e-5 && fast>slow*3,"Wrong charge on new host "
                    +strong.isCritArrow()+"/"+weak.isCritArrow()+" fast="+fast+"/"+strong.getDeltaMovement().length()
                    +" slow="+slow+"/"+weak.getDeltaMovement().length());
            give(h,src,take(h,held(p,bone),"take/release_shot",""));
            draw(h,p,bow,5,1);
            draw(h,p,bow,20,0);
            give(h,src,take(h,held(p,stick),"take/release_shot",""));
            draw(h,p,bow,20,1);
            h.assertTrue(!ToolRatings.altered(bow),"Holes after restoring both charges");
            System.out.println("DRAW_SPLIT real=iceandfire:dragonbone_bow users=2 variants=2 quick/full/quick wear=3 quick="
                    +slow+" full="+fast+" crit=false/true modeSwitch=off/on/off saved=yes independent=5/9/20+ restored=both");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="use_emissions",timeoutTicks=160)
    public static void wholeAndIndividualDrawsExcludeEachOther(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var bow=dragonBow("n28_all");
            var src=held(p,bow);
            draw(h,p,bow,6,1);
            draw(h,p,bow,20,1);
            var oldKey=key(src,detail(bow,ARROW,"6"));
            var all=take(h,src,"release_shot/item",ARROW);
            h.assertTrue(LAYER.cut(src,oldKey).isEmpty(),"Stale request duplicated whole release");
            draw(h,p,bow,6,0);
            draw(h,p,bow,27,0);
            draw(h,p,bow,13,0);
            give(h,src,all);
            draw(h,p,bow,6,1);
            draw(h,p,bow,20,1);
            h.assertTrue(!ToolRatings.altered(bow) && !key(src,detail(bow,ARROW,"6")).isEmpty(),"Legacy slot failed");
            System.out.println("DRAW_WHOLE legacy=all blocked=6/13/27 stale=off restored=all");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="use_emissions",timeoutTicks=160)
    public static void separateBowSoundByCharge(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var bow=dragonBow("n28_voice");
            var src=held(p,bow);
            try (var sounds=new HitMediaWitness(p)) {
                draw(h,p,bow,5,1);
                sounds.expect(h,0,DRAW);
                draw(h,p,bow,20,1);
                sounds.expect(h,0,DRAW);
                float pitch=sounds.pitch;
                var bone=new ItemStack(Items.BONE);
                give(h,held(p,bone),take(h,src,"release_sound/item",detail(bow,DRAW,"20+")));
                draw(h,p,bow,25,1);
                sounds.expect(h,0);
                draw(h,p,bow,5,1);
                sounds.expect(h,0,DRAW);
                use(p,bone);
                sounds.expect(h,0,DRAW);
                collect(h,p.position(),ARROW,0);
                h.assertTrue(pitch==sounds.pitch,"Transferred pitch changed");
                give(h,src,take(h,held(p,bone),"take/release_sound",""));
                draw(h,p,bow,24,1);
                sounds.expect(h,0,DRAW);
                System.out.println("DRAW_VOICE arrow=present quick=audible full=silent bone=original_pitch restored=yes");
            }
            h.succeed();
        });
    }

    private static void burst(ServerPlayer p,ItemStack stack,int duration,int count) {
        try (var source=AbilitySource.enter(p,stack,stack.getUseDuration(p)-duration)) {
            UseEmissions.invoke(stack,p,true,true,()->p.serverLevel().sendParticles(ParticleTypes.CLOUD,
                    p.getX(),p.getEyeY(),p.getZ(),count,.1,.05,.1,0));
        }
    }

    @GameTest(template="arena",batch="use_emissions",timeoutTicks=160)
    public static void longDrawsOfNonBowsRemainDistinct(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var tool=new ItemStack(Items.SPYGLASS);
            ConceptRules.write(tool).putString("mode","n28_cloud");
            var src=held(p,tool);
            try (var witness=new HitMediaWitness(p)) {
                burst(p,tool,25,3);
                burst(p,tool,45,13);
                witness.expect(h,2);
                var piece=take(h,src,"release_particle/item",detail(tool,"minecraft:cloud","45"));
                burst(p,tool,45,13);
                witness.expect(h,0);
                burst(p,tool,25,3);
                witness.expect(h,1);
                var bone=new ItemStack(Items.BONE);
                give(h,held(p,bone),piece);
                use(p,bone);
                h.assertTrue(witness.particles.size()==1 && witness.particles.get(0).getCount()==13,"Wrong particle preset");
                witness.expect(h,1);
                give(h,src,take(h,held(p,bone),"take/release_particle",""));
                burst(p,tool,45,13);
                witness.expect(h,1);
                System.out.println("DRAW_CLOUD nonbow=25/45 free=true count=13 quick=kept restored=yes");
            }
            h.succeed();
        });
    }
}
