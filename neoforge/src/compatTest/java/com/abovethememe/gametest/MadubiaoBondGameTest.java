package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.madubiao.BadgeTransfer;
import com.abovethememe.core.madubiao.EquineMemory;
import com.abovethememe.core.madubiao.MadubiaoManager;
import com.abovethememe.item.MadubiaoBadgeItem;
import com.abovethememe.world.MadubiaoWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.NativeMobMechanicEngine.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MadubiaoBondGameTest {
    private static final String BATCH="madubiao_bonds";

    private static <T extends Mob> T mob(GameTestHelper h,EntityType<T> type,double offset) {
        var e=type.create(h.getLevel());
        var at=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,3,5)));
        e.moveTo(at.x+offset,at.y,at.z,0,0);
        e.setNoAi(true);
        h.assertTrue(h.getLevel().addFreshEntity(e),"Failed to add test entity");
        return e;
    }

    private static void isolated(GameTestHelper h,Runnable body) {
        CarrierArena.whenTracking(h,()->{
            var world=MadubiaoWorldData.get(h.getLevel().getServer());
            var prior=MadubiaoWorldData.load(world.save(new CompoundTag(),com.abovethememe.port.Port.registries()));
            try {
                world.setWandering(Long.MAX_VALUE);
                body.run();
            } finally {
                switch (prior.getState()) {
                    case CONTAINED -> world.setContained();
                    case HELD_AS_ITEM -> world.setHeldAsItem();
                    case WANDERING -> world.setWandering(prior.getNextSproutTick());
                    case ATTACHED_TO_HOST -> world.setAttachedToHost(prior.getHostUuid(),prior.getDimensionId(),prior.isHostPlayer(),
                            prior.hasLastKnownPos()?BlockPos.of(prior.getLastKnownPos()):null);
                }
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void ridingInterceptsTheLeadAndTouch(GameTestHelper h) {
        isolated(h,()->{
            var host=mob(h,EntityType.COW,0);
            var touch=mob(h,EntityType.SHEEP,.78);
            var leash=mob(h,EntityType.PIG,3);
            var mount=mob(h,EntityType.CHICKEN,-3);
            host.setLeashedTo(leash,false);
            var cap=MadubiaoCapabilityProvider.get(host).orElseThrow();
            cap.setHasBadge(true);
            MadubiaoManager.forceFinishTransformation(h.getLevel(),host,cap);
            h.assertTrue(cap.getMigrationDelayTicks()==80,"Missing four-second warning");
            BadgeTransfer.preview(h.getLevel(),host,80);
            h.assertTrue(mount.startRiding(host,true),"No rider");
            BadgeTransfer.preview(h.getLevel(),host,60);
            MadubiaoManager.migrateBadgeFrom(h.getLevel(),host,cap);
            h.assertTrue(MadubiaoCapabilityProvider.get(mount).orElseThrow().hasBadge()
                    && !MadubiaoCapabilityProvider.get(leash).orElseThrow().hasBadge()
                    && !MadubiaoCapabilityProvider.get(touch).orElseThrow().hasBadge()
                    && cap.isFullyTransformed() && !cap.hasBadge(),"Rider must intercept without restoring the old body");
            mount.discard(); leash.discard(); touch.discard(); host.discard();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void brokenLeadCannotRerollDuringCommitment(GameTestHelper h) {
        isolated(h,()->{
            var host=mob(h,EntityType.COW,0);
            var handler=mob(h,EntityType.SHEEP,3);
            var alternate=mob(h,EntityType.CHICKEN,1);
            var cap=MadubiaoCapabilityProvider.get(host).orElseThrow();
            cap.setHasBadge(true);
            cap.setFullyTransformed(true);
            host.setLeashedTo(handler,false);
            BadgeTransfer.preview(h.getLevel(),host,44);
            BadgeTransfer.preview(h.getLevel(),host,20);
            host.dropLeash(false,false);
            MadubiaoManager.migrateBadgeFrom(h.getLevel(),host,cap);
            h.assertTrue(MadubiaoWorldData.get(h.getLevel().getServer()).getState()==MadubiaoWorldData.AnomalyState.WANDERING
                    && !MadubiaoCapabilityProvider.get(handler).orElseThrow().hasBadge()
                    && !MadubiaoCapabilityProvider.get(alternate).orElseThrow().hasBadge(),"A broken lead must abort the committed route");
            handler.discard(); alternate.discard(); host.discard();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void shoulderContactWinsOverOtherCandidates(GameTestHelper h) {
        isolated(h,()->{
            var host=mob(h,EntityType.SHEEP,0);
            var touch=mob(h,EntityType.COW,.8);
            var other=mob(h,EntityType.PIG,3);
            var cap=MadubiaoCapabilityProvider.get(host).orElseThrow();
            cap.setHasBadge(true);
            cap.setFullyTransformed(true);
            h.assertTrue(BadgeTransfer.bond(host,touch)==BadgeTransfer.Bond.CONTACT,"Missing shoulder contact");
            BadgeTransfer.preview(h.getLevel(),host,80);
            MadubiaoManager.migrateBadgeFrom(h.getLevel(),host,cap);
            h.assertTrue(MadubiaoCapabilityProvider.get(touch).orElseThrow().hasBadge(),"Body contact was ignored");
            other.discard(); touch.discard(); host.discard();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void severingWingsAndClimbingReachesTheSaddle(GameTestHelper h) {
        isolated(h,()->{
            var rider=KnifeRuleGameTest.actor(h);
            var bee=mob(h,EntityType.BEE,0);
            var spider=mob(h,EntityType.SPIDER,2);
            spider.horizontalCollision=true;
            MadubiaoCapabilityProvider.get(bee).orElseThrow().setFullyTransformed(true);
            MadubiaoCapabilityProvider.get(spider).orElseThrow().setFullyTransformed(true);
            h.assertTrue(EquineMemory.ride(h.getLevel(),bee,rider,1,true,0)>0
                    && EquineMemory.ride(h.getLevel(),spider,rider,1,false,0)>0,"Lost wings or climbing");
            var sl=h.getLevel();
            var cap=SeveredCapabilityProvider.get(bee).orElseThrow();
            h.assertTrue(rider.startRiding(bee,true),"No live rider");
            rider.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DRAGON_BREATH));
            h.assertTrue(com.abovethememe.core.conceptknife.ModMechanicInspector.severBioPassive(sl,bee,cap,BIO_FLIGHT,rider),
                    "Could not cut real flight");
            SeveredCapabilityProvider.get(spider).orElseThrow().addSeveredKey("bio:"+BIO_WALL_CLIMB);
            h.assertTrue(EquineMemory.ride(sl,bee,rider,1,true,0)==0
                    && EquineMemory.ride(sl,spider,rider,1,false,0)==0,"A cut power still worked");
            var paper=net.minecraft.world.item.ItemStack.EMPTY;
            for(int i=1;i<36;i++) {
                var slot=rider.getInventory().getItem(i);
                if (BIO_FLIGHT.equals(com.abovethememe.core.conceptknife.ConceptRules.key(slot))) {
                    paper=slot;
                    break;
                }
            }
            h.assertTrue(!paper.isEmpty() && com.abovethememe.item.JsonTraitPaperItem.applyPaperPermanentlyToEntity(sl,bee,paper)!=null,
                    "Missing flight return paper");
            h.assertTrue(EquineMemory.ride(sl,bee,rider,1,true,0)>0 && rider.getVehicle()==bee
                    && rider.getMainHandItem().is(net.minecraft.world.item.Items.DRAGON_BREATH),"Missing restore or charged non-dragon");
            System.out.println("CARE_RIDE flight=1 cut=0 returned=1 seat=1 noDragonCost=0");
            rider.stopRiding();
            bee.discard(); spider.discard();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void startledEndermanCarriesRiderAndHonorsCooldown(GameTestHelper h) {
        isolated(h,()->{
            for(int x=1;x<=10;x++) for(int z=1;z<=10;z++) h.setBlock(x,2,z,Blocks.STONE);
            var host=mob(h,EntityType.ENDERMAN,0);
            MadubiaoCapabilityProvider.get(host).orElseThrow().setFullyTransformed(true);
            host.refreshDimensions();
            var rider=KnifeRuleGameTest.actor(h);
            rider.setYRot(0);
            var old=host.position();
            h.assertTrue(rider.startRiding(host,true),"No enderman rider");
            h.assertTrue(EquineMemory.blink(h.getLevel(),host,rider) && rider.getVehicle()==host
                    && old.distanceToSqr(host.position())>=9 && rider.position().distanceToSqr(host.position())<6,
                    "Blink did not land with the rider seated");
            h.assertTrue(!EquineMemory.blink(h.getLevel(),host,rider),"Cooldown ignored");
            rider.stopRiding(); host.discard();
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void changingSlotPreservesEmbeddingProgress(GameTestHelper h) {
        isolated(h,()->{
            var badge=MadubiaoBadgeItem.createFresh();
            var rider=KnifeRuleGameTest.actor(h);
            for (int n=1;n<=30;n++) {
                rider.tickCount=n;
                badge.getItem().inventoryTick(badge,h.getLevel(),rider,n%9,n<=12);
            }
            h.assertTrue(StackData.getOrCreateTag(badge).getInt(MadubiaoBadgeItem.TAG_EMBED_TICKS)==18,
                    "12 held ticks plus 18 backpack ticks should count as 18");
        });
    }
}
