package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class MealPartsGameTestCases {
    private static final ToolRatings RULE=new ToolRatings();
    private static final String BOLT="minecraft:lightning_bolt";

    private static ItemStack meat(String type) {
        var id=ResourceLocation.tryParse("iceandfire:"+type+"_dragon_flesh");
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
    }

    private static ItemStack take(GameTestHelper h,Focus f,String path,String suffix) {
        var entries=ConceptRules.entries(f);
        var keys=entries.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+path+"/")
                && r.keyId().endsWith(suffix)).map(r->r.keyId().substring(ToolRatings.PREFIX.length())).toList();
        h.assertTrue(keys.size()==1,"Expected "+path+" "+suffix+" once. Entries "+entries.stream().map(r->r.keyId()).toList());
        var sheet=RULE.cut(f,keys.get(0));
        h.assertTrue(!sheet.isEmpty() && RULE.cut(f,keys.get(0)).isEmpty(),"Invalid repeat cut "+keys);
        return sheet;
    }

    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Failed to attach "+ConceptRules.key(paper));
    }

    private static void bolt(GameTestHelper h,LivingEntity target,int count) {
        var point=target.position();
        var list=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class,new AABB(point,point).inflate(3),e->!e.isRemoved());
        h.assertTrue(list.size()==count,"Expected "+count+" lightning, got "+list);
        for (var e:list) {
            h.assertTrue(e.distanceToSqr(point)<1e-6,"Lightning kept old target");
            e.discard();
        }
    }

    public static void actualDragonMealMovesThroughFiveHosts(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            finish(p,meat("lightning"));
            bolt(h,p,1);
            var donor=meat("lightning");
            var paper=take(h,held(p,donor),"finish_spawn/item",BOLT);
            finish(p,donor);
            h.assertTrue(donor.isEmpty() && p.getFoodData().getFoodLevel()>8,"Lost native meal");
            bolt(h,p,0);
            var stick=new ItemStack(Items.STICK);
            var tool=held(p,stick);
            give(h,tool,paper);
            q.setItemInHand(MAIN_HAND,stick);
            stick.use(level,q,MAIN_HAND);
            bolt(h,q,1);
            var friend=ConceptRules.entity(p,q);
            give(h,friend,take(h,tool,"take/finish_spawn",""));
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(q).stream()
                    .filter(UseGrants::skill).findFirst().orElseThrow();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,q,skill),"No active skill");
            bolt(h,q,1);
            var hen=EntityType.CHICKEN.create(level);
            hen.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
            var bird=ConceptRules.entity(p,hen);
            give(h,bird,take(h,friend,"take/finish_spawn",""));
            h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,q,skill),"Stale selector");
            ActionRoutes.natural(hen,true);
            bolt(h,hen,0);
            ActionRoutes.natural(hen,false);
            bolt(h,hen,1);
            level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
            var wall=ConceptRules.block(p,pos);
            give(h,wall,take(h,bird,"take/finish_spawn",""));
            ActionSites.stepped(level,pos,q);
            ActionSites.stepped(level,pos,q);
            bolt(h,q,1);
            ActionSites.stepped(level,pos,p);
            bolt(h,p,1);
            var last=take(h,wall,"take/finish_spawn","");
            var stack=new ItemStack(Items.APPLE,5);
            var slot=new Slot(p.getInventory(),8,0,0);
            slot.set(stack);
            h.assertTrue(ConceptRules.attach(last,slot,ClickAction.SECONDARY,p) && last.isEmpty()
                    && stack.getCount()==4 && MiningGrants.on(stack)==null,"Failed to isolate one apple");
            var apple=p.getInventory().items.stream().filter(s->s.is(Items.APPLE) && MiningGrants.on(s)!=null)
                    .findFirst().orElseThrow();
            p.getInventory().removeItem(apple);
            q.setItemInHand(MAIN_HAND,apple);
            q.getFoodData().setFoodLevel(8);
            apple.use(level,q,MAIN_HAND);
            q.stopUsingItem();
            h.assertTrue(apple.getCount()==1,"Aborted bite consumed apple");
            bolt(h,q,0);
            finish(q,apple);
            bolt(h,q,1);
            h.assertTrue(apple.isEmpty() && HitEffects.slots(level,new ItemStack(Items.APPLE),
                    ToolRatings.Part.FINISH_SPAWN).isEmpty(),"Grafted meal learned its own lightning");
            System.out.println("MEAL_BOLT actual=1/0 nutrition=kept stick=1 player=1 chicken=1 step=once_per_visitor split=4+1 apple=abort0/finish1 relearn=0");
            h.succeed();
        });
    }

    public static void fireMovesInsideTheWholeServing(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            finish(p,meat("fire"));
            h.assertTrue(p.getRemainingFireTicks()==100,"Wrong fire baseline "+p.getRemainingFireTicks());
            p.clearFire();
            var donor=meat("fire");
            var fire=take(h,held(p,donor),"finish_fire/item","");
            finish(p,donor.copy());
            h.assertTrue(!p.isOnFire() && p.getFoodData().getFoodLevel()>8,"Lost nutrition or failed suppression");
            var whole=NativeMeal.sever(donor,NativeMeal.KEY+"iceandfire:fire_dragon_flesh");
            h.assertTrue(!whole.isEmpty() && !ToolRatings.altered(donor) && ToolRatings.mealAltered(NativeMeal.proxy(ConceptRules.data(whole)))
                    && ConceptRules.entries(held(p,donor)).stream().noneMatch(r->r.keyId().startsWith(ToolRatings.PREFIX+"finish_")),
                    "Whole serving duplicated its child");
            give(h,held(p,whole),fire);
            var again=take(h,held(p,whole),"finish_fire/meal/paper","");
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,whole) && ToolRatings.mealAltered(NativeMeal.preview(stick)),
                    "Parent graft lost hole");
            give(h,held(p,stick),again);
            h.assertTrue(!ToolRatings.mealAltered(NativeMeal.preview(stick)),"Parent graft lost return");
            var split=take(h,held(p,stick),"finish_fire/meal/graft","");
            var bone=new ItemStack(Items.BONE);
            give(h,held(p,bone),split);
            q.setItemInHand(MAIN_HAND,bone);
            bone.use(q.level(),q,MAIN_HAND);
            h.assertTrue(q.getRemainingFireTicks()==100 && !p.isOnFire(),"Wrong fire recipient");
            q.clearFire();
            give(h,held(p,stick),take(h,held(p,bone),"take/finish_fire",""));
            bone.use(q.level(),q,MAIN_HAND);
            h.assertTrue(!q.isOnFire(),"Former host still burns");
            finish(q,stick);
            h.assertTrue(q.getRemainingFireTicks()==100 && !NativeMeal.has(stick) && !stick.isEmpty(),"Serving not restored");
            System.out.println("MEAL_FIRE 100ticks donor=1/0 whole=recut mounted=recut bone=1/0 returned=1 consumed=once");
            h.succeed();
        });
    }

    public static void slowVisitorAndPreserveDataDoses(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            finish(p,meat("ice"));
            var base=p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(base!=null && base.getDuration()==100 && base.getAmplifier()==2,"Wrong ice baseline");
            p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            var donor=meat("ice");
            var paper=take(h,held(p,donor),"finish_status/item","minecraft:slowness");
            finish(p,donor.copy());
            h.assertTrue(!p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"Ice effect was not removed");
            level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
            var site=ConceptRules.block(p,pos);
            give(h,site,paper);
            ActionSites.stepped(level,pos,q);
            var got=q.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(got!=null && got.getDuration()==100 && got.getAmplifier()==2 && !p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "Incorrect applied effect");
            q.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            ActionSites.stepped(level,pos,q);
            h.assertTrue(!q.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"Repeated contact");
            give(h,held(p,donor),take(h,site,"take/finish_status",""));
            finish(q,donor);
            h.assertTrue(q.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"Unrestored effect");
            finish(p,new ItemStack(Items.GOLDEN_APPLE));
            h.assertTrue(p.hasEffect(MobEffects.REGENERATION)
                    && HitEffects.slots(level,new ItemStack(Items.GOLDEN_APPLE),ToolRatings.Part.FINISH_STATUS).isEmpty(),
                    "A declared food dose received a second cut");
            System.out.println("MEAL_ICE slowness=IIIx100 donor=1/0/1 contact=1/0 golden_apple=original_only");
            h.succeed();
        });
    }
    private static void sampleMedia(ServerPlayer p,ItemStack stack) {
        p.setItemInHand(MAIN_HAND,stack);
        var level=p.serverLevel();
        try (var context=AbilitySource.enter(p,stack,0);
             var sample=ObservedItemUse.begin(stack,p,ObservedItemUse.Trigger.FINISH,MAIN_HAND,0,null,null)) {
            HitEffects.finish(stack,p,()->{
                level.playSound(null,p.getX(),p.getY(),p.getZ(),SoundEvents.ZOMBIE_INFECT,SoundSource.PLAYERS,1,.7f);
                level.sendParticles(ParticleTypes.CLOUD,p.getX(),p.getY(),p.getZ(),11,0,0,0,0);
                return stack;
            });
        }
    }

    public static void controlledMealEffectsAreIndependent(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var bread=new ItemStack(Items.BREAD);
            ConceptRules.write(bread).putString("mode","media_test");
            var from=held(p,bread);
            String sound="minecraft:entity.zombie.infect";
            try (var witness=new HitMediaGameTest.HitMediaWitness(p)) {
                sampleMedia(p,bread);
                witness.expect(h,1,sound);
                var voice=take(h,from,"finish_sound/item",sound);
                sampleMedia(p,bread);
                witness.expect(h,1);
                var cloud=take(h,from,"finish_particle/item","minecraft:cloud");
                sampleMedia(p,bread);
                witness.expect(h,0);
                var stick=new ItemStack(Items.STICK);
                var to=held(p,stick);
                give(h,to,voice);
                give(h,to,cloud);
                p.setItemInHand(MAIN_HAND,stick);
                stick.use(p.level(),p,MAIN_HAND);
                witness.expect(h,1,sound);
                give(h,from,take(h,to,"take/finish_sound",""));
                give(h,from,take(h,to,"take/finish_particle",""));
                sampleMedia(p,bread);
                witness.expect(h,1,sound);
            }
            System.out.println("MEAL_MEDIA controlled=both/particles/neither stick=both returned=both");
            h.succeed();
        });
    }
}
