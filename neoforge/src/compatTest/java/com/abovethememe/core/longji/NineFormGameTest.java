package com.abovethememe.core.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.core.longji.SpineForm.*;

/** Check the 1.21.1-specific event, attribute holder and eye-height paths. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NineFormGameTest {
    @GameTest(template="arena",batch="dragon_spine",timeoutTicks=120)
    public static void driveAndPunch(GameTestHelper h) {
        var stub=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"Driver"));
        var p=new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(),h.getLevel(),stub.getGameProfile(),
                net.minecraft.server.level.ClientInformation.createDefault());
        p.connection=stub.connection;
        InchDriveTest.begin(h,p);
    }

    @GameTest(template="arena",batch="dragon_spine",timeoutTicks=120)
    public static void crosshairChallenge(GameTestHelper h) {
        CrosshairTest.begin(h,new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"Duelist")));
    }

    @GameTest(template="arena",batch="dragon_spine",timeoutTicks=320)
    public static void rideAndCancel(GameTestHelper h) {
        var sl=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,2,4));
        if(!sl.isPositionEntityTicking(pos)) {
            h.runAfterDelay(1,()->rideAndCancel(h));
            return;
        }
        // NeoForge's FakePlayer always refuses to ride. Use only its no-op connection.
        var stub=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"Nine"));
        var p=new net.minecraft.server.level.ServerPlayer(sl.getServer(),sl,stub.getGameProfile(),
                net.minecraft.server.level.ClientInformation.createDefault());
        p.connection=stub.connection;
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(Vec3.atBottomCenterOf(pos));
        h.assertTrue(SpineBody.fuse(p,new ItemStack(ModItems.DRAGON_SPINE.get())),"implant");
        var aim=new Vec3(0,0,1);
        h.assertTrue(DragonSpine.cast(p,NINE,aim) && p.isPassenger(),"mount");
        h.runAfterDelay(NINE.duration+2,()->{
            h.assertTrue(!p.isPassenger() && SpineBody.giant(p) && SpineEvents.mindless(p),"missing form");
            h.assertTrue(p.getMaxHealth()==48 && p.getArmorValue()==30 && p.getAttributeValue(Attributes.ATTACK_DAMAGE)==40,
                    "wrong attribute holders");
            h.assertTrue(Math.abs(p.getBbHeight()-3.24)<.01 && Math.abs(p.getEyeHeight()-2.916)<.01,
                    "wrong height or eye height "+p.getBbHeight()+" / "+p.getEyeHeight());
            p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.CROSSBOW));
            h.assertTrue(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(p,InteractionHand.OFF_HAND))
                    .isCanceled(),"offhand crossbow passed");
            h.assertTrue(!sl.addFreshEntity(new Arrow(sl,p,new ItemStack(Items.ARROW),null)),"owner shot passed");
            h.assertTrue(!DragonSpine.cast(p,DRAGON,aim),"rush passed");
            DragonSpine.punch(p,null);
            h.assertTrue(DragonSpine.cast(p,NINE,aim) && !SpineBody.giant(p) && !SpineEvents.mindless(p)
                    && Math.abs(p.getBbHeight()-1.8)<.01 && p.getMaxHealth()==30,"failed to cancel");
            h.assertTrue(!NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(p,InteractionHand.OFF_HAND))
                    .isCanceled(),"offhand crossbow not restored");
            h.succeed();
        });
    }
}
