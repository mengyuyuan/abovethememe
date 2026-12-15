package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class StinkImpactGameTest {
    private static final String SHOT="alexsmobs:fart";

    private static Entity release(GameTestHelper h,ServerPlayer p,ItemStack ray,int ticks) {
        var level=h.getLevel();
        int before=ray.getDamageValue();
        p.setItemInHand(MAIN_HAND,ray);
        ray.use(level,p,MAIN_HAND);
        h.assertTrue(p.getUseItem()==ray,"Stink ray did not charge");
        ray.releaseUsing(level,p,ray.getUseDuration()-ticks);
        p.stopUsingItem();
        var shots=level.getEntities(p,p.getBoundingBox().inflate(2),
                e->!e.isRemoved() && SHOT.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()));
        int expected=ticks>=10 ? 1 : 0;
        h.assertTrue(shots.size()==expected && ray.getDamageValue()==before+expected,
                "Wrong launch or wear after "+ticks+" ticks: "+shots);
        if (shots.isEmpty()) return null;
        var shot=shots.get(0);
        h.assertTrue(ShotOwner.plain(shot) && ShotOwner.belongs(shot,p.getUUID()),"Wrong gas owner");
        return shot;
    }

    private static LivingEntity target(GameTestHelper h,Vec3 center) {
        var cow=EntityType.COW.create(h.getLevel());
        cow.moveTo(center.x,center.y-cow.getBbHeight()/2,center.z,180,0);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"No gas target");
        return cow;
    }

    private static void check(GameTestHelper h,LivingEntity cow,boolean nausea) {
        var dose=cow.getEffect(MobEffects.CONFUSION);
        h.assertTrue(nausea ? dose!=null && dose.getDuration()==300 && dose.getAmplifier()==0 : dose==null,
                "Expected nausea="+nausea+", got "+dose);
        h.assertTrue(cow.getHealth()==cow.getMaxHealth() && cow.getLastDamageSource()==null,"Gas caused damage");
    }

    private static void impact(GameTestHelper h,ServerPlayer p,ItemStack ray,boolean nausea) {
        var shot=release(h,p,ray,10);
        var cow=target(h,shot.position().add(shot.getDeltaMovement().normalize().scale(1.6)));
        // The mod also directs nearby mobs at its victim. This distinguishes a cut from a missed shot.
        var witness=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,7));
        try {
            for (int i=0;i<8 && !shot.isRemoved() && witness.getTarget()!=cow;i++)
                h.getLevel().tickNonPassenger(shot);
            h.assertTrue(witness.getTarget()==cow,"Gas did not hit or lost its separate aggro effect");
            check(h,cow,nausea);
        } finally {
            witness.discard();
            cow.discard();
            shot.discard();
        }
    }

    @GameTest(template="arena",batch="ordinary_shot",timeoutTicks=160)
    public static void moveStinkRayNausea(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(4,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(3));
            var level=h.getLevel();
            var ray=tool("alexsmobs:stink_ray");
            var source=held(p,ray);
            level.addNewPlayer(p);
            try {
                release(h,p,ray,9);
                impact(h,p,ray,true);
                h.assertTrue(HitEffects.slots(level,ray,Part.SHOT_DAMAGE).isEmpty(),"Learned non-existent damage");
                var slot="target/minecraft:nausea"+FlightImpact.suffix(ray,Part.RELEASE_SHOT,SHOT);
                var sheet=take(h,source,"shot_status/item",slot);
                impact(h,p,ray,false);
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),reload(sheet));
                stick=reload(stick);
                var cow=target(h,q.getEyePosition().add(0,0,2));
                try {
                    q.setItemInHand(MAIN_HAND,stick);
                    stick.use(level,q,MAIN_HAND);
                    check(h,cow,true);
                    h.assertTrue(!q.hasEffect(MobEffects.CONFUSION),"Wrong recipient");
                } finally { cow.discard(); }
                give(h,source,take(h,held(p,stick),"take/shot_status",""));
                h.assertTrue(!ToolRatings.altered(ray),"Gas effect did not return");
                impact(h,p,ray,true);
            } finally { level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED); }
            System.out.println("PLAIN_IMPACT_STINK alexsmobs:stink_ray shot=alexsmobs:fart release=9t:0/10t:1 nausea=300/0/300 stick=300 damage=0 aggro=kept");
            h.succeed();
        });
    }
}
