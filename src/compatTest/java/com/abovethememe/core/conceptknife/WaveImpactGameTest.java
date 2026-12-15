package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Comparator;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class WaveImpactGameTest {
    private static final String WAVE="cataclysm:wave";

    // Cataclysm is a runtime-only compatibility dependency.
    private static Object read(Entity wave,String getter) {
        try { return wave.getClass().getMethod(getter).invoke(wave); }
        catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
    }

    private static void strike(GameTestHelper h,ServerPlayer owner,Entity wave,float damage,boolean lifetime) {
        var level=h.getLevel();
        var cow=EntityType.COW.create(level);
        cow.setPos(wave.position());
        try {
            h.assertTrue(level.addFreshEntity(cow),"Missing wave target");
            level.tickNonPassenger(wave);
            var source=cow.getLastDamageSource();
            var wet=cow.getEffect(BuiltInRegistries.MOB_EFFECT.getOptional(ResourceLocation.tryParse("cataclysm:wetness")).orElseThrow());
            h.assertTrue(source!=null && source.is(DamageTypes.MOB_PROJECTILE) && source.getEntity()==owner
                    && source.getDirectEntity()==wave && Math.abs(cow.getMaxHealth()-cow.getHealth()-damage)<.001,
                    "Wrong wave damage or source "+source+" hp="+cow.getHealth()+" damage="+damage);
            h.assertTrue(wet!=null && wet.getDuration()==200 && wet.getAmplifier()==0,"Wrong wetness "+wet);
        } finally { cow.discard(); }
        if (!lifetime) return;
        for (int t=2;t<=60;t++) {
            level.tickNonPassenger(wave);
            h.assertTrue(wave.isRemoved()==(t==60),"Transferred wave lifetime changed at "+t);
            if (t==6 || t==51) h.assertTrue(read(wave,"getState").equals(t==6 ? 2 : 3),"Wrong animation at "+t);
        }
    }

    private static float cast(GameTestHelper h,ServerPlayer p,ItemStack item,int count) {
        var level=h.getLevel();
        boolean borrowed=item.is(Items.STICK);
        p.setItemInHand(MAIN_HAND,item);
        p.getCooldowns().removeCooldown(item.getItem());
        // Ceraunus chooses its wave branch on a crouched release. The stick needs only a click.
        p.setShiftKeyDown(!borrowed);
        try {
            item.use(level,p,MAIN_HAND);
            if (!borrowed) {
                h.assertTrue(p.getUseItem()==item,"Ceraunus did not start charging");
                item.releaseUsing(level,p,item.getUseDuration()-20);
                h.assertTrue(p.getCooldowns().isOnCooldown(item.getItem()),"Lost native wave cooldown");
            }
        } finally {
            p.stopUsingItem();
            p.setShiftKeyDown(false);
        }
        var waves=level.getEntities((Entity)null,p.getBoundingBox().inflate(5),
                e->!e.isRemoved() && WAVE.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()))
                .stream().sorted(Comparator.comparingDouble(e->Mth.wrapDegrees(e.getYRot()-p.getYRot()))).toList();
        try {
            h.assertTrue(waves.size()==count,"Expected "+count+" waves got "+waves);
            if (count==0) return 0;
            var origin=p.position().add(Vec3.directionFromRotation(0,p.getYRot()).scale(2));
            float damage=(float)read(waves.get(0),"getDamage");
            for (int i=0;i<waves.size();i++) {
                var wave=waves.get(i);
                float angle=Mth.wrapDegrees(wave.getYRot()-p.getYRot());
                var tag=wave.saveWithoutId(new CompoundTag());
                h.assertTrue(wave.position().distanceToSqr(origin)<1e-6 && Math.abs(angle-(-37.5+25*i))<.01
                        && wave.getXRot()==0,
                        "Wrong wave origin or angle "+wave.position()+" at "+angle);
                h.assertTrue(read(wave,"getOwner")==p && tag.hasUUID("Owner") && tag.getUUID("Owner").equals(p.getUUID())
                        && KnifeCombatMemory.isReplay(wave)==borrowed,"Wrong wave owner or replay flag");
                h.assertTrue(damage>0 && (float)read(wave,"getDamage")==damage && read(wave,"getState").equals(1)
                        && read(wave,"getLifespan").equals(0) && read(wave,"getMaxTicks").equals(60),
                        "Lost wave parameters "+tag);
            }
            strike(h,p,waves.get(0),damage,borrowed);
            return damage;
        } finally {
            for (var wave:waves) if (!wave.isRemoved()) wave.discard();
        }
    }

    @GameTest(template="arena",batch="wave_impact",timeoutTicks=120)
    public static void transfer(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(4,4,3));
            var p=player(h,pos);
            var q=player(h,pos.south(3));
            q.setYRot(-90);
            q.setYHeadRot(-90);
            q.setXRot(35);
            var original=tool("cataclysm:ceraunus");
            var from=held(p,original);
            float base=cast(h,p,original,4);
            var paper=take(h,from,"release_shot/item",WAVE);
            cast(h,p,original,0);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),reload(paper));
            stick=reload(stick);
            h.assertTrue(cast(h,q,stick,4)==base,"Wave damage changed on transfer");
            give(h,from,take(h,held(p,stick),"take/release_shot",""));
            cast(h,q,stick,0);
            h.assertTrue(!ToolRatings.altered(original) && MiningGrants.on(stick)==null,"Stale wave cut or graft");
            h.assertTrue(cast(h,p,original,4)==base,"Wave damage changed on return");
            System.out.println("WAVE_IMPACT_TRANSFER real=cataclysm:ceraunus original=4/0/4 stick=4/0 new_owner=1"
                    +" turn=-90 pitch=35->0 spread=-37.5,-12.5,12.5,37.5 damage="+base+" wetness=200t_I states=1/2/3 life=60");
            h.succeed();
        });
    }
}
