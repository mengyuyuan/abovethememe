package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.aimu.AimuTattoo;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.AimuPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AimuTattooGameTest {
    private static final String NEXT = "abovethememe:aimu_next";

    private static final class Witness extends FakePlayer {
        int heard;
        String line;
        boolean submerged;

        Witness(GameTestHelper h, String name, int x, int z) {
            super(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
            setGameMode(GameType.SURVIVAL);
            moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x, 2, z))));
            setDeltaMovement(Vec3.ZERO);
            setOnGround(true);
        }

        @Override public void sendSystemMessage(Component message) {
            if (message.toString().contains("abovethememe.aimu.ask_")) {
                heard++;
                line = message.getString();
            }
        }

        @Override public boolean isUnderWater() { return submerged; }
        void tickTattoo() { AimuTattoo.tick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(this)); }
    }

    private static ItemStack patch() { return new ItemStack(ModItems.AIMU_TATTOO.get()); }

    @GameTest(template="arena", batch="aimu_wear", timeoutTicks=120)
    public static void nearbyDialogueStaysLocalAndNeverTurnsTheCamera(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var sl = h.getLevel();
            var actor = new Witness(h, "InkActor", 4, 4);
            var peer = new Witness(h, "InkPeer", 6, 4);
            var listener = new Witness(h, "InkGuest", 4, 7);
            var distant = new Witness(h, "InkFar", 4, 19);
            var group = List.of(actor, peer, listener, distant);
            sl.players().addAll(group);
            try {
                actor.setYRot(-47);
                actor.setXRot(23);
                h.assertTrue(AimuTattoo.wear(actor, actor, patch()), "Could not attach");
                actor.tickTattoo();
                h.assertTrue(actor.heard == 0, "No initial quiet period");
                actor.getPersistentData().putLong(NEXT, 0L);
                actor.tickTattoo();
                h.assertTrue(actor.heard == 1 && peer.heard == 1 && listener.heard == 1
                        && distant.heard == 0, "Incorrect local audience");
                h.assertTrue(peer.line.startsWith("* InkActor") && actor.line.equals(peer.line),
                        "Lost speaker attribution or system marker: " + peer.line);
                h.assertTrue(actor.getYRot() == -47 && actor.getXRot() == 23, "Pose commandeered the camera");
                long delay = actor.getPersistentData().getLong(NEXT) - sl.getGameTime();
                h.assertTrue(delay >= 600 && delay <= 900, "Unexpected interval " + delay);
                actor.setShiftKeyDown(true);
                actor.tickTattoo();
                actor.setShiftKeyDown(false);
                h.assertFalse(AimuTattoo.invite(actor,peer), "Repeated dialogue");
                h.assertTrue(AimuTattoo.wear(listener, listener, patch()), "Could not attach a second tattoo");
                listener.getPersistentData().putLong(NEXT, 0L);
                h.assertFalse(AimuTattoo.invite(listener,actor), "Nearby wearers flooded the same listener");
            } finally {
                sl.players().removeAll(group);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="aimu_wear", timeoutTicks=120)
    public static void reachAndPeelingPreserveTheOriginal(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var a = new Witness(h, "Maker", 3, 4);
            var b = new Witness(h, "Wearer", 5, 4);
            var patch = StackData.setHoverName(patch(), Component.literal("Heart"));
            h.setBlock(new BlockPos(4,3,4),Blocks.STONE);
            h.assertFalse(AimuTattoo.wear(a,b,patch), "Reached through a wall");
            h.setBlock(new BlockPos(4,3,4),Blocks.AIR);
            h.assertTrue(AimuTattoo.wear(a,b,patch) && patch.isEmpty(), "Attachment failed");
            h.assertFalse(AimuTattoo.wear(a,b,patch()), "Stacked two marks on one forehead");
            ItemStack box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
            h.assertTrue(!b.isShiftKeyDown() && AimuTattoo.contain(a,b,box)
                    && !AimuTattoo.marked(b),"Direct peel failed");
            h.assertTrue(AimuTattoo.wear(a,b,AimuTattoo.unpack(box)),"Second attachment failed");
            box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
            b.setItemInHand(InteractionHand.MAIN_HAND,box);
            b.setShiftKeyDown(true);
            box.use(b.level(), b, InteractionHand.MAIN_HAND);
            h.assertTrue(ContainmentBoxItem.isSealed(box) && !AimuTattoo.marked(b), "Self removal failed");
            var restored = AimuTattoo.unpack(StackData.load(StackData.serializeNBT(box)));
            h.assertTrue(restored.getHoverName().getString().equals("Heart"), "Lost patch name in storage");
            h.assertTrue(AimuTattoo.wear(b,b,restored), "Cannot attach a recovered mark");
            b.submerged = true;
            for (int i=0; i<39; i++) b.tickTattoo();
            h.assertTrue(AimuTattoo.marked(b), "Water removal too early");
            b.tickTattoo();
            h.assertTrue(!AimuTattoo.marked(b) && b.getInventory().countItem(ModItems.AIMU_TATTOO.get()) == 1,
                    "Water failed to return exactly one patch");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="aimu_wear", timeoutTicks=120)
    public static void realDamageBuildsSpeedAndTakingItOffClearsTheBonus(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var owner = new Witness(h, "Herder", 4, 4);
            var cow = h.spawnWithNoFreeWill(EntityType.COW, 5, 2, 4);
            double speed = cow.getAttributeValue(Attributes.MOVEMENT_SPEED);
            float health = cow.getHealth();
            var hit = cow.damageSources().generic();
            h.assertTrue(AimuTattoo.wear(owner,cow,patch()), "Could not attach to cow");
            AimuTattoo.struck(new LivingDamageEvent.Pre(cow,new net.neoforged.neoforge.common.damagesource.DamageContainer(hit,0f)));
            h.assertTrue(AimuTattoo.beats(cow)==0, "Zero damage gained a beat");
            cow.hurt(hit,2f);
            AimuTattoo.struck(new LivingDamageEvent.Pre(cow,new net.neoforged.neoforge.common.damagesource.DamageContainer(hit,1f)));
            h.assertTrue(cow.getHealth() == health - 2 && AimuTattoo.beats(cow) == 1
                    && cow.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed, "Damage or pulse gating failed");
            h.assertTrue(AimuTattoo.contain(owner,cow,new ItemStack(ModItems.CONTAINMENT_BOX.get()))
                    && AimuTattoo.beats(cow) == 0 && cow.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed,
                    "Speed survived removal");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="aimu_wear", timeoutTicks=120)
    public static void sprintSpendsOneBeatAndHollowPacketsCannotAnimate(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var a = new Witness(h, "Runner", 4, 4);
            AimuTattoo.wear(a,a,patch());
            AimuTattoo.struck(new LivingDamageEvent.Pre(a,new net.neoforged.neoforge.common.damagesource.DamageContainer(a.damageSources().generic(),2f)));
            AimuTattoo.jump(new LivingEvent.LivingJumpEvent(a));
            h.assertTrue(AimuTattoo.beats(a) == 1, "Normal jump spent a beat");
            a.setSprinting(true);
            AimuTattoo.jump(new LivingEvent.LivingJumpEvent(a));
            h.assertTrue(AimuTattoo.beats(a) == 0 && a.getDeltaMovement().horizontalDistanceSqr() > 0,
                    "Missing sprint impulse");
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                var cue = new AimuPacket(a.getId(),a.getUUID(),true,true,9,true,70,460,true,3);
                AimuPacket.encode(cue,buf);
                h.assertTrue(cue.equals(AimuPacket.decode(buf)) && !buf.isReadable()
                        && cue.poseTicks()==50 && cue.beats()==3 && cue.poseYaw()==100, "Invalid animation packet");
                var hollow = new AimuPacket(a.getId(),a.getUUID(),true,true,1,false,50,Float.NaN,false);
                h.assertTrue(hollow.poseTicks()==0 && hollow.poseYaw()==0, "Hollow mark animated");
            } finally {
                buf.release();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="aimu_wear", timeoutTicks=120)
    public static void thePatchFollowsTheOriginalBodyOnly(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var source = new Witness(h, "Original", 4, 4);
            var copy = new Witness(h, "Second", 4, 6);
            var respawn = new Witness(h, "Reborn", 4, 7);
            h.assertTrue(AimuTattoo.wear(source,source,patch()), "No original");
            copy.getPersistentData().merge(source.getPersistentData().copy());
            h.assertFalse(AimuTattoo.marked(copy) || !AimuTattoo.worn(copy).isEmpty(), "Cloned a physical patch");
            AimuTattoo.struck(new LivingDamageEvent.Pre(copy,new net.neoforged.neoforge.common.damagesource.DamageContainer(copy.damageSources().generic(),1)));
            h.assertTrue(AimuTattoo.beats(copy)==0 && AimuTattoo.wear(copy,copy,patch()),
                    "Stale data blocked a new tattoo");
            respawn.setUUID(source.getUUID());
            AimuTattoo.clone(new PlayerEvent.Clone(respawn,source,true));
            h.assertTrue(AimuTattoo.marked(respawn), "Personal keep-inventory lost a worn patch");
            respawn.getPersistentData().getCompound("abovethememe:aimu_worn").putInt("count",0);
            h.assertFalse(AimuTattoo.marked(respawn), "An empty item record still granted a mark");
            h.assertTrue(AimuTattoo.marked(source), "Clone mutated the original");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="aimu_wear", timeoutTicks=120)
    public static void fullCreativeInventoryReturnsARealDropWithPickupProtection(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var a = new Witness(h, "Keeper", 4, 4);
            var b = new Witness(h, "Other", 6, 4);
            a.getAbilities().instabuild = true;
            for (int i=0; i<36; i++) a.getInventory().setItem(i,new ItemStack(Items.STONE,64));
            var patch = StackData.setHoverName(patch(), Component.literal("Stored"));
            AimuTattoo.returnPatch(a,patch);
            var items = h.getLevel().getEntitiesOfClass(ItemEntity.class, a.getBoundingBox().inflate(2),
                    item -> item.getItem().is(ModItems.AIMU_TATTOO.get()));
            h.assertTrue(items.size()==1 && "Stored".equals(items.get(0).getItem().getHoverName().getString()),
                    "Full creative inventory swallowed the original item");
            var drop = items.get(0);
            try {
                drop.setNoPickUpDelay();
                drop.setTarget(a.getUUID());
                h.assertTrue(AimuTattoo.canCollect(a,drop) && !AimuTattoo.canCollect(b,drop),
                        "Pickup ownership bypass");
                drop.setPickUpDelay(5);
                h.assertFalse(AimuTattoo.canCollect(a,drop), "Pickup delay bypass");
            } finally {
                drop.discard();
            }
            h.succeed();
        });
    }
}
