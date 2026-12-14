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
import com.abovethememe.mixin.HitBoltAccess;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.ThrownPotion;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.animal.Cow;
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
public final class HitSpawnGameTest {
    private static final String BOLT="minecraft:lightning_bolt";
    private static final ToolRatings LAYER=new ToolRatings();

    private static ItemStack tool(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:"+name)).orElseThrow());
    }
    private static Cow cow(ServerPlayer p) {
        var result=EntityType.COW.create(p.level());
        result.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
        return result;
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

    private static ItemStack sword(ServerPlayer p,String mode) {
        var s=tool("dragonbone_sword_lightning");
        ConceptRules.write(s).putString("mode",mode);
        p.setItemInHand(MAIN_HAND,s);
        p.setYRot(0);
        return s;
    }

    private static <T extends Entity> java.util.List<T> collect(GameTestHelper h,Class<T> type,Vec3 at,int count) {
        var items=h.getLevel().getEntitiesOfClass(type,new AABB(at,at).inflate(2.5),e->!e.isRemoved());
        items.forEach(Entity::discard);
        h.assertTrue(items.size()==count,type.getSimpleName()+" expected "+count+" got "+items.size()+" near "+at);
        return items;
    }

    private static java.util.Set<String> lightning(GameTestHelper h,LivingEntity actor,LivingEntity target) {
        var bolt=collect(h,LightningBolt.class,target.position(),1).get(0);
        h.assertTrue(bolt.position().distanceToSqr(target.position())<1e-6,"Old strike position");
        h.assertTrue(!((HitBoltAccess)bolt).above$visualOnly() && bolt.getDamage()>0,"Cosmetic bolt");
        var tags=new java.util.HashSet<>(bolt.getTags());
        boolean ignoresActor=tags.remove(actor.getStringUUID());
        h.assertTrue(ignoresActor==(actor!=target) && !tags.isEmpty(),"Wrong immunity or loot tags "+tags);
        return tags;
    }

    private static ItemStack move(GameTestHelper h,Focus source) {
        return take(h,source,"take/hit_spawn","");
    }

    @GameTest(template="arena",batch="hit_spawn",timeoutTicks=140)
    public static void oneRealLightningThroughFiveCarriers(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=sword(p,"lightning_five");
            var src=held(p,s);
            var v=cow(p);
            p.attack(v);
            var tags=lightning(h,p,v);
            var paper=take(h,src,"hit_spawn/item",BOLT);
            var ordinary=cow(p);
            p.attack(ordinary);
            h.assertTrue(ordinary.getHealth()<ordinary.getMaxHealth(),"Lost physical attack");
            collect(h,LightningBolt.class,ordinary.position(),0);
            var friend=ConceptRules.entity(p,q);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            give(h,friend,paper);
            var newTarget=cow(q);
            q.attack(newTarget);
            h.assertTrue(lightning(h,q,newTarget).equals(tags),"Old caster or lost tag");
            var zombie=EntityType.ZOMBIE.create(h.getLevel());
            zombie.moveTo(p.getX(),p.getY(),p.getZ()+3,0,0);
            var mob=ConceptRules.entity(p,zombie);
            give(h,mob,move(h,friend));
            var struck=cow(p);
            struck.hurt(zombie.damageSources().mobAttack(zombie),2);
            h.assertTrue(lightning(h,zombie,struck).equals(tags),"Mob tags");
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),move(h,mob));
            stick=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(stick));
            p.setItemInHand(MAIN_HAND,stick);
            var near=cow(p);
            p.attack(near);
            lightning(h,p,near);
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
            var floor=ConceptRules.block(p,pos.below());
            give(h,floor,move(h,held(p,stick)));
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var ground=cow(p);
            p.attack(ground);
            lightning(h,p,ground);
            var apple=new ItemStack(Items.APPLE);
            give(h,held(p,apple),move(h,floor));
            p.attack(cow(p));
            collect(h,LightningBolt.class,p.position(),0);
            finish(q,apple);
            h.assertTrue(apple.isEmpty() && lightning(h,q,q).equals(tags),"Eating or lightning owner");
            System.out.println("SPAWN_FIVE real=dragonbone_sword_lightning cut=physical player>mob>stick>brick>apple tags=rebound");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_spawn",timeoutTicks=140)
    public static void recutFromBothPaperAndHost(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var s=sword(p,"lightning_parent");
            var src=held(p,s);
            var v=cow(p);
            s.hurtEnemy(v,p);
            lightning(h,p,v);
            var parent=take(h,src,"on_hit/item","");
            var child=take(h,held(p,parent),"hit_spawn/hit",BOLT);
            var self=ConceptRules.self(p);
            give(h,self,parent);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            MiningGrants.hit(p,v);
            collect(h,LightningBolt.class,v.position(),0);
            give(h,self,child);
            MiningGrants.hit(p,v);
            lightning(h,p,v);
            var out=take(h,self,"hit_spawn/hit",BOLT);
            give(h,src,take(h,self,"take/on_hit",""));
            p.setItemInHand(MAIN_HAND,s);
            s.hurtEnemy(v,p);
            collect(h,LightningBolt.class,v.position(),0);
            give(h,src,out);
            s.hurtEnemy(v,p);
            lightning(h,p,v);
            h.assertTrue(!ToolRatings.altered(s) && MiningGrants.on(s)==null,"Left a duplicate strike");
            System.out.println("SPAWN_PARENT paper=missing host=returned recut=missing original=one");
            h.succeed();
        });
    }

    private static LightningBolt bolt(ServerPlayer owner,Cow target,boolean visual) {
        var e=EntityType.LIGHTNING_BOLT.create(owner.level());
        e.setCause(owner);
        e.moveTo(target.position());
        e.setDamage(7);
        e.setVisualOnly(visual);
        return e;
    }

    @GameTest(template="arena",batch="hit_spawn",timeoutTicks=140)
    public static void multipleFamiliesAndOtherOwners(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var v=cow(p);
            var s=sword(p,"lightning_roles");
            var level=h.getLevel();
            HitEffects.call(s,p,v,true,()->{
                level.addFreshEntity(bolt(p,v,true));
                for (int i=0;i<2;i++) level.addFreshEntity(new EvokerFangs(level,v.getX(),v.getY(),v.getZ()+i,0,i+4,p));
                level.addFreshEntity(bolt(q,v,false));
                return true;
            });
            collect(h,LightningBolt.class,v.position(),2);
            collect(h,EvokerFangs.class,v.position(),2);
            var src=held(p,s);
            var strike=take(h,src,"hit_spawn/item",BOLT);
            HitEffects.call(s,p,v,true,()->{
                level.addFreshEntity(bolt(p,v,true));
                level.addFreshEntity(bolt(q,v,false));
                level.addFreshEntity(new EvokerFangs(level,v.getX(),v.getY(),v.getZ(),0,4,p));
                level.addFreshEntity(new EvokerFangs(level,v.getX(),v.getY(),v.getZ()+1,0,5,p));
                return true;
            });
            h.assertTrue(collect(h,LightningBolt.class,v.position(),1).get(0).getCause()==q,"Silenced unrelated bolt");
            collect(h,EvokerFangs.class,v.position(),2);
            var fangs=take(h,src,"hit_spawn/item","minecraft:evoker_fangs");
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var friend=ConceptRules.entity(p,q);
            give(h,friend,strike);
            var target=cow(q);
            MiningGrants.hit(q,target);
            var e=collect(h,LightningBolt.class,target.position(),1).get(0);
            h.assertTrue(e.getCause()==q && ((HitBoltAccess)e).above$visualOnly() && e.getDamage()==7,"Visual bolt changed");
            collect(h,EvokerFangs.class,target.position(),0);
            give(h,src,move(h,friend));
            give(h,friend,fangs);
            q.setYRot(-90);
            MiningGrants.hit(q,target);
            var pair=collect(h,EvokerFangs.class,target.position(),2);
            for (var f:pair) {
                int delay=f.saveWithoutId(new CompoundTag()).getInt("Warmup");
                h.assertTrue(f.getOwner()==q && f.position().distanceToSqr(target.position().add(delay-4,0,0))<1e-6,
                        "Fang formation or ownership");
            }
            collect(h,LightningBolt.class,target.position(),0);
            var wheat=new ItemStack(Items.WHEAT);
            give(h,held(p,wheat),move(h,friend));
            var animal=feed(h,p,wheat);
            var teeth=level.getEntitiesOfClass(EvokerFangs.class,animal.getBoundingBox().inflate(2));
            h.assertTrue(teeth.size()==2,"Missing fang meal");
            try {
                var health=animal.getHealth();
                for (int i=0;i<13;i++) for (var tooth:teeth) tooth.tick();
                h.assertTrue(animal.getHealth()<health,"Fangs spared their eater");
            } finally {
                teeth.forEach(Entity::discard);
                animal.discard();
            }
            System.out.println("SPAWN_SCOPE neighbor=intact visual=true damage=7 fangs=2 rotated=east eater=bitten");
            h.succeed();
        });
    }

    private static Arrow arrow(ServerPlayer owner) {
        var arrow=EntityType.ARROW.create(owner.level());
        arrow.setOwner(owner);
        arrow.setPos(owner.getEyePosition());
        arrow.setBaseDamage(7.5);
        arrow.setDeltaMovement(0,.16,1.3);
        return arrow;
    }

    @GameTest(template="arena",batch="hit_spawn",timeoutTicks=140)
    public static void projectilesFollowANewWielder(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(1));
            var s=sword(p,"lightning_shots");
            var v=cow(p);
            var src=held(p,s);
            HitEffects.call(s,p,v,true,()->h.getLevel().addFreshEntity(arrow(p)));
            collect(h,Arrow.class,p.getEyePosition(),1);
            var paper=take(h,src,"hit_spawn/item","minecraft:arrow");
            HitEffects.call(s,p,v,true,()->{
                h.getLevel().addFreshEntity(arrow(p));
                h.getLevel().addFreshEntity(arrow(q));
                return true;
            });
            h.assertTrue(collect(h,Arrow.class,p.getEyePosition(),1).get(0).getOwner()==q,"Wrong arrow");
            q.setYRot(-90);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            give(h,ConceptRules.entity(p,q),paper);
            MiningGrants.hit(q,cow(q));
            var arrow=collect(h,Arrow.class,q.getEyePosition(),1).get(0);
            h.assertTrue(arrow.getOwner()==q && KnifeCombatMemory.isReplay(arrow)
                    && arrow.getBaseDamage()==7.5 && arrow.position().distanceToSqr(q.getEyePosition())<1e-6
                    && arrow.getDeltaMovement().distanceToSqr(new Vec3(1.3,.16,0))<1e-6,"Projectile direction or settings");
            System.out.println("SPAWN_SHOT owner=new neighbor=intact base=7.5 velocity=1.3,0.16,0 replay=true");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_spawn",timeoutTicks=140)
    public static void lingeringDoseAndAreaCloudStaySeparate(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(1));
            var s=sword(p,"lightning_cloud");
            var v=cow(p);
            var src=held(p,s);
            var level=h.getLevel();
            HitEffects.call(s,p,v,true,()->{
                var potion=EntityType.POTION.create(level);
                potion.setOwner(p);
                potion.setItem(PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION),Potions.POISON));
                potion.setPos(p.getEyePosition());
                potion.setDeltaMovement(0,.2,.4);
                level.addFreshEntity(potion);
                var cloud=EntityType.AREA_EFFECT_CLOUD.create(level);
                cloud.setOwner(p);
                cloud.setPos(v.position());
                cloud.setRadius(2.75f);
                cloud.setDuration(123);
                cloud.setWaitTime(0);
                cloud.addEffect(new MobEffectInstance(MobEffects.POISON,90,1));
                return level.addFreshEntity(cloud);
            });
            collect(h,AreaEffectCloud.class,v.position(),1);
            collect(h,ThrownPotion.class,p.getEyePosition(),1);
            var dose=take(h,src,"hit_spawn/item","minecraft:potion");
            var mist=take(h,src,"hit_spawn/item","minecraft:area_effect_cloud");
            var friend=ConceptRules.entity(p,q);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            give(h,friend,dose);
            var target=cow(q);
            MiningGrants.hit(q,target);
            var potion=collect(h,ThrownPotion.class,q.getEyePosition(),1).get(0);
            h.assertTrue(potion.getOwner()==q && potion.getItem().is(Items.LINGERING_POTION)
                    && PotionUtils.getPotion(potion.getItem())==Potions.POISON.value(),"Dose lost");
            collect(h,AreaEffectCloud.class,target.position(),0);
            give(h,src,move(h,friend));
            give(h,friend,mist);
            MiningGrants.hit(q,target);
            var cloud=collect(h,AreaEffectCloud.class,target.position(),1).get(0);
            var recipe=VanillaAndForgeCloud.capture(cloud,BuiltInRegistries.ENTITY_TYPE.getKey(cloud.getType()));
            h.assertTrue(cloud.getOwner()==q && cloud.position().distanceToSqr(target.position())<1e-6
                    && cloud.getRadius()==2.75f && cloud.getDuration()==123 && VanillaAndForgeCloud.isReplay(cloud)
                    && recipe!=null && recipe.toString().contains("minecraft:poison"),"Cloud properties "+recipe);
            collect(h,ThrownPotion.class,q.getEyePosition(),0);
            var wheat=new ItemStack(Items.WHEAT);
            give(h,held(p,wheat),move(h,friend));
            var animal=feed(h,p,wheat);
            var live=level.getEntitiesOfClass(AreaEffectCloud.class,animal.getBoundingBox().inflate(2));
            h.assertTrue(live.size()==1,"Missing cloud meal");
            var meal=live.get(0);
            try {
                for (int i=0;i<5;i++) meal.tick();
                h.assertTrue(animal.hasEffect(MobEffects.POISON),"Cloud spared its eater");
            } finally {
                meal.discard();
                animal.discard();
            }
            System.out.println("SPAWN_CLOUD lingering=poison owner=new cloud=poison radius=2.75 duration=123 eater=poisoned");
            h.succeed();
        });
    }

    private static Cow feed(GameTestHelper h,ServerPlayer p,ItemStack wheat) {
        var animal=cow(p);
        animal.setNoAi(true);
        h.assertTrue(h.getLevel().addFreshEntity(animal),"Animal not admitted");
        p.setItemInHand(MAIN_HAND,wheat);
        h.assertTrue(animal.interact(p,MAIN_HAND).consumesAction() && wheat.isEmpty(),"Feed failed");
        return animal;
    }

    @GameTest(template="arena",batch="hit_spawn",timeoutTicks=140)
    public static void lightningActuallyStrikesTheEater(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var s=sword(p,"lightning_meal");
            var target=cow(p);
            s.hurtEnemy(target,p);
            var tags=lightning(h,p,target);
            var wheat=new ItemStack(Items.WHEAT);
            give(h,held(p,wheat),take(h,held(p,s),"hit_spawn/item",BOLT));
            var animal=feed(h,p,wheat);
            var bolts=h.getLevel().getEntitiesOfClass(LightningBolt.class,animal.getBoundingBox().inflate(2));
            h.assertTrue(bolts.size()==1 && bolts.get(0).getTags().equals(tags),"Eater excluded from lightning");
            var live=bolts.get(0);
            try {
                float start=animal.getHealth();
                live.tick();
                h.assertTrue(animal.getHealth()<start,"Eater suffered no lightning damage");
                System.out.println("SPAWN_FEED real=dragonbone_sword_lightning eater=cow health="+start+"->"+animal.getHealth());
            } finally {
                live.discard();
                animal.discard();
            }
            h.succeed();
        });
    }
}
