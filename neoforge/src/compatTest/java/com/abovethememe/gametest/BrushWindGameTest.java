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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushWindGameTest {
    @GameTest(template="arena", batch="brush_wind", timeoutTicks=140)
    public static void diagonalCorridorReachesBothCornersAndLeavesTheExteriorUntouched(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var actor = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"Gust"));
            var center = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,2,5))).add(0,36,0);
            actor.moveTo(center.x,center.y,center.z,-45,0);
            var wind = actor.getLookAngle().normalize();
            var side = new Vec3(-wind.z,0,wind.x);
            var herd = new Mob[4];
            try {
                for (int i=0;i<herd.length;i++) {
                    var at = center.add(wind.scale(i==0 ? 0 : 25.5))
                            .add(side.scale(new double[]{0,11.7,-11.7,12.3}[i]));
                    level.getChunkAt(BlockPos.containing(at));
                    var cow = EntityType.COW.create(level);
                    h.assertTrue(cow!=null,"missing test cow");
                    herd[i] = cow;
                    cow.moveTo(at);
                    cow.setNoAi(true);
                    cow.setNoGravity(true);
                    h.assertTrue(level.addFreshEntity(cow),"cannot spawn test cow");
                }
                float untouched = herd[3].getHealth();
                h.assertTrue(AuthorElementalSpellManager.beginElementalEffect(level,actor,herd[0],
                        AuthorCalligraphySpell.WIND,actor.getUUID(),herd[0].getUUID(),center,
                        BlockPos.containing(center),734L,AuthorElementalSpellManager.DeathTargetInfo.NONE),"cast");
                for (int t=1;t<=110;t++) {
                    AuthorElementalSpellManager.tickServer(level.getServer());
                    if (t==1 || t==103 || t==104) for (int i=0;i<3;i++) {
                        var target=herd[i];
                        if (t==1) h.assertTrue(target.getDeltaMovement().dot(wind)>.1,"missed corner "+i);
                        if (t==103) h.assertTrue(target.isAlive() && target.getHealth()<target.getMaxHealth(),"erosion "+i);
                        if (t==104) h.assertTrue(!target.isAlive(),"settlement "+i);
                    }
                }
                h.assertTrue(herd[3].isAlive() && herd[3].getHealth()==untouched &&
                        herd[3].getDeltaMovement().lengthSqr()==0,"gust escaped the corridor");
                h.assertTrue(AuthorElementalSpellManager.getActiveCount()==0,"residual wind");
            } finally {
                for (Mob cow : herd) if (cow!=null) cow.discard();
                AuthorElementalSpellManager.clearAll();
            }
            h.succeed();
        });
    }
}
