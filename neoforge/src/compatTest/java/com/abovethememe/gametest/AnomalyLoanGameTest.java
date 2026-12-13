package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.anomaly.Loan;
import com.abovethememe.core.anomaly.Loan.Power;
import com.abovethememe.core.anomaly.Reliquary;
import com.abovethememe.core.anomaly.SeedReturn;
import com.abovethememe.core.authorbrush.AuthorEntityProfileManager;
import com.abovethememe.core.authorbrush.AuthorRollbackManager;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.EnumMap;
import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AnomalyLoanGameTest {
    private static final class Lab implements AutoCloseable {
        final GameTestHelper h;
        final ServerLevel sl;
        final ServerPlayer p;
        final EnumMap<Power,ItemStack> boxes=new EnumMap<>(Power.class);
        Lab(GameTestHelper h) {
            this.h=h;
            sl=h.getLevel();
            p=actor(h);
            for (Power power:Power.values()) {
                var box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
                switch (power) {
                    case JUDGE -> ContainmentBoxItem.sealKindnessSword(box);
                    case RIDE -> ContainmentBoxItem.sealMadubiao(box);
                    case ROOT -> ContainmentBoxItem.sealBitterPotato(box,2);
                    case FLAT -> ContainmentBoxItem.sealDayun(box);
                    case PULSE -> com.abovethememe.core.aimu.AimuTattoo.seal(box,new ItemStack(ModItems.AIMU_TATTOO.get()));
                    case COPY -> ContainmentBoxItem.sealImpostor(box,5);
                }
                boxes.put(power,box);
            }
        }

        ItemStack cut(ItemStack source,Power power) {
            p.setItemInHand(InteractionHand.OFF_HAND,source);
            return take(h,ConceptRules.item(p,MODE_OFFHAND_ITEM,source),"anomaly:"+power.seal);
        }
        ItemStack borrow(Power power) {
            var box=boxes.get(power);
            var paper=cut(box,power);
            h.assertTrue(Loan.lent(box) && ContainmentBoxItem.isSealed(box),"Loan opened the seal");
            return paper;
        }
        boolean give(ItemStack target,ItemStack paper) {
            p.setItemInHand(InteractionHand.OFF_HAND,target);
            return ConceptRules.apply(ConceptRules.item(p,MODE_OFFHAND_ITEM,target),paper);
        }
        BlockPos plant() {
            var at=h.absolutePos(new BlockPos(8,2,5));
            sl.setBlockAndUpdate(at.below(),Blocks.FARMLAND.defaultBlockState());
            sl.setBlockAndUpdate(at,Blocks.POTATOES.defaultBlockState());
            return at;
        }
        ItemEntity drop(ItemStack stack) {
            var item=new ItemEntity(sl,p.getX(),p.getY()+.1,p.getZ(),stack,0,0,0);
            h.assertTrue(sl.addFreshEntity(item),"Missing loaned item");
            p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            return item;
        }
        @Override public void close() { boxes.values().forEach(box->Loan.recall(sl,box)); }
    }

    @GameTest(template="arena",batch="anomaly_apple",timeoutTicks=100)
    public static void oneAppleSixLoansAndIndependentRecall(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            try (var lab=new Lab(h)) {
                var apple=new ItemStack(Items.APPLE);
                for (var power:Power.values()) {
                    var paper=lab.borrow(power);
                    var copy=paper.copy();
                    h.assertFalse(lab.give(new ItemStack(Items.APPLE,2),paper) || paper.isEmpty(),"Stack accepted a loan");
                    h.assertTrue(lab.give(apple,paper) && paper.isEmpty(),"Failed "+power);
                    h.assertFalse(lab.give(new ItemStack(Items.CARROT),copy),"Copied paper replay "+power);
                }
                apple=StackData.load(StackData.serializeNBT(apple));
                for (var power:Power.values()) h.assertTrue(Loan.active(lab.sl,apple,power),"Lost "+power+" after save");
                var sheep=h.spawnWithNoFreeWill(EntityType.SHEEP,7,2,4);
                sheep.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOOK));
                SinScoreTracker.addSin(sheep,1_000_000);
                var item=lab.drop(apple);
                try {
                    item.tickCount=20;
                    Reliquary.drift(item,lab.sl);
                    var actual=item.getItem();
                    var tag=StackData.getOrCreateTag(actual);
                    h.assertTrue(actual.is(Items.APPLE) && tag.getInt("abovethememe:borrowed_look")==Item.getId(Items.BOOK)
                            && tag.getBoolean("abovethememe:borrowed_thin"),"Lost appearance or identity");
                    h.assertTrue(item.getDeltaMovement().horizontalDistance()>.35 && Reliquary.worst(item)==sheep,
                            "Judgment or two-dimensional movement failed");
                    var box=lab.boxes.get(Power.COPY);
                    lab.p.setShiftKeyDown(true);
                    h.assertTrue(Loan.intercept(lab.p,box) && !Loan.lent(box)
                            && ContainmentBoxItem.getSealedImpostorCount(box)==5,"Recall broke containment");
                    item.tickCount=40;
                    Reliquary.drift(item,lab.sl);
                    h.assertFalse(Loan.has(item.getItem(),Power.COPY)
                            || StackData.getOrCreateTag(item.getItem()).contains("abovethememe:borrowed_look"),"Stale disguise remained");
                    h.assertTrue(Loan.active(lab.sl,item.getItem(),Power.FLAT),"Recall erased another loan");
                } finally { item.discard(); sheep.discard(); }
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="anomaly_relay",timeoutTicks=100)
    public static void relayFromFoodToHostAndBackToOriginalSeal(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            try (var lab=new Lab(h)) {
                var bread=new ItemStack(Items.BREAD);
                var box=lab.boxes.get(Power.ROOT);
                h.assertTrue(lab.give(bread,lab.borrow(Power.ROOT)),"Missing food carrier");
                var old=bread.copy();
                var paper=lab.cut(bread,Power.ROOT);
                h.assertFalse(Loan.has(bread,Power.ROOT) || Loan.active(lab.sl,old,Power.ROOT),"Old carrier still works");
                var user=ConceptRules.self(lab.p);
                h.assertTrue(ConceptRules.apply(user,paper) && Loan.rooted(lab.sl,lab.p),"Root failed to reach player");
                var returned=take(h,user,"anomaly:"+Power.ROOT.seal);
                h.assertFalse(Loan.rooted(lab.sl,lab.p) || lab.give(lab.boxes.get(Power.JUDGE),returned),"Mismatched seal accepted");
                h.assertTrue(lab.give(box,returned) && !Loan.lent(box)
                        && ContainmentBoxItem.getSealedBitterCookStage(box)==2,"Failed to preserve cooking stage");
                var lost=lab.borrow(Power.ROOT);
                Loan.recall(lab.sl,box);
                h.assertFalse(lab.give(bread,lost),"A recalled paper still worked");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="anomaly_duplicate",timeoutTicks=100)
    public static void secondBoxCannotReplaceAnOutstandingLoan(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            try (var lab=new Lab(h)) {
                var power=Power.COPY;
                var original=lab.boxes.get(power);
                // A second copy was already in circulation before the first loan.
                var other=StackData.load(StackData.serializeNBT(original));
                var loan=lab.borrow(power);
                try {
                    lab.p.setItemInHand(InteractionHand.OFF_HAND,other);
                    var focus=ConceptRules.item(lab.p,MODE_OFFHAND_ITEM,other);
                    h.assertFalse(ConceptRules.entries(focus).stream()
                            .anyMatch(row->row.keyId().equals("anomaly:"+power.seal) && !row.severed()),
                            "Duplicate seal still offered the same loan");
                    h.assertTrue(new Loan().cut(focus,power.seal).isEmpty() && !Loan.lent(other),
                            "A stale selection replaced the original loan");
                    other.use(lab.sl,lab.p,InteractionHand.OFF_HAND);
                    h.assertTrue(ContainmentBoxItem.isSealed(other),"Duplicate box could release a borrowed seal");
                    ContainmentBoxItem.handleSealedBoxDestroyed(lab.sl,other,lab.p.blockPosition());
                    var apple=new ItemStack(Items.APPLE);
                    h.assertTrue(Loan.lent(original) && lab.give(apple,loan) && Loan.active(lab.sl,apple,power),
                            "The duplicate invalidated the original ticket");
                    Loan.recall(lab.sl,original);
                    h.assertFalse(Loan.active(lab.sl,apple,power),"Original seal lost recall authority");
                } finally { Loan.recall(lab.sl,other); }
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="anomaly_recall",timeoutTicks=100)
    public static void holdingSneakUseThroughRecallCannotOpenTheBox(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            try (var lab=new Lab(h)) {
                var box=lab.boxes.get(Power.ROOT);
                var paper=lab.borrow(Power.ROOT);
                var p=lab.p;
                p.setItemInHand(InteractionHand.OFF_HAND,box);
                p.setShiftKeyDown(true);
                box.use(lab.sl,p,InteractionHand.OFF_HAND);
                h.assertTrue(!Loan.lent(box) && ContainmentBoxItem.isSealed(box),"First use failed to recall safely");
                int retries=0;
                for (int i=1;i<=60;i++) {
                    p.getCooldowns().tick();
                    Loan.releaseKey(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
                    if (i%4==0 && !p.getCooldowns().isOnCooldown(box.getItem())) {
                        retries++;
                        box.use(lab.sl,p,InteractionHand.OFF_HAND);
                        h.assertTrue(ContainmentBoxItem.isSealed(box)
                                && ContainmentBoxItem.getSealedBitterCookStage(box)==2,"Held use released the anomaly");
                    }
                }
                h.assertTrue(retries>=2,"No repeated use after the initial cooldown");
                p.setShiftKeyDown(false);
                Loan.releaseKey(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
                p.setShiftKeyDown(true);
                h.assertFalse(Loan.intercept(p,box),"A fresh sneak gesture remained blocked");
                h.assertFalse(lab.give(new ItemStack(Items.APPLE),paper),"Recall left its paper valid");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="anomaly_frame",timeoutTicks=100)
    public static void framedSealRotatesTowardStrongerAnalogOutputOnlyWhileHome(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            try (var lab=new Lab(h)) {
                BlockPos pos=h.absolutePos(new BlockPos(4,3,4));
                lab.sl.setBlockAndUpdate(pos.north(),Blocks.STONE.defaultBlockState());
                var frame=new ItemFrame(lab.sl,pos,Direction.SOUTH);
                var box=lab.boxes.get(Power.RIDE);
                frame.setItem(box);
                var rider=h.spawnWithNoFreeWill(EntityType.CHICKEN,4,2,6);
                var mount=h.spawnWithNoFreeWill(EntityType.PIG,4,2,6);
                try {
                    h.assertTrue(rider.startRiding(mount,true),"Failed to mount");
                    Reliquary.update(frame);
                    int near=frame.getAnalogOutput();
                    h.assertTrue(near>=6,"Expected strong signal from nearby rider");
                    mount.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(10,2,10))));
                    rider.moveTo(mount.position());
                    Reliquary.update(frame);
                    h.assertTrue(frame.getAnalogOutput()<near && frame.getAnalogOutput()>1,"No distance falloff");
                    lab.borrow(Power.RIDE);
                    frame.setItem(box);
                    Reliquary.update(frame);
                    h.assertTrue(frame.getAnalogOutput()==1,"Lent seal still reported an anomaly");
                } finally { rider.discard(); mount.discard(); frame.discard(); }
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="anomaly_bud",timeoutTicks=100)
    public static void lastBreathMovesSamePlayerAndHarvestRipensOnlyOnce(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            try (var lab=new Lab(h)) {
                var crop=lab.plant();
                var host=lab.p;
                h.assertTrue(ConceptRules.apply(ConceptRules.self(host),lab.borrow(Power.ROOT)),"Cannot borrow root");
                host.setHealth(0);
                var event=new LivingDeathEvent(host,lab.sl.damageSources().fall());
                SeedReturn.death(event);
                h.assertTrue(event.isCanceled() && host.getHealth()==1 && crop.equals(host.blockPosition())
                        && !Loan.rooted(lab.sl,host) && lab.sl.getBlockState(crop).is(Blocks.POTATOES),"Root failed to save player");
                var tick=new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(host);
                SeedReturn.sprout(tick);
                h.assertTrue(host.getHealth()==1,"Instant healing without harvest");
                lab.sl.destroyBlock(crop,false);
                SeedReturn.sprout(tick);
                SeedReturn.sprout(tick);
                h.assertTrue(host.getHealth()==1+host.getMaxHealth()*.5f,"Harvest did not heal exactly once");
                var second=new LivingDeathEvent(host,lab.sl.damageSources().fall());
                SeedReturn.death(second);
                h.assertFalse(second.isCanceled(),"A spent root rescued twice");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="anomaly_death",timeoutTicks=100)
    public static void onlyTheActualDeathAwardsAChestAndCreatesARollbackRecord(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            try (var lab=new Lab(h)) {
                var crop=lab.plant();
                var host=h.spawnWithNoFreeWill(EntityType.PIG,6,2,4);
                var origin=host.blockPosition();
                var initial=lab.sl.getBlockState(origin);
                var name="Root-"+host.getUUID();
                try {
                    AuthorEntityProfileManager.applyProfile(host,"DEFAULT","","","spawn_chest",name,null);
                    h.assertTrue(ConceptRules.apply(ConceptRules.entity(lab.p,host),lab.borrow(Power.ROOT)),
                            "Pig could not borrow a root");
                    // Real damage must pass through the Forge death handlers in their registered order.
                    host.hurt(lab.sl.damageSources().generic(),100);
                    h.assertTrue(host.isAlive() && host.getHealth()==1 && host.blockPosition().equals(crop)
                            && lab.sl.getEntity(host.getUUID())==host && !Loan.rooted(lab.sl,host),"Pig did not survive in place of a copy");
                    h.assertTrue(lab.sl.getBlockState(origin).equals(initial) && lab.sl.getBlockState(crop).is(Blocks.POTATOES),
                            "Death reward appeared for the survivor");
                    h.assertTrue(AuthorRollbackManager.getRecentDeathsSnapshot().stream().noneMatch(r->name.equals(r.displayName)),
                            "Surviving pig could be resurrected a second time");

                    host.moveTo(Vec3.atBottomCenterOf(origin));
                    host.invulnerableTime=0;
                    host.hurt(lab.sl.damageSources().generic(),100);
                    h.assertTrue(host.isDeadOrDying() && lab.sl.getBlockEntity(origin) instanceof ChestBlockEntity chest
                            && chest.getItem(13).is(Items.DIAMOND) && chest.getItem(13).getCount()==3,
                            "Actual death failed to grant the configured reward");
                    h.assertTrue(AuthorRollbackManager.getRecentDeathsSnapshot().stream()
                            .filter(r->name.equals(r.displayName)).count()==1,"Expected just one actual death record");
                } finally {
                    host.discard();
                    if (lab.sl.getBlockEntity(origin) instanceof ChestBlockEntity chest) chest.clearContent();
                    lab.sl.setBlockAndUpdate(origin,initial);
                }
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="anomaly_burn",timeoutTicks=100)
    public static void fireReplantsTheOriginalItemWithoutDuplication(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            try (var lab=new Lab(h)) {
                var crop=lab.plant();
                var apple=new ItemStack(Items.APPLE);
                h.assertTrue(lab.give(apple,lab.borrow(Power.ROOT)),"No root on apple");
                var item=lab.drop(apple);
                try {
                    item.igniteForSeconds(4);
                    item.hurt(lab.sl.damageSources().inFire(),10);
                    h.assertTrue(!item.isRemoved() && lab.sl.getEntity(item.getUUID())==item
                            && item.blockPosition().equals(crop) && !item.isOnFire() && item.getItem().is(Items.APPLE)
                            && item.getItem().getCount()==1 && !Loan.active(lab.sl,item.getItem(),Power.ROOT),"Fire did not replant original");
                    item.hurt(lab.sl.damageSources().inFire(),10);
                    h.assertTrue(item.isRemoved(),"Spent loan protected the item a second time");
                } finally { item.discard(); }
            }
            h.succeed();
        });
    }
}
