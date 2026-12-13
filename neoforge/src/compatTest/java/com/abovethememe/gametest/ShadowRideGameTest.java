package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.core.dayun.ShadowRide;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.network.Flat2dInputPacket;
import com.abovethememe.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShadowRideGameTest {
    private static IFlat2dCapability flat(ServerPlayer player) {
        return Flat2dCapabilityProvider.get(player).orElseThrow(AssertionError::new);
    }

    private static ServerPlayer player(GameTestHelper h,String name,int x,int z) {
        var p = new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x,3,z)));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(at.x,at.y,at.z,0,0);
        p.setOnGround(true);
        return p;
    }

    private static ServerPlayer rider(GameTestHelper h) {
        for (int x=2;x<=9;x++) for (int z=2;z<=9;z++) h.setBlock(x,2,z,Blocks.STONE);
        var p = player(h,"Paper",5,3);
        p.setItemInHand(MAIN_HAND,new ItemStack(Items.INK_SAC,4));
        var cap=flat(p);
        cap.set2d(true);
        cap.setSurfaceMode(SURFACE_CLING);
        cap.setAttachedFace(Direction.UP);
        cap.setAttachedBlockPos(p.blockPosition().below());
        p.refreshDimensions();
        return p;
    }

    private static void click(GameTestHelper h,ServerPlayer rider,LivingEntity host) {
        var event = new PlayerInteractEvent.EntityInteract(rider,MAIN_HAND,host);
        h.assertTrue(Port.post(NeoForge.EVENT_BUS, event) && event.getCancellationResult().consumesAction(),
                "Ink gesture was not handled");
    }

    private static void tick(ServerPlayer rider) {
        ShadowRide.tick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(rider));
    }

    private static void key(ServerPlayer p, Flat2dInputPacket.Action action) {
        Flat2dPhysicsHandler.handleClientInput(p,new Flat2dInputPacket(action,Direction.UP.get3DDataValue(),
                flat(p).getAttachedBlockPos(),0,0,1,0,1,0));
    }

    @GameTest(template="arena",batch="shadow_ride")
    public static void consentFollowsFeetAndJumpLeavesWithInk(GameTestHelper h) {
        var p=rider(h);
        var host=player(h,"Walker",5,5);
        var start=p.position();
        click(h,p,host);
        h.assertTrue(!ShadowRide.active(p) && p.position().equals(start),"Unwilling teammate was followed");
        host.setShiftKeyDown(true);
        var hostStart=host.position();
        click(h,p,host);
        h.assertTrue(ShadowRide.active(p) && host.position().equals(hostStart),"Link failed or moved host");
        var at=p.position();
        key(p,Flat2dInputPacket.Action.SURFACE_MOVE);
        h.assertTrue(p.position().equals(at),"Rider's ordinary movement overrode the link");
        host.setPos(hostStart.add(.65,0,0));
        tick(p);
        h.assertTrue(p.position().distanceToSqr(at.add(.65,0,0))<.0001
                && flat(p).getAttachedBlockPos().equals(p.blockPosition().below())
                && !p.hasEffect(MobEffects.INVISIBILITY) && !p.isPassenger(),"Paper did not move visibly on floor");
        key(p,Flat2dInputPacket.Action.DETACH_JUMP);
        h.assertTrue(!ShadowRide.active(p) && p.getMainHandItem().getCount()==4 && flat(p).is2d(),"Jump lost ink or 2D body");
        click(h,p,host);
        h.assertTrue(ShadowRide.active(p),"Could not rejoin");
        host.setShiftKeyDown(false);
        tick(p);
        h.assertFalse(ShadowRide.active(p),"Host unable to withdraw consent");
        h.succeed();
    }

    @GameTest(template="arena",batch="shadow_ride")
    public static void transferNeedsOverlappingShadowsAndStopsOnLogout(GameTestHelper h) {
        var p=rider(h);
        var a=player(h,"First",5,5);
        var b=player(h,"Second",7,5);
        a.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.INK_SAC));
        b.setItemInHand(MAIN_HAND,new ItemStack(Items.INK_SAC));
        click(h,p,a);
        var at=p.position();
        click(h,p,b);
        h.assertTrue(ShadowRide.active(p) && p.position().equals(at),"Distant transfer changed current shadow");
        b.setPos(a.position().add(1,0,0));
        click(h,p,b);
        a.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        var transferred=p.position();
        b.setPos(b.position().add(0,0,.32));
        tick(p);
        h.assertTrue(ShadowRide.active(p) && p.position().distanceToSqr(transferred.add(0,0,.32))<.0001,
                "Transfer did not bind to second host");
        ShadowRide.logout(new PlayerEvent.PlayerLoggedOutEvent(b));
        h.assertFalse(ShadowRide.active(p),"Offline host retained rider");
        click(h,p,b);
        h.assertTrue(ShadowRide.active(p),"Could not borrow again");
        ShadowRide.logout(new PlayerEvent.PlayerLoggedOutEvent(p));
        h.assertFalse(ShadowRide.active(p),"Logout retained a stale ride");
        h.succeed();
    }

    @GameTest(template="arena",batch="shadow_ride")
    public static void neitherWallsHolesNorHostTeleportsCarryThePaper(GameTestHelper h) {
        var p=rider(h);
        var host=player(h,"Walker",5,5);
        host.setShiftKeyDown(true);
        var start=p.position();
        h.setBlock(5,3,4,Blocks.GLASS);
        click(h,p,host);
        h.assertTrue(!ShadowRide.active(p) && p.position().equals(start),"Borrowed through glass");
        h.setBlock(5,3,4,Blocks.AIR);
        h.setBlock(5,2,4,Blocks.AIR);
        click(h,p,host);
        h.assertTrue(!ShadowRide.active(p) && p.position().equals(start),"Borrowed over unsupported floor");
        h.setBlock(5,2,4,Blocks.STONE);
        click(h,p,host);
        h.assertTrue(ShadowRide.active(p),"Valid path rejected");
        var at=p.position();
        h.setBlock(6,3,4,Blocks.STONE);
        host.setPos(host.position().add(.62,0,0));
        tick(p);
        h.assertTrue(!ShadowRide.active(p) && p.position().equals(at),"Pulled through obstacle on rider's side");
        h.setBlock(6,3,4,Blocks.AIR);
        click(h,p,host);
        h.assertTrue(ShadowRide.active(p),"Could not rejoin after obstacle removed");
        at=p.position();
        host.setPos(host.position().add(0,0,3));
        tick(p);
        h.assertTrue(!ShadowRide.active(p) && p.position().equals(at),"Followed a teleport");
        h.succeed();
    }

    @GameTest(template="arena",batch="shadow_ride")
    public static void releasePreservesNewFormsAndNeverConsumesAlteredInk(GameTestHelper h) {
        var p=rider(h);
        var host=player(h,"Walker",5,5);
        host.setShiftKeyDown(true);
        var ink=p.getMainHandItem();
        StackData.getOrCreateTag(ink).putBoolean("modified",true);
        ShadowRide.interact(new PlayerInteractEvent.EntityInteract(p,MAIN_HAND,host));
        h.assertTrue(!ShadowRide.active(p) && ink.getCount()==4,"Altered ink was used");
        StackData.removeTagKey(ink, "modified");
        click(h,p,host);
        h.assertTrue(ShadowRide.active(p),"Plain ink could not join");
        p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        tick(p);
        h.assertFalse(ShadowRide.active(p),"Swapping items didn't end ride");
        p.setItemInHand(MAIN_HAND,ink);
        click(h,p,host);
        h.assertTrue(ShadowRide.active(p),"Unable to join after swapping items");
        flat(p).setSurfaceMode(BOUND_BOOK);
        tick(p);
        h.assertTrue(!ShadowRide.active(p) && flat(p).getSurfaceMode()==BOUND_BOOK,"Overwrote book mode");
        flat(p).setSurfaceMode(SURFACE_CLING);
        click(h,p,host);
        h.assertTrue(ShadowRide.active(p),"Unable to join after book");
        flat(p).resetTo3d();
        tick(p);
        h.assertTrue(!ShadowRide.active(p) && !flat(p).is2d(),"Forced back into 2D");
        h.succeed();
    }

    @GameTest(template="arena",batch="shadow_ride")
    public static void stoppedDoubleLeavesEvidenceOnlyAfterWalking(GameTestHelper h) {
        var p=rider(h);
        var imp=ModEntities.IMPOSTOR.get().create(h.getLevel());
        imp.setMimicIdentity(UUID.randomUUID(),"Reed",new ItemStack(Items.IRON_PICKAXE));
        imp.setBehaviorMode(ImpostorEntity.BehaviorMode.MIMIC_PLAYER);
        imp.setNoAi(true);
        imp.setPos(p.position().add(0,0,2));
        h.assertTrue(h.getLevel().addFreshEntity(imp),"Impostor missing");
        try {
            click(h,p,imp);
            h.assertTrue(ShadowRide.active(p),"Cannot borrow a disguised shadow");
            p.setXRot(-56);
            imp.hearDoubt(p,true);
            h.assertFalse(imp.isExposed(),"Borrowing alone proved the disguise");
            for(int i=0;i<3;i++) {
                imp.setPos(imp.position().add(0,0,.22));
                tick(p);
            }
            for(int i=0;i<4;i++) tick(p);
            imp.hearDoubt(p,true);
            h.assertTrue(imp.isExposed(),"Old footfalls did not count as witnessed evidence");
            tick(p);
            h.assertFalse(ShadowRide.active(p),"Still riding after exposure");
        } finally { imp.discard(); }
        h.succeed();
    }
}
