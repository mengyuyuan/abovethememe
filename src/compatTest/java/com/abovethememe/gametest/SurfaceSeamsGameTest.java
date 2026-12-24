package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import com.abovethememe.core.dayun.SurfaceSeams;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.abovethememe.network.Flat2dInputPacket;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;
import static net.minecraft.core.Direction.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurfaceSeamsGameTest {
    private static final String BATCH="surface_seams";
    private static final Vec3 EASTWARD=new Vec3(.24,0,0);

    private static final class Scene {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final BlockPos a,b;
        final IFlat2dCapability cap;
        Scene(GameTestHelper h) {
            this.h=h;
            level=h.getLevel();
            player=actor(h);
            player.getAbilities().mayBuild=true;
            cap=Flat2dCapabilityProvider.get(player).orElseThrow(AssertionError::new);
            a=h.absolutePos(new BlockPos(3,3,5));
            b=h.absolutePos(new BlockPos(8,4,5));
            level.setBlockAndUpdate(a,Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(b,Blocks.IRON_BLOCK.defaultBlockState());
        }
        void aim(BlockPos pos,Direction face) {
            Vec3 eye=Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(3)).add(.37,0,0);
            float pitch=face==UP?90:face==DOWN?-90:0;
            player.moveTo(eye.x,eye.y-player.getEyeHeight(),eye.z,0,pitch);
            // A player turning the camera just before clicking can still have last tick's head yaw.
            player.setYHeadRot(face==NORTH ? -25 : 0);
        }
        ItemStack cut() {
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            aim(a,UP);
            var focus=ConceptRules.block(player,a);
            String key=ConceptRules.entries(focus).stream().map(e->e.keyId()).filter(k->k.startsWith("seam:up:east"))
                    .findFirst().orElseThrow(()->new AssertionError("No floor edge row at "+a+" from "+player.getEyePosition()));
            return take(h,focus,key);
        }
        void join() {
            var paper=cut();
            var copy=paper.copy();
            aim(b,NORTH);
            h.assertTrue(ConceptRules.apply(ConceptRules.block(player,b),paper) && paper.isEmpty(),
                    "An ordinary wall edge refused a floor edge");
            h.assertFalse(ConceptRules.apply(ConceptRules.block(player,b),copy) || copy.isEmpty(),
                    "A stale paper modified the seam");
            h.assertTrue(SurfaceSeams.ledger(level).paired(b,NORTH,EAST),"Wrong wall edge");
        }
        void cling() {
            cap.set2d(true);
            cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.SURFACE_CLING);
            cap.setAttachedFace(UP);
            cap.setAttachedBlockPos(a);
            player.refreshDimensions();
            player.setPos(a.getX()+.88,a.getY()+1.01,a.getZ()+.5);
        }
        boolean east(BlockPos at,Direction face) {
            return SurfaceSeams.cross(player,cap,at,face,EASTWARD,player.position().add(EASTWARD));
        }
        void clean() {
            level.removeBlock(a,false);
            level.removeBlock(b,false);
            cap.resetTo3d();
        }
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=80)
    public static void openEdgesBlockBothBanksAndTrucksNeedTwoLanes(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            s.level.setBlockAndUpdate(s.a.east(),Blocks.STONE.defaultBlockState());
            var ticket=s.cut();
            var truck=ModEntities.DAYUN_FLAT.get().create(s.level);
            Vec3 step=new Vec3(.74,0,0);
            try {
                s.cling();
                truck.attachToSurface(s.a.east(),UP,90,100,true);
                truck.setPos(Vec3.atCenterOf(s.a.east()).add(0,.52,0));
                h.assertTrue(SurfaceMotion.trace(s.level,s.player,s.a,UP,step).blocked(),"A dash crossed a loose edge");
                h.assertTrue(SurfaceMotion.trace(s.level,truck,s.a.east(),UP,step.scale(-1)).blocked(),"The other bank remained open");
                h.assertFalse(SurfaceMotion.canMount(s.player,truck),"A rider could mount across the cut");
                s.aim(s.a,UP);
                h.assertTrue(ConceptRules.apply(ConceptRules.block(s.player,s.a),ticket) && ticket.isEmpty(),"Could not mend the cut");
                s.cling();
                h.assertFalse(SurfaceMotion.trace(s.level,s.player,s.a,UP,step).blocked(),"One lane blocked a player");
                h.assertTrue(SurfaceMotion.trace(s.level,truck,s.a.east(),UP,step.scale(-1)).blocked(),"One lane fit a truck");
                s.level.setBlockAndUpdate(s.a.south(),Blocks.STONE.defaultBlockState());
                s.level.setBlockAndUpdate(s.a.east().south(),Blocks.STONE.defaultBlockState());
                h.assertFalse(SurfaceMotion.trace(s.level,truck,s.a.east(),UP,step.scale(-1)).blocked(),"Two lanes blocked a truck");
            } finally {
                truck.discard();
                s.level.removeBlock(s.a.east(),false);
                s.level.removeBlock(s.a.south(),false);
                s.level.removeBlock(s.a.east().south(),false);
                s.clean();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=90)
    public static void crossFloorToWallAndReturnAfterCooldown(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            s.join();
            var restored=SurfaceSeams.Ledger.load(SurfaceSeams.ledger(s.level).save(new CompoundTag()));
            h.assertTrue(restored.paired(s.a,UP,EAST) && restored.paired(s.b,NORTH,EAST),"Ledger lost the reverse exit");
            s.cling();
            Flat2dPhysicsHandler.handleClientInput(s.player,new Flat2dInputPacket(Flat2dInputPacket.Action.SURFACE_MOVE,
                    UP.get3DDataValue(),s.a,1,0,0,0,1,-90));
            h.assertTrue(s.cap.getAttachedBlockPos().equals(s.b) && s.cap.getAttachedFace()==NORTH
                    && s.level.noCollision(s.player),"A normal movement packet did not enter the wall seam");
            s.player.setPos(s.b.getX()+.88,s.player.getY(),s.player.getZ());
            h.assertFalse(s.east(s.b,NORTH),"No cooldown between the two exits");
            h.runAfterDelay(12,()->{
                h.assertTrue(s.east(s.b,NORTH) && s.cap.getAttachedBlockPos().equals(s.a)
                        && s.cap.getAttachedFace()==UP,"Reverse route was not usable");
                s.clean();
                h.succeed();
            });
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=80)
    public static void recuttingDetachesBothEndsAndReissueInvalidatesOldPaper(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            s.join();
            ItemStack old=s.cut();
            var data=SurfaceSeams.ledger(s.level);
            h.assertFalse(data.paired(s.a,UP,EAST) || data.paired(s.b,NORTH,EAST),"The remote seam was orphaned");
            ItemStack fresh=s.cut();
            h.assertFalse(ConceptRules.apply(ConceptRules.block(s.player,s.a),old),"An old copy undid a re-cut");
            h.assertTrue(ConceptRules.apply(ConceptRules.block(s.player,s.a),fresh) && fresh.isEmpty(),"Original edge did not restore");
            s.clean();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=80)
    public static void blockedExitPausesAndBreakingAnchorRetiresBothEnds(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            s.join();
            s.cling();
            s.level.setBlockAndUpdate(s.b.north(),Blocks.STONE.defaultBlockState());
            h.assertFalse(s.east(s.a,UP),"A sealed destination swallowed the player");
            s.level.removeBlock(s.b.north(),false);
            Vec3 west=EASTWARD.scale(-1);
            h.assertFalse(SurfaceSeams.cross(s.player,s.cap,s.a,UP,west,s.player.position().add(west)),
                    "Moving away from the edge crossed it");
            s.level.removeBlock(s.b,false);
            h.assertFalse(s.east(s.a,UP) || SurfaceSeams.ledger(s.level).paired(s.a,UP,EAST),
                    "A destroyed anchor left a live exit");
            s.level.setBlockAndUpdate(s.b,Blocks.IRON_BLOCK.defaultBlockState());
            h.assertFalse(s.east(s.a,UP),"Replacing the block resurrected the seam");
            s.clean();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=80)
    public static void mountedDayunKeepsItsPassengerAndRodeoProgress(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            s.join();
            var truck=ModEntities.DAYUN_FLAT.get().create(s.level);
            truck.attachToSurface(s.a,UP,-90,57,false);
            truck.setPos(s.a.getX()+.87,s.a.getY()+1.02,s.a.getZ()+.5);
            s.cap.set2d(true);
            s.player.refreshDimensions();
            s.player.startRiding(truck,true);
            try {
                h.assertTrue(SurfaceSeams.crossTruck(s.level,truck,EASTWARD,truck.position().add(EASTWARD)),
                        "A mounted truck failed to use the stitch");
                h.assertTrue(truck.getSupportPos().equals(s.b) && truck.getAttachedFace()==NORTH
                        && truck.getTameProgress()==57 && !truck.isTamed() && s.player.getVehicle()==truck
                        && truck.distanceToSqr(s.player)<3 && s.level.noCollision(s.player),
                        "Crossing changed rodeo progress, lost the passenger or clipped the rider");
                h.assertFalse(truck.trySealIntoBox(s.player,new ItemStack(ModItems.CONTAINMENT_BOX.get())),
                        "Crossing bypassed the taming requirement");
            } finally {
                truck.ejectPassengers();
                truck.discard();
            }
            // A fresh vehicle approaches from the wall. Players have a negative vanilla riding offset.
            var returning=ModEntities.DAYUN_FLAT.get().create(s.level);
            returning.attachToSurface(s.b,NORTH,-90,100,true);
            returning.setPos(s.b.getX()+.87,s.b.getY()+.4,s.b.getZ()-.24);
            s.player.startRiding(returning,true);
            try {
                h.assertTrue(SurfaceSeams.crossTruck(s.level,returning,EASTWARD,returning.position().add(EASTWARD))
                        && returning.getSupportPos().equals(s.a) && returning.getAttachedFace()==UP
                        && returning.isTamed() && s.player.getVehicle()==returning
                        && s.player.getY()>s.a.getY()+1 && s.level.noCollision(s.player),
                        "Returning to a floor embedded the rider or lost the tamed state");
            } finally {
                returning.ejectPassengers();
                returning.discard();
                s.clean();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=80)
    public static void restrictedPlayerAndSpyglassCannotPlaceASeam(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            ItemStack sheet=s.cut();
            s.aim(s.b,NORTH);
            s.player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.SPYGLASS));
            h.assertFalse(ConceptRules.apply(ConceptRules.block(s.player,s.b),sheet) || sheet.isEmpty(),
                    "Offhand seam stole the spyglass interaction");
            s.player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            s.player.getAbilities().mayBuild=false;
            h.assertFalse(ConceptRules.apply(ConceptRules.block(s.player,s.b),sheet) || sheet.isEmpty(),
                    "A restricted player could stitch terrain");
            s.clean();
            h.succeed();
        });
    }
}
