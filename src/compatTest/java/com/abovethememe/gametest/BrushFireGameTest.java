package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.AuthorElementalSpellManager;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushFireGameTest {
    @GameTest(template="arena", batch="brush_fire_contact", timeoutTicks=140)
    public static void repeatAndSplashKeepOneClockPerBody(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level=h.getLevel();
            var actor=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"Spark"));
            var origin=h.absolutePos(new BlockPos(5,2,5)).above(36);
            var center=Vec3.atBottomCenterOf(origin);
            actor.moveTo(center.x,center.y,center.z+6,180,0);
            Mob[] herd=new Mob[3];
            try {
                for (int i=0;i<herd.length;i++) {
                    var cow=EntityType.COW.create(level);
                    h.assertTrue(cow!=null,"test cow");
                    herd[i]=cow;
                    cow.moveTo(center.add(i==0 ? 0 : i==1 ? 2 : -3.5,0,0));
                    cow.setNoAi(true);
                    cow.setNoGravity(true);
                    h.assertTrue(level.addFreshEntity(cow),"cannot spawn");
                    // Phayriosis can randomly replace a low-health host mid-test.
                    // This clock test needs the same body. The conversion case is tested separately.
                    var infection=net.minecraftforge.registries.ForgeRegistries.ATTRIBUTES.getValue(
                            net.minecraft.resources.ResourceLocation.tryParse("phayriosisreborn:phayriava"));
                    if (infection!=null && cow.getAttribute(infection)!=null)
                        cow.getAttribute(infection).setBaseValue(0);
                }
                var primary=herd[0];
                for (int tick=0;tick<96;tick++) {
                    if (tick==0 || tick==23 || tick==47) {
                        var target=tick==47 ? herd[1] : primary;
                        h.assertTrue(AuthorElementalSpellManager.beginElementalEffect(level,actor,target,
                                AuthorCalligraphySpell.FIRE,actor.getUUID(),target.getUUID(),center,origin,
                                1234L+tick,AuthorElementalSpellManager.DeathTargetInfo.NONE),"cast");
                        h.assertTrue(AuthorElementalSpellManager.getActiveCount()==2,"duplicate fire or missed splash");
                    }
                    for (int i=0;i<2;i++) {
                        float hp=herd[i].getHealth();
                        h.assertTrue(herd[i].isAlive() && !herd[i].isOnFire(),"early kill or vanilla fire at "+tick);
                        h.assertTrue(Math.abs(hp-herd[i].getMaxHealth()*(1-.098f*(tick/10)))<.01f,
                                "unexpected erosion at "+tick+" health "+hp);
                    }
                    AuthorElementalSpellManager.tickServer(level.getServer());
                }
                h.assertTrue(!primary.isAlive() && !herd[1].isAlive(),"fire moved the original deadline");
                h.assertTrue(herd[2].isAlive() && herd[2].getHealth()==herd[2].getMaxHealth(),"escaped radius");
                h.assertTrue(AuthorElementalSpellManager.getActiveCount()==0,"residual clock");
            } finally {
                for (var mob:herd) if (mob!=null) mob.discard();
                AuthorElementalSpellManager.clearAll();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="brush_fire_block", timeoutTicks=140)
    public static void lostLockAndReplacementCannotBurnTheWrongBlock(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(4,2,4)).above(36);
            var center=Vec3.atCenterOf(pos);
            var caster=UUID.randomUUID();
            try {
                level.setBlockAndUpdate(pos, Blocks.OAK_LOG.defaultBlockState());
                level.setBlockAndUpdate(pos.east(), Blocks.BIRCH_LOG.defaultBlockState());
                h.assertTrue(!AuthorElementalSpellManager.beginElementalEffect(level,null,null,
                        AuthorCalligraphySpell.FIRE,caster,UUID.randomUUID(),center,pos,99,
                        AuthorElementalSpellManager.DeathTargetInfo.NONE),"lost target burned ground");
                h.assertTrue(AuthorElementalSpellManager.getActiveCount()==0,"lost lock side effect");
                h.assertTrue(AuthorElementalSpellManager.beginElementalEffect(level,null,null,
                        AuthorCalligraphySpell.FIRE,caster,null,center,pos,100,
                        AuthorElementalSpellManager.DeathTargetInfo.NONE),"ground cast");
                for (int tick=1;tick<=96;tick++) {
                    AuthorElementalSpellManager.tickServer(level.getServer());
                    if (tick==31) h.assertTrue(level.getBlockState(pos).is(Blocks.OAK_LOG),"early ash");
                    if (tick==32) h.assertTrue(level.getBlockState(pos).isAir(),"missed burn");
                    if (tick==48) level.setBlockAndUpdate(pos.east(), Blocks.STONE.defaultBlockState());
                }
                h.assertTrue(level.getBlockState(pos.east()).is(Blocks.STONE),"burned a new block");
                h.assertTrue(AuthorElementalSpellManager.getActiveCount()==0,"block residue");
            } finally {
                level.removeBlock(pos,false);
                level.removeBlock(pos.east(),false);
                AuthorElementalSpellManager.clearAll();
            }
            h.succeed();
        });
    }
}
