package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class OrdinaryShotGameTest {
    private static final String SAND="alexsmobs:sand_shot";
    private static final ToolRatings RULE=new ToolRatings();

    private static Entity collect(GameTestHelper h,ServerPlayer owner,int count,boolean borrowed) {
        var shot=find(h,owner,count,borrowed);
        if (shot!=null) shot.discard();
        return shot;
    }

    private static Entity find(GameTestHelper h,LivingEntity owner,int count,boolean borrowed) {
        var list=h.getLevel().getEntities((Entity)null,new AABB(owner.position(),owner.position()).inflate(4),
                e->!e.isRemoved() && SAND.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()));
        h.assertTrue(list.size()==count,"Wrong number of sand shots "+list);
        if (list.isEmpty()) return null;
        var e=list.get(0);
        h.assertTrue(!(e instanceof Projectile) && ShotOwner.plain(e) && ShotOwner.belongs(e,owner.getUUID())
                && KnifeCombatMemory.isReplay(e)==borrowed,"Wrong non-projectile ownership");
        try {
            var field=e.getClass().getDeclaredField("ownerNetworkId");
            field.setAccessible(true);
            h.assertTrue(field.getInt(e)==owner.getId(),"Wrong visual shooter");
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        return e;
    }

    private static ItemStack detach(GameTestHelper h,ServerPlayer user,ItemStack stack,boolean granted) {
        var f=held(user,stack);
        String prefix=ToolRatings.PREFIX+(granted ? "take/use_shot/" : "use_shot/item/");
        var rows=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith(prefix)
                && !r.severed() && (granted || r.keyId().endsWith(SAND))).toList();
        h.assertTrue(rows.size()==1,"Wrong number of extraction entries "+rows);
        String key=rows.get(0).keyId().substring(ToolRatings.PREFIX.length());
        var sheet=RULE.cut(f,key);
        h.assertTrue(!sheet.isEmpty() && RULE.cut(f,key).isEmpty(),"Duplicated extraction");
        return sheet;
    }

    private static void use(ServerPlayer user,ItemStack stack) {
        user.setItemInHand(MAIN_HAND,stack);
        user.getCooldowns().removeCooldown(stack.getItem());
        stack.use(user.level(),user,MAIN_HAND);
    }

    private static void check(GameTestHelper h,LivingEntity cow,LivingEntity owner,Entity shot,boolean damage,boolean blind) {
        var source=cow.getLastDamageSource();
        var dose=cow.getEffect(MobEffects.BLINDNESS);
        h.assertTrue(cow.getMaxHealth()-cow.getHealth()==(damage ? 2.5f : 0)
                && (!damage || source!=null && source.is(DamageTypes.MOB_PROJECTILE) && source.getEntity()==owner
                && (shot==null || source.getDirectEntity()==shot)),
                "Sand damage="+damage+" owner="+owner+" source="+source+" hp="+cow.getHealth());
        h.assertTrue(blind ? dose!=null && dose.getDuration()==100 && dose.getAmplifier()==0
                && dose.isAmbient() && !dose.isVisible() : dose==null,"Expected sand blindness="+blind+", got "+dose);
    }

    private static LivingEntity target(GameTestHelper h,Vec3 center) {
        var cow=EntityType.COW.create(h.getLevel());
        cow.moveTo(center.x,center.y-cow.getBbHeight()/2,center.z,180,0);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"No sand target");
        return cow;
    }

    private static void collide(GameTestHelper h,LivingEntity owner,boolean borrowed,boolean damage,boolean blind) {
        var shot=find(h,owner,1,borrowed);
        // Follow the mod's random spread without changing the flight, owner or collision callback.
        var cow=target(h,shot.position().add(shot.getDeltaMovement().normalize().scale(1.6)));
        try {
            for (int i=0;i<4 && !shot.isRemoved() && cow.getLastDamageSource()==null && !cow.hasEffect(MobEffects.BLINDNESS);i++)
                h.getLevel().tickNonPassenger(shot);
            check(h,cow,owner,shot,damage,blind);
        } finally {
            cow.discard();
            shot.discard();
        }
    }

    private static void shoot(GameTestHelper h,ServerPlayer p,ItemStack item,boolean damage,boolean blind) {
        boolean borrowed=item.is(Items.STICK);
        int ammo=p.getInventory().countItem(Items.SAND),wear=item.getDamageValue();
        use(p,item);
        collide(h,p,borrowed,damage,blind);
        int cost=borrowed ? 0 : 1;
        h.assertTrue(item.getDamageValue()==wear+cost && p.getInventory().countItem(Items.SAND)==ammo-cost,
                "Wrong price for a sand shot");
    }

    private static ItemStack cutImpact(GameTestHelper h,ServerPlayer p,ItemStack pocket,boolean damage) {
        String type=damage ? "mob_projectile" : "blindness";
        return take(h,held(p,pocket),damage ? "shot_damage/item" : "shot_status/item",
                "target/minecraft:"+type+FlightImpact.suffix(pocket,ToolRatings.Part.USE_SHOT,SAND));
    }

    private static void split(GameTestHelper h,ServerPlayer p,ServerPlayer q,ItemStack pocket,boolean damage) {
        var paper=cutImpact(h,p,pocket,damage);
        shoot(h,p,pocket,!damage,damage);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(paper));
        stick=reload(stick);
        var cow=target(h,q.getEyePosition().add(0,0,2));
        try {
            use(q,stick);
            collect(h,q,0,false);
            check(h,cow,q,null,damage,!damage);
        } finally { cow.discard(); }
        give(h,held(p,pocket),take(h,held(p,stick),damage ? "take/shot_damage" : "take/shot_status",""));
        h.assertTrue(!ToolRatings.altered(pocket),"Sand impact did not return");
        shoot(h,p,pocket,true,true);
    }

    private static void linked(GameTestHelper h,ServerPlayer p,ServerPlayer q,ItemStack pocket) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),detach(h,p,pocket,false));
        stick=reload(stick);
        shoot(h,q,stick,true,true);
        var damage=cutImpact(h,p,pocket,true);
        shoot(h,q,stick,false,true);
        give(h,held(p,pocket),damage);
        shoot(h,q,stick,true,true);
        var hen=h.spawnWithNoFreeWill(EntityType.CHICKEN,5,4,7);
        hen.setYRot(0);
        hen.setXRot(0);
        try {
            var bird=ConceptRules.entity(p,hen);
            give(h,bird,detach(h,q,stick,true));
            ActionRoutes.natural(hen,false);
            // Alex's Mobs adds blindness only if the actual shooter is a player.
            collide(h,hen,true,true,false);
            give(h,held(p,pocket),take(h,bird,"take/use_shot",""));
        } finally { hen.discard(); }
        h.assertTrue(!ToolRatings.altered(pocket),"Sand launcher did not return");
        shoot(h,p,pocket,true,true);
    }

    private static void impacts(GameTestHelper h,boolean link) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(3));
        var pocket=tool("alexsmobs:pocket_sand");
        ConceptRules.write(pocket).putString("mode",link ? "impact_link" : "impact_split");
        p.getInventory().setItem(5,new ItemStack(Items.SAND,5));
        // EntitySandShot resolves the shooter through ServerLevel.getEntity(UUID) on impact.
        level.addNewPlayer(p);
        level.addNewPlayer(q);
        try {
            shoot(h,p,pocket,true,true);
            if (link) linked(h,p,q,pocket);
            else {
                split(h,p,q,pocket,true);
                split(h,p,q,pocket,false);
            }
        } finally {
            level.removePlayerImmediately(q,Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
        }
        System.out.println(link
                ? "PLAIN_IMPACT_LINK alexsmobs:sand_shot stick=2.5/0/2.5 blind=1/1/1 chicken=2.5/no_blind returned=both"
                : "PLAIN_IMPACT_SPLIT alexsmobs:sand_shot damage=mob_projectile/2.5 blindness=100/ambient/hidden independent=1 new_owner=1 restored=both");
        h.succeed();
    }

    @GameTest(template="arena",batch="ordinary_shot",timeoutTicks=160)
    public static void separateSandDamageAndBlindness(GameTestHelper h) {
        ready(h,()->impacts(h,false));
    }

    @GameTest(template="arena",batch="ordinary_shot",timeoutTicks=160)
    public static void followSandDamageAfterLaunchTransfer(GameTestHelper h) {
        ready(h,()->impacts(h,true));
    }

    // A cast may keep a typed owner in synced entity data, or use several
    // delayed entities to form one attack. Exercise the native mod items.
    private static java.util.List<String> volley(GameTestHelper h,ServerPlayer actor,
            ItemStack stack,String type,int hold,int count) {
        var level=h.getLevel();
        var around=actor.getBoundingBox().inflate(24);
        var before=new java.util.HashSet<java.util.UUID>();
        for (var e:level.getEntities((Entity)null,around)) before.add(e.getUUID());
        actor.setOnGround(true);
        use(actor,stack);
        if (hold>0) {
            h.assertTrue(actor.isUsingItem(),"Could not charge "+stack);
            stack.releaseUsing(level,actor,stack.getUseDuration()-hold);
            actor.stopUsingItem();
        }
        var times=new java.util.ArrayList<String>();
        for (var e:level.getEntities((Entity)null,around)) {
            if (before.contains(e.getUUID())) continue;
            if (!type.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString())) continue;
            h.assertTrue(ShotOwner.castBy(e,actor),"Wrong caster for "+type);
            var tag=e.saveWithoutId(new CompoundTag());
            times.add(tag.getInt("Warmup")+"/"+tag.getInt("Delay")+"/"+tag.getInt("WaitTime"));
            e.discard();
        }
        h.assertTrue(times.size()==count,"Wrong "+type+" count: "+times);
        times.sort(String::compareTo);
        return times;
    }

    private static void transfer(GameTestHelper h,String id,String shot,int hold,int count) {
        if (ItemPowerActivation.resolve(id)==null) return;
        var start=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,start);
        var q=player(h,start.east(2));
        for (var at:java.util.List.of(start,start.east(2))) {
            // The Incinerator places strikes every 2.25 blocks, up to 22.5 blocks away.
            for (int i=0;i<=23;i++) h.getLevel().setBlockAndUpdate(at.south(i).below(),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        }
        var original=tool(id);
        var timing=volley(h,p,original,shot,hold,count);
        if (count>1) h.assertTrue(new java.util.HashSet<>(timing).size()>1,"No native delays recorded");
        var action=hold>0 ? "release_shot" : "use_shot";
        var paper=take(h,held(p,original),action+"/item",shot);
        volley(h,p,original,shot,hold,0);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),paper);
        stick=reload(stick);
        h.assertTrue(timing.equals(volley(h,q,stick,shot,0,count)),"Borrowed timing changed");
        give(h,held(p,original),take(h,held(q,stick),"take/"+action,""));
        volley(h,q,stick,shot,0,0);
        h.assertTrue(timing.equals(volley(h,p,original,shot,hold,count)),"Return changed the original");
    }

    @GameTest(template="arena",batch="ordinary_shot",timeoutTicks=160)
    public static void syncedOwnersAndDelayedSpells(GameTestHelper h) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        var end=start.south(23);
        com.abovethememe.gametest.CarrierArena.whenTracked(h,()->{
            transfer(h,"alexsmobs:squid_grapple","alexsmobs:squid_grapple",70,1);
            transfer(h,"cataclysm:void_core","cataclysm:void_rune",0,10);
            transfer(h,"cataclysm:the_incinerator","cataclysm:flame_strike",70,10);
            h.succeed();
        },start,start.east(2),end,end.east(2));
    }

    @GameTest(template="arena",batch="ordinary_shot",timeoutTicks=160)
    public static void pocketSandMovesWithoutThePocket(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var id=ResourceLocation.tryParse("alexsmobs:pocket_sand");
            var tool=new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
            p.getInventory().setItem(5,new ItemStack(Items.SAND,3));
            use(p,tool);
            var original=collect(h,p,1,false);
            var velocity=original.getDeltaMovement();
            h.assertTrue(velocity.lengthSqr()>.01 && p.getInventory().countItem(Items.SAND)==2,"No native sand paid");
            var row=ItemMechanicInspector.collectItemEntries(tool).stream().filter(r->r.keyId().equals("item_power:"+id)).toList();
            h.assertTrue(row.size()==1 && row.get(0).detail().contains("声明字段与实测相符"),"Declaration duplicated native entry");
            var sheet=detach(h,p,tool,false);
            use(p,tool);
            collect(h,p,0,false);
            h.assertTrue(p.getInventory().countItem(Items.SAND)==1 && tool.getDamageValue()==2
                    && p.getCooldowns().isOnCooldown(tool.getItem()),"Native cost or cooldown was moved with the sand");
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptRules.apply(held(p,stick),sheet) && sheet.isEmpty(),"Cannot mount");
            stick=ItemStack.of(stick.save(new CompoundTag()));
            q.setYRot(-90);
            q.setXRot(-30);
            use(q,stick);
            var transferred=collect(h,q,1,true);
            h.assertTrue(!ShotOwner.belongs(transferred,p.getUUID()) && q.getInventory().countItem(Items.SAND)==0
                    && transferred.getDeltaMovement().distanceToSqr(velocity.xRot((float)Math.toRadians(30))
                    .yRot((float)Math.toRadians(90)))<1e-6,"Original owner, ammunition or trajectory leaked");
            h.assertTrue(HitEffects.slots(h.getLevel(),stick,ToolRatings.Part.USE_SHOT).isEmpty(),"Relearned a copy");
            var back=detach(h,q,stick,true);
            h.assertTrue(ConceptRules.apply(held(p,tool),back) && !ToolRatings.altered(tool),"Cannot return");
            use(q,stick);
            collect(h,q,0,false);
            use(p,tool);
            collect(h,p,1,false);
            h.assertTrue(p.getInventory().countItem(Items.SAND)==0 && tool.getDamageValue()==3,"Wrong cost on return");
            System.out.println("LOOSE_SAND plain=alexsmobs:sand_shot donor=1/0/1 stick=1/0 owner=UUID+network aim=yaw+pitch wear=3 ammo=3/2/1/0");
            h.succeed();
        });
    }
}
