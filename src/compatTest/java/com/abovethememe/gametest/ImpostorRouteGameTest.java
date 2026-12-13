package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.impostor.ImpostorRoute;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImpostorRouteGameTest {
    private static final String BATCH="impostor_route";
    private static final String KEY="route:home";
    private static final String REPLAY="abovethememe:walking_home";

    private static final class Scene {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final ImpostorEntity imp;

        Scene(GameTestHelper h) {
            this.h=h;
            level=h.getLevel();
            player=actor(h);
            player.getAbilities().mayBuild=true;
            for (int x=1;x<=10;x++) for (int z=1;z<=9;z++)
                level.setBlockAndUpdate(at(x,z).below(),Blocks.STONE.defaultBlockState());
            imp=ModEntities.IMPOSTOR.get().create(level);
            imp.setNoAi(true);
            imp.setMimicIdentity(UUID.randomUUID(),"Teammate",ItemStack.EMPTY);
            imp.moveTo(Vec3.atBottomCenterOf(at(3,5)));
            h.assertTrue(level.addFreshEntity(imp),"Unable to spawn route witness");
        }
        BlockPos at(int x,int z) { return h.absolutePos(new BlockPos(x,2,z)); }
        void step(int x) {
            imp.moveTo(Vec3.atBottomCenterOf(at(x,5)));
            ImpostorRoute.tick(level,imp,null);
        }
        boolean hasRoute(ImpostorEntity subject) {
            return ConceptRules.entries(ConceptRules.entity(player,subject)).stream().anyMatch(e->KEY.equals(e.keyId()));
        }
        ItemStack cut() {
            for (int x=3;x<=8;x++) step(x);
            var sheet=take(h,ConceptRules.entity(player,imp),KEY);
            h.assertFalse(hasRoute(imp),"Dissection copied the path without erasing it");
            imp.discard();
            return sheet;
        }
        Sheep walker() {
            var sheep=h.spawn(EntityType.SHEEP,8,2,5);
            sheep.moveTo(Vec3.atBottomCenterOf(at(8,5)));
            return sheep;
        }
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=150)
    public static void walkBackAlongActualFootstepsAndRejectCopiedTicket(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=new Scene(h);
            var paper=s.cut();
            var stale=paper.copy();
            var sheep=s.walker();
            var target=ConceptRules.entity(s.player,sheep);
            sheep.moveTo(Vec3.atBottomCenterOf(s.at(1,5)));
            h.assertFalse(ConceptRules.apply(target,paper) || paper.isEmpty(),"A distant graft consumed the paper");
            sheep.moveTo(Vec3.atBottomCenterOf(s.at(8,5)));
            h.assertTrue(ConceptRules.apply(target,paper) && paper.isEmpty(),"A sheep at the last footprint refused the route");
            var other=h.spawn(EntityType.SHEEP,8,2,7);
            h.assertFalse(ConceptRules.apply(ConceptRules.entity(s.player,other),stale),"A duplicate paper replayed");
            h.assertTrue(sheep.blockPosition().equals(s.at(8,5)),"Grafting teleported the walker");
            other.discard();
            h.succeedWhen(()->{
                h.assertTrue(sheep.position().distanceToSqr(Vec3.atBottomCenterOf(s.at(3,5)))<1
                                && !sheep.getPersistentData().contains(REPLAY),
                        "Sheep at "+sheep.position()+" wanted "+s.at(3,5)+" state "+sheep.getPersistentData().getCompound(REPLAY));
                sheep.discard();
            });
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=120)
    public static void wallStopsReplayInsteadOfSkippingAcrossIt(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=new Scene(h);
            var paper=s.cut();
            s.level.setBlockAndUpdate(s.at(6,5),Blocks.STONE.defaultBlockState());
            s.level.setBlockAndUpdate(s.at(6,5).above(),Blocks.STONE.defaultBlockState());
            var sheep=s.walker();
            h.assertTrue(ConceptRules.apply(ConceptRules.entity(s.player,sheep),paper),"No route started");
            h.succeedWhen(()->{
                h.assertTrue(!sheep.getPersistentData().contains(REPLAY)
                        && sheep.getX()>s.at(6,5).getX()+1,"The walker bypassed a new obstruction");
                sheep.discard();
            });
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=70)
    public static void memorySurvivesSaveButNeverBridgesATeleport(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=new Scene(h);
            s.step(3);
            h.assertFalse(s.hasRoute(s.imp),"A stationary impostor invented a path");
            s.step(4);
            var copy=ModEntities.IMPOSTOR.get().create(s.level);
            copy.load(s.imp.saveWithoutId(new CompoundTag()));
            h.assertTrue(s.hasRoute(copy),"Impostor forgot its path on reload");
            s.step(8);
            h.assertFalse(s.hasRoute(s.imp),"A blind-spot jump leaked a disconnected trail");
            s.imp.discard();
            h.succeed();
        });
    }

    public static final class GateGuard {
        final BlockPos gate;
        boolean denied;
        GateGuard(BlockPos gate) { this.gate=gate; }
        @SubscribeEvent
        public void protect(PlayerInteractEvent.RightClickBlock event) {
            if (event.getPos().equals(gate)) {
                denied=true;
                event.setCanceled(true);
            }
        }
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=150)
    public static void familiarGateOnlyAfterSeeingAPassageAndRespectsDenial(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var s=new Scene(h);
            var gate=s.at(5,7);
            var closed=Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING,Direction.NORTH);
            s.level.setBlockAndUpdate(gate,closed);
            s.imp.moveTo(Vec3.atBottomCenterOf(s.at(6,6)));
            s.imp.setYRot(45);
            s.player.moveTo(Vec3.atBottomCenterOf(s.at(5,5)));
            h.assertFalse(ImpostorRoute.tick(s.level,s.imp,s.player),"An unseen gate started a scripted gesture");
            s.level.setBlockAndUpdate(gate,closed.setValue(FenceGateBlock.OPEN,true));
            s.player.moveTo(Vec3.atBottomCenterOf(gate));
            ImpostorRoute.tick(s.level,s.imp,s.player);
            s.level.setBlockAndUpdate(gate,closed);
            s.player.moveTo(Vec3.atBottomCenterOf(s.at(5,1)));
            ImpostorRoute.tick(s.level,s.imp,s.player);
            s.player.moveTo(Vec3.atBottomCenterOf(s.at(5,5)));
            h.assertFalse(ImpostorRoute.tick(s.level,s.imp,s.player),"Instant replay without a pause");
            h.runAfterDelay(83,()->{
                var guard=new GateGuard(gate);
                MinecraftForge.EVENT_BUS.register(guard);
                try {
                    h.assertTrue(ImpostorRoute.tick(s.level,s.imp,s.player),"The witnessed habit did not replay");
                    h.assertTrue(guard.denied && !s.level.getBlockState(gate).getValue(FenceGateBlock.OPEN),
                            "Opening the gate skipped its protection hook");
                } finally {
                    MinecraftForge.EVENT_BUS.unregister(guard);
                    s.imp.discard();
                }
                h.succeed();
            });
        });
    }
}
