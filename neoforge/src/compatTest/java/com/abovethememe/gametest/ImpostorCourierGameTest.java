package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.impostor.ImpostorCourier;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImpostorCourierGameTest {
    private record Scene(ServerPlayer owner, ImpostorEntity witness) {
        ItemEntity drop(ItemStack stack) {
            var spot = witness.position().add(0,0.2,1.15);
            var drop = new ItemEntity(owner.level(),spot.x,spot.y,spot.z,stack,0,0,0);
            drop.setThrower(owner);
            return drop;
        }

        boolean toss(ItemEntity item) {
            // Same order as CommonHooks.onPlayerTossEvent. Pickup delay is tested separately.
            return !Port.post(NeoForge.EVENT_BUS, new ItemTossEvent(item,owner)) && owner.level().addFreshEntity(item);
        }

        boolean step() {
            return ImpostorCourier.tick(owner.serverLevel(),witness,owner);
        }
    }

    private static Scene setup(GameTestHelper h) {
        var level = h.getLevel();
        Vec3 spot = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,3,4)));
        // A disconnected-from-network ServerPlayer fixture avoids registering a second online
        // player globally in tests. Automation using Forge FakePlayer must not qualify in game.
        var owner = new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),"CourierQA"),net.minecraft.server.level.ClientInformation.createDefault());
        owner.moveTo(spot.x,spot.y,spot.z+1.8,180,0);
        var witness = ModEntities.IMPOSTOR.get().create(level);
        witness.setMimicIdentity(UUID.randomUUID(),"TeamMate",ItemStack.EMPTY);
        witness.setBehaviorMode(ImpostorEntity.BehaviorMode.MIMIC_PLAYER);
        witness.moveTo(spot.x,spot.y,spot.z,0,0);
        witness.setYHeadRot(0);
        h.assertTrue(level.addFreshEntity(witness),"Could not add a witness");
        return new Scene(owner,witness);
    }

    @GameTest(template="arena",batch="impostor_courier",timeoutTicks=100)
    public static void originalDropReturnedOnceAfterPickupDelay(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var scene = setup(h);
            var drop = scene.drop(new ItemStack(Items.IRON_PICKAXE));
            drop.getItem().setDamageValue(11);
            drop.setPickUpDelay(40);
            var origin = drop.position();
            h.assertTrue(scene.toss(drop) && scene.step() && origin.equals(drop.position()) && drop.hasPickUpDelay(),
                    "An observed throw should catch attention without bypassing pickup delay");
            drop.setNoPickUpDelay();
            for (int i=0; i<7; i++) h.assertTrue(scene.step(),"Released the task early at step "+i);
            h.assertTrue(!scene.step() && drop.getY() > origin.y && drop.getDeltaMovement().z > 0,
                    "The original pickaxe should be lifted, then thrown toward its owner");
            h.assertTrue(h.getLevel().getEntity(drop.getUUID()) == drop && drop.getItem().getDamageValue()==11
                            && scene.owner.getInventory().isEmpty() && scene.witness.getMainHandItem().isEmpty()
                            && h.getLevel().getEntitiesOfClass(ItemEntity.class,drop.getBoundingBox().inflate(3),
                                    item -> item.getItem().is(Items.IRON_PICKAXE)).size()==1,
                    "Returning a tool must not replace, clone or equip it");
            scene.witness.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="impostor_courier",timeoutTicks=100)
    public static void skipPrivateEditedUnlistedAndUnwitnessedDrops(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var scene = setup(h);
            var privateDrop = scene.drop(new ItemStack(Items.BREAD));
            privateDrop.setTarget(UUID.randomUUID());
            var marked = scene.drop(new ItemStack(Items.APPLE));
            StackData.getOrCreateTag(marked.getItem()).putBoolean("special",true);
            var unlisted = scene.drop(new ItemStack(Items.DIAMOND));
            var ordinaryLoot = scene.drop(new ItemStack(Items.COBBLESTONE));
            h.assertTrue(h.getLevel().addFreshEntity(ordinaryLoot) && !scene.step(),"Unwitnessed loot was taken");
            for (var item : new ItemEntity[]{privateDrop,marked,unlisted}) {
                h.assertTrue(scene.toss(item) && !scene.step() && item.isAlive(),"Touched a protected or modified item");
            }
            BlockPos wall = scene.witness.blockPosition().south();
            for (int i=0;i<3;i++) h.getLevel().setBlockAndUpdate(wall.above(i),Blocks.STONE.defaultBlockState());
            scene.owner.setPos(scene.owner.position().add(0,0,1));
            var hidden = scene.drop(new ItemStack(Items.TORCH));
            hidden.setPos(scene.owner.position().add(0,0.2,-0.1));
            h.assertTrue(scene.toss(hidden) && !scene.step(),"The witness saw a throw through a wall");
            scene.witness.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="impostor_courier",timeoutTicks=100)
    public static void abandonChangedStacksAndLeaveNoInventoryOnContainment(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var scene = setup(h);
            var stack = scene.drop(new ItemStack(Items.IRON_INGOT,3));
            h.assertTrue(scene.toss(stack) && scene.step(),"Delivery did not start");
            stack.getItem().grow(2);
            h.assertTrue(!scene.step() && stack.isAlive() && stack.getItem().getCount()==5,
                    "A merged drop must stay untouched");
            var bread = scene.drop(new ItemStack(Items.BREAD,4));
            h.assertTrue(scene.toss(bread) && scene.step(),"Second delivery did not start");
            scene.witness.startSelfContainWalk(scene.witness.blockPosition());
            scene.witness.discard();
            h.assertTrue(!scene.step() && h.getLevel().getEntity(bread.getUUID())==bread
                            && bread.getItem().getCount()==4 && !bread.isNoGravity() && !bread.hasPickUpDelay(),
                    "Containment duplicated, deleted, suspended or locked the original stack");
            h.succeed();
        });
    }
}
