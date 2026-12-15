package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SandstormImpactGameTest {
    private static final String STORM="cataclysm:sandstorm",CURSE="cataclysm:curse_of_desert";

    private static List<Entity> use(ServerPlayer owner,ItemStack item) {
        owner.setItemInHand(MAIN_HAND,item);
        owner.getCooldowns().removeCooldown(item.getItem());
        item.use(owner.level(),owner,MAIN_HAND);
        return owner.level().getEntities(owner,owner.getBoundingBox().inflate(7),
                e->!e.isRemoved() && STORM.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()));
    }

    private static LivingEntity cow(GameTestHelper h,Vec3 pos) {
        var cow=EntityType.COW.create(h.getLevel());
        cow.setPos(pos);
        h.assertTrue(h.getLevel().addFreshEntity(cow) && h.getLevel().getEntity(cow.getUUID())==cow,
                "Storm target not tracked at "+pos);
        return cow;
    }

    private static void check(GameTestHelper h,LivingEntity cow,ServerPlayer owner,Entity direct,boolean damage,boolean curse) {
        var effect=BuiltInRegistries.MOB_EFFECT.getOptional(ResourceLocation.tryParse(CURSE)).orElseThrow();
        var dose=cow.getEffect(effect);
        var source=cow.getLastDamageSource();
        h.assertTrue(cow.getMaxHealth()-cow.getHealth()==(damage ? 7 : 0) && (!damage || source!=null
                && source.is(DamageTypes.INDIRECT_MAGIC) && source.getEntity()==owner
                && (direct==null || source.getDirectEntity()==direct)),
                "Wrong storm hit damage="+damage+" hp="+cow.getHealth()+" source="+source+" owner="+owner);
        h.assertTrue(curse ? dose!=null && dose.getDuration()==200 && dose.getAmplifier()==0 : dose==null,
                "Expected desert curse="+curse+", got "+dose);
    }

    private static Vec3 orbit(ServerPlayer owner,int tick,double offset) {
        double angle=tick*.04f+offset;
        return owner.position().add(6*Math.cos(angle),0,6*Math.sin(angle));
    }

    private static void formation(GameTestHelper h,List<Entity> storms,ServerPlayer owner,int tick) {
        for (var storm:storms) {
            var data=storm.saveWithoutId(new CompoundTag());
            h.assertTrue(!storm.isRemoved() && data.getInt("Lifespan")==200-tick
                    && data.hasUUID("Owner") && data.getUUID("Owner").equals(owner.getUUID()),
                    "Wrong storm lifetime or caster at "+tick+": "+data);
        }
        // The mod does not save Offset to NBT. Verify the two actual orbital positions.
        for (double offset:new double[]{0,Math.PI}) {
            var expected=orbit(owner,tick,offset);
            h.assertTrue(storms.stream().filter(s->s.position().distanceToSqr(expected)<1e-5).count()==1,
                    "Lost storm orbit at "+tick+" expected="+expected+" actual="+storms.stream().map(Entity::position).toList());
        }
    }

    private static void pulse(GameTestHelper h,List<Entity> storms,ServerPlayer owner,int tick,Part cut) {
        // Fresh victims for each pulse keep vanilla hurt immunity intact.
        var right=orbit(owner,tick,0);
        var left=orbit(owner,tick,Math.PI);
        var targets=List.of(cow(h,right),cow(h,right.add(0,0,.2)),cow(h,left));
        try {
            for (int t=tick-2;t<=tick;t++) {
                for (var storm:storms) h.getLevel().tickNonPassenger(storm);
                formation(h,storms,owner,t);
                for (var target:targets) {
                    var direct=storms.stream().filter(s->s.distanceToSqr(target)<1).findFirst().orElseThrow();
                    check(h,target,owner,direct,t==tick && cut!=Part.SHOT_DAMAGE,t==tick && cut!=Part.SHOT_STATUS);
                }
            }
        } finally { targets.forEach(Entity::discard); }
    }

    private static void cast(GameTestHelper h,ServerPlayer owner,ItemStack item,Part cut) {
        var origin=owner.position();
        var storms=use(owner,item);
        try {
            h.assertTrue(storms.size()==2,"Expected two storms, got "+storms);
            if (!item.is(Items.STICK)) h.assertTrue(owner.getCooldowns().isOnCooldown(item.getItem()),"Lost bottle cooldown");
            formation(h,storms,owner,0);
            pulse(h,storms,owner,3,cut);
            owner.setPos(origin.add(.75,0,1));
            pulse(h,storms,owner,6,cut);
        } finally {
            storms.forEach(Entity::discard);
            owner.setPos(origin);
        }
    }

    private static ItemStack cut(GameTestHelper h,ServerPlayer p,ItemStack bottle,Part part) {
        var effect=part==Part.SHOT_DAMAGE ? "minecraft:indirect_magic" : CURSE;
        return take(h,held(p,bottle),part.name+"/item","target/"+effect+FlightImpact.suffix(bottle,Part.USE_SHOT,STORM));
    }

    private static ItemStack mount(GameTestHelper h,ServerPlayer p,ItemStack paper) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(paper));
        return reload(stick);
    }

    private static void transfer(GameTestHelper h,ServerPlayer p,ServerPlayer q,ItemStack bottle,Part part) {
        var stick=mount(h,p,cut(h,p,bottle,part));
        p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        cast(h,q,bottle,part);
        var target=cow(h,q.getEyePosition().add(0,-.8,2));
        try {
            h.assertTrue(use(q,stick).isEmpty(),"Detached effect summoned the pair");
            check(h,target,q,null,part==Part.SHOT_DAMAGE,part==Part.SHOT_STATUS);
        } finally { target.discard(); }
        give(h,held(p,bottle),take(h,held(p,stick),"take/"+part.name,""));
        h.assertTrue(!ToolRatings.altered(bottle) && MiningGrants.on(stick)==null,"Impact return left a cut or graft");
        cast(h,p,bottle,null);
    }

    private static void linked(GameTestHelper h,ServerPlayer p,ServerPlayer q,ItemStack bottle) {
        var from=held(p,bottle);
        var stick=mount(h,p,take(h,from,"use_shot/item",STORM));
        h.assertTrue(use(p,bottle).isEmpty(),"Original bottle still summoned storms");
        cast(h,q,stick,null);
        var damage=cut(h,p,bottle,Part.SHOT_DAMAGE);
        cast(h,q,stick,Part.SHOT_DAMAGE);
        give(h,from,damage);
        cast(h,q,stick,null);
        give(h,from,take(h,held(p,stick),"take/use_shot",""));
        h.assertTrue(!ToolRatings.altered(bottle) && use(q,stick).isEmpty(),"Storm launcher failed to return");
        cast(h,p,bottle,null);
    }

    // The moving caster's east pair crosses the arena's chunk edge on
    // pulse six. Wait for both orbit edges as well as the two players.
    private static void ready(GameTestHelper h,Runnable task) {
        var start=h.absolutePos(new BlockPos(5,4,2));
        for (int dx:new int[]{-6,0,7}) for (int dz:new int[]{-1,8}) {
            var at=start.offset(dx,0,dz);
            if (h.getLevel().isPositionEntityTicking(at)) continue;
            if (h.getTick()<80) h.runAfterDelay(1,()->ready(h,task));
            else h.fail("No entity tracking at storm edge "+at);
            return;
        }
        task.run();
    }

    private static void run(GameTestHelper h,boolean link) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.south(5));
        var bottle=tool("cataclysm:sandstorm_in_a_bottle");
        ConceptRules.write(bottle).putString("mode",link ? "storm_link" : "storm_transfer");
        level.addNewPlayer(p);
        level.addNewPlayer(q);
        try {
            cast(h,p,bottle,null);
            if (link) linked(h,p,q,bottle);
            else {
                transfer(h,p,q,bottle,Part.SHOT_DAMAGE);
                transfer(h,p,q,bottle,Part.SHOT_STATUS);
            }
        } finally {
            level.removePlayerImmediately(q,Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
        }
        System.out.println(link
                ? "STORM_IMPACT_LINK cataclysm:sandstorm pair=2 life=200->194 radius=6 offsets=0/pi moved=1 stickDamage=7/0/7 curse=kept returned=both"
                : "STORM_IMPACT_TRANSFER cataclysm:sandstorm_in_a_bottle ticks=3,6 targets=3 damage=7/0/7 curse=200/0/200 stick=single handoff=1");
        h.succeed();
    }

    @GameTest(template="arena",batch="sandstorm_impact",timeoutTicks=160)
    public static void separateStormDamageAndCurse(GameTestHelper h) {
        ready(h,()->run(h,false));
    }

    @GameTest(template="arena",batch="sandstorm_impact",timeoutTicks=160)
    public static void followStormCasterAndCuts(GameTestHelper h) {
        ready(h,()->run(h,true));
    }
}
