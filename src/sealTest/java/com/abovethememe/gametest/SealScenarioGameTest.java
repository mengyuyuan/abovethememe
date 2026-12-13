package com.abovethememe.gametest;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.aimu.AimuTattoo;
import com.abovethememe.core.anomaly.*;
import com.abovethememe.core.anomaly.Loan.Power;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.bitter.GriefRules;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;
import static net.minecraft.world.InteractionHand.*;
import static com.abovethememe.core.anomaly.Loan.Power.*;

final class SealScenarioGameTest {
    private final GameTestHelper h;
    private final ServerLevel sl;
    private final ServerPlayer user;
    private final BlockPos center;
    private final EnumMap<Power,ItemFrame> frames=new EnumMap<>(Power.class);
    private final List<Entity> actors=new ArrayList<>();

    SealScenarioGameTest(GameTestHelper h) {
        this.h=h;
        sl=h.getLevel();
        user=KnifeRuleGameTest.actor(h);
        user.getAbilities().mayBuild=true;
        center=h.absolutePos(new BlockPos(5,2,6)).atY(146);
        for (int x=-5;x<=5;x++) for (int z=-5;z<=4;z++)
            sl.setBlockAndUpdate(center.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        user.moveTo(Vec3.atBottomCenterOf(center.south()));
        user.getInventory().setItem(19,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
    }

    private void require(boolean ok,String msg) { h.assertTrue(ok,msg); }
    private void wield(ItemStack item) {
        user.setItemInHand(MAIN_HAND,item);
        user.setItemInHand(OFF_HAND,ItemStack.EMPTY);
    }
    private ItemStack lend(Power power) {
        var box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
        switch (power) {
            case COPY -> ContainmentBoxItem.sealImpostor(box,3);
            case JUDGE -> ContainmentBoxItem.sealKindnessSword(box);
            case PULSE -> require(AimuTattoo.seal(box,new ItemStack(ModItems.AIMU_TATTOO.get())),"Missing decal");
            case FLAT -> ContainmentBoxItem.sealDayun(box);
            case RIDE -> ContainmentBoxItem.sealMadubiao(box);
            case ROOT -> ContainmentBoxItem.sealBitterPotato(box,2);
        }
        wield(new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        user.setItemInHand(OFF_HAND,box);
        var paper=KnifeRuleGameTest.take(h,ConceptRules.item(user,MODE_OFFHAND_ITEM,box),"anomaly:"+power.seal);
        require(Loan.lent(box),"Box not locked");
        var pos=center.offset(frames.isEmpty()?-1:1,0,-2);
        sl.setBlockAndUpdate(pos.north(),Blocks.STONE.defaultBlockState());
        sl.setBlockAndUpdate(pos.north(2),Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING,Direction.SOUTH));
        var frame=new ItemFrame(sl,pos,Direction.SOUTH);
        frame.setItem(box);
        user.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        require(sl.addFreshEntity(frame),"Missing frame");
        frames.put(power,frame);
        Reliquary.update(frame);
        require(frame.getAnalogOutput()==1,"Adjacent storage armed itself");
        var egg=new ItemStack(ModItems.QUANTUM_EGG.get());
        require(!ConceptRules.apply(ConceptRules.item(user,MODE_OFFHAND_ITEM,egg),paper.copy()),"Egg accepted a loan");
        return paper;
    }
    private void give(ItemStack target,ItemStack paper) {
        var old=paper.copy();
        user.setItemInHand(OFF_HAND,target);
        require(ConceptRules.apply(ConceptRules.item(user,MODE_OFFHAND_ITEM,target),paper),"Cannot apply loan");
        user.setItemInHand(OFF_HAND,new ItemStack(Items.STICK));
        require(!ConceptRules.apply(ConceptRules.item(user,MODE_OFFHAND_ITEM,user.getOffhandItem()),old)
                && old.getCount()==1,"Copied loan worked");
        user.setItemInHand(OFF_HAND,ItemStack.EMPTY);
    }
    private void give(LivingEntity target,ItemStack paper) {
        require(ConceptRules.apply(ConceptRules.entity(user,target),paper),"Cannot loan to living host");
    }
    private boolean has(LivingEntity target,Power p) {
        return ConceptRules.entries(ConceptRules.entity(user,target)).stream().anyMatch(e->e.keyId().equals("anomaly:"+p.seal));
    }
    private void arm(Power a,Power b) {
        user.setShiftKeyDown(true);
        wield(new ItemStack(Items.COPPER_INGOT));
        user.getInventory().setItem(19,ItemStack.EMPTY);
        require(!SealLab.interact(user,frames.get(a)),"Viewer without knife started a trial");
        user.getInventory().setItem(19,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        require(SealLab.interact(user,frames.get(a)) && SealLab.interact(user,frames.get(b)),"Frame handshake failed");
        var fake=frames.get(a).getItem().copy();
        require(Loan.foreign(sl,fake),"Copied box was recognized as seated seal");
        Loan.recall(sl,fake);
        require(Loan.lent(frames.get(a).getItem()),"Copy removed the original loan");
        require(frames.get(a).getAnalogOutput()==4 && frames.get(b).getAnalogOutput()==4,"Missing warning signal");
        h.runAfterDelay(4,()->require(output(a)==4 && output(b)==4,"Actual comparators did not pulse "+output(a)+"/"+output(b)));
    }
    private int output(Power power) {
        var pos=center.offset(frames.get(power).getX()<center.getX()?-1:1,0,-4);
        return sl.getSignal(pos,Direction.SOUTH);
    }
    private void recall(Power power) {
        user.setShiftKeyDown(true);
        wield(ItemStack.EMPTY);
        var frame=frames.get(power);
        var replica=frame.getItem().copy();
        require(Loan.foreign(sl,replica),"Unlinked partner accepted a duplicate "+power);
        Loan.recall(sl,replica);
        require(!Loan.foreign(sl,frame.getItem()),"Actual frame lost recall "+power);
        require(SealLab.interact(user,frame) && !Loan.lent(frame.getItem())
                && ContainmentBoxItem.isSealed(frame.getItem()) && !SealLab.interact(user,frame),"Invalid recall");
    }
    private Mob mob(int x,int z) {
        Mob mob=EntityType.RAVAGER.create(sl);
        mob.setNoAi(true);
        mob.moveTo(Vec3.atBottomCenterOf(center.offset(x,0,z)));
        mob.setOnGround(true);
        mob.setPersistenceRequired();
        require(sl.addFreshEntity(mob),"Actor spawn failed");
        actors.add(mob);
        return mob;
    }

    void mirror() {
        var apple=new ItemStack(Items.APPLE);
        give(apple,lend(JUDGE));
        var peer=mob(1,0);
        peer.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOOK));
        var guilty=mob(-3,0);
        guilty.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.COAL));
        SinScoreTracker.addSin(guilty,1000000);
        var drop=new ItemEntity(sl,center.getX()+.5,center.getY()+.2,center.getZ()+.5,apple,0,0,0);
        require(sl.addFreshEntity(drop),"Drop missing");
        actors.add(drop);
        drop.tickCount=20;
        Reliquary.drift(drop,sl);
        require(drop.getDeltaMovement().x<0 && !SealLabGameTest.looksLike(drop.getItem(),Items.BOOK),"Judgment alone");
        give(drop.getItem(),lend(COPY));
        SealLab.thrown(drop,guilty);
        drop.setDeltaMovement(Vec3.ZERO);
        double sin=SinScoreTracker.getSinScore(peer);
        arm(JUDGE,COPY);
        h.runAfterDelay(16,()->{
            var pos=Vec3.atBottomCenterOf(center);
            drop.moveTo(pos);
            drop.tickCount=40;
            Reliquary.drift(drop,sl);
            require(SealLabGameTest.looksLike(drop.getItem(),Items.BOOK) && drop.getItem().is(Items.APPLE)
                    && drop.getDeltaMovement().x<0 && SinScoreTracker.getSinScore(peer)==sin,"Appearance changed responsibility");
            Reliquary.update(frames.get(COPY));
            require(frames.get(COPY).getAnalogOutput()==8,"No mirror signal");
            recall(COPY);
            drop.tickCount=60;
            Reliquary.drift(drop,sl);
            require(!SealLabGameTest.looksLike(drop.getItem(),Items.BOOK) && drop.getDeltaMovement().x<0,"Mask persisted after recall");
            recall(JUDGE);
            System.out.println("SEAL_MIRROR storage=1 warn=4 active=8 look=book actual=apple direction=west copiedSin=0 recall=judge");
            done();
        });
    }

    void trail() {
        var host=mob(-2,1);
        var next=mob(2,1);
        give(host,lend(RIDE));
        require(has(host,RIDE) && !has(host,FLAT),"Copper alone");
        give(host,lend(FLAT));
        arm(RIDE,FLAT);
        Flat2dCapabilityProvider.get(next).orElseThrow().set2d(true);
        h.runAfterDelay(50,()->{
            require(has(host,RIDE) && !has(next,RIDE) && !CopperTrail.path(sl,host,next).isEmpty(),"Unexpected first route");
            next.setOnGround(false);
            CopperTrail.tick(sl,host);
            next.setOnGround(true);
            require(has(host,RIDE) && !has(next,RIDE),"Jump did not cancel");
            for (int z=-5;z<=4;z++) sl.removeBlock(center.offset(0,-1,z),false);
            require(CopperTrail.path(sl,host,next).isEmpty(),"Trail crossed a trench");
            sl.setBlockAndUpdate(center.offset(0,-1,1),Blocks.STONE.defaultBlockState());
        });
        h.runAfterDelay(148,()->{
            require(!has(host,RIDE) && !has(host,FLAT) && has(next,RIDE) && has(next,FLAT),"Transfer lost or duplicated");
            recall(RIDE);
            require(has(next,FLAT) && !has(next,RIDE),"Recall removed independent flat");
            recall(FLAT);
            System.out.println("SEAL_TRACK trail=1 jump=0 gap=0 crossed=1 old=0 flatKept=1");
            done();
        });
    }

    void pulse() {
        var host=mob(0,1);
        var donor=mob(3,1);
        require(BitterPotatoManager.afflictEntity(sl,donor,28),"Grief donor");
        var grief=KnifeRuleGameTest.take(h,ConceptRules.entity(user,donor),"grief:heart");
        var floor=center.south().below();
        require(ConceptRules.apply(ConceptRules.block(user,floor),grief) && GriefRules.ground(sl,floor),"Floor not marked");
        give(host,lend(ROOT));
        require(Loan.rooted(sl,host) && !Loan.pulse(host),"Root alone");
        give(host,lend(PULSE));
        arm(ROOT,PULSE);
        for(int wait:new int[]{16,28,40,52}) h.runAfterDelay(wait,()->{
            host.invulnerableTime=0;
            require(host.hurt(sl.damageSources().generic(),1),"Failed hit");
            require(SealLab.stored(sl,host)==Math.min(3,(wait-4)/12) && AimuTattoo.beats(host)==0
                    && !AimuTattoo.marked(host),"Double payment at "+wait+" floor="+SealLab.stored(sl,host));
        });
        h.runAfterDelay(54,()->{
            for(int i=0;i<100;i++) Reliquary.update(frames.get(PULSE));
            require(SealLab.stored(sl,host)==3 && frames.get(PULSE).getAnalogOutput()==1,"Read amplified the charge");
            host.moveTo(Vec3.atBottomCenterOf(center.east(3)));
        });
        for (int wait:new int[]{61,73,85}) h.runAfterDelay(wait,()->{
            require(output(PULSE)==8 && output(ROOT)==8 && SealLab.stored(sl,host)==(85-wait)/12,
                    "Missing heartbeat "+wait+" output="+output(PULSE)+" pending="+SealLab.stored(sl,host));
        });
        h.runAfterDelay(100,()->{
            require(output(PULSE)==1 && SealLab.stored(sl,host)==0,"Self-sustaining heartbeat");
            recall(ROOT);
            require(!Loan.rooted(sl,host) && Loan.pulse(host),"Recall removed pulse");
            host.invulnerableTime=0;
            require(host.hurt(sl.damageSources().generic(),1) && AimuTattoo.beats(host)==1,"Independent pulse lost");
            recall(PULSE);
            require(!Loan.pulse(host) && !AimuTattoo.marked(host),"Loan created a tattoo");
            System.out.println("SEAL_HEART hits=4 body=0 floor=3 reads=100 beats=3 repeat=0 standalone=1 decal=0");
            done();
        });
    }

    void copyFirst() {
        var apple=new ItemStack(Items.APPLE);
        give(apple,lend(COPY));
        var guilty=mob(-1,0);
        var peer=mob(3,0);
        peer.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOOK));
        guilty.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.COAL));
        SinScoreTracker.addSin(guilty,1000000);
        var drop=new ItemEntity(sl,center.getX()+.5,center.getY()+.25,center.getZ()+.5,apple,0,0,0);
        require(sl.addFreshEntity(drop),"Copy drop");
        actors.add(drop);
        var board=sl.getScoreboard();
        var team=board.addPlayerTeam("lab"+guilty.getId());
        board.addPlayerToTeam(guilty.getStringUUID(),team);
        board.addPlayerToTeam(peer.getStringUUID(),team);
        require(guilty.isAlliedTo(peer),"Team fixture");
        SealLab.thrown(drop,guilty);
        drop.tickCount=20;
        Reliquary.drift(drop,sl);
        require(SealLabGameTest.looksLike(drop.getItem(),Items.COAL) && drop.getDeltaMovement().horizontalDistance()==0,"Only mirror");
        give(drop.getItem(),lend(JUDGE));
        drop.tickCount=40;
        Reliquary.drift(drop,sl);
        require(SealLabGameTest.looksLike(drop.getItem(),Items.COAL),"Unarmed box started experiment");
        arm(COPY,JUDGE);
        h.runAfterDelay(16,()->{
            drop.moveTo(Vec3.atBottomCenterOf(center));
            drop.tickCount=60;
            Reliquary.drift(drop,sl);
            var stranger=mob(1,0);
            stranger.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.STICK));
            drop.tickCount=80;
            Reliquary.drift(drop,sl);
            stranger.discard();
            require(SealLabGameTest.looksLike(drop.getItem(),Items.BOOK) && drop.getDeltaMovement().x<0,"Copied owner");
            peer.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.COAL));
            guilty.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOOK));
            drop.tickCount=80;
            Reliquary.drift(drop,sl);
            require(SealLabGameTest.looksLike(drop.getItem(),Items.COAL) && drop.getDeltaMovement().x<0,"Equipment changed judgment");
            recall(JUDGE);
            drop.setDeltaMovement(Vec3.ZERO);
            drop.tickCount=100;
            Reliquary.drift(drop,sl);
            require(SealLabGameTest.looksLike(drop.getItem(),Items.BOOK) && drop.getDeltaMovement().horizontalDistance()==0,
                    "Judgment recall did not leave ordinary mimic");
            recall(COPY);
            board.removePlayerTeam(team);
            System.out.println("SEAL_REVERSE mirror=near arm=peer team=1 stranger=0 swap=1 guilt=owner recall=near");
            done();
        });
    }

    void flatFirst() {
        var host=mob(-1,1);
        var other=mob(2,1);
        give(host,lend(FLAT));
        require(has(host,FLAT) && !has(host,RIDE),"Flat alone");
        give(host,lend(RIDE));
        arm(FLAT,RIDE);
        Flat2dCapabilityProvider.get(other).orElseThrow().set2d(true);
        h.runAfterDelay(44,()->{
            require(frames.get(FLAT).getAnalogOutput()==8 || output(FLAT)==8,"No advance signal");
            recall(FLAT);
            require(has(host,RIDE) && !has(host,FLAT),"Recall cleared ride");
        });
        h.runAfterDelay(75,()->{
            require(has(host,RIDE) && !has(other,RIDE),"Orphan trial completed");
            other.moveTo(host.position().add(1.85,0,0));
        });
        h.runAfterDelay(151,()->{
            require(has(other,RIDE) && !has(host,RIDE),"Independent contact migration failed");
            recall(RIDE);
            System.out.println("SEAL_REVERSE flat=1 recall=ride pending=0 contact=1");
            done();
        });
    }

    void beatFirst() {
        var host=mob(-2,1);
        var donor=mob(3,1);
        give(host,lend(PULSE));
        require(!Loan.rooted(sl,host) && Loan.pulse(host),"Beat alone");
        require(host.hurt(sl.damageSources().generic(),1) && AimuTattoo.beats(host)==1,"First independent beat");
        give(host,lend(ROOT));
        var floor=center.offset(-2,-1,1);
        require(BitterPotatoManager.afflictEntity(sl,donor,28),"No burden");
        var grief=KnifeRuleGameTest.take(h,ConceptRules.entity(user,donor),"grief:heart");
        require(ConceptRules.apply(ConceptRules.block(user,floor),grief),"No ground");
        arm(PULSE,ROOT);
        h.runAfterDelay(18,()->{
            host.invulnerableTime=0;
            require(host.hurt(sl.damageSources().generic(),1) && AimuTattoo.beats(host)==1
                    && SealLab.stored(sl,host)==1,"Shared capacity");
            wield(new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            user.setShiftKeyDown(false);
            var returned=KnifeRuleGameTest.take(h,ConceptRules.block(user,floor),"grief:site");
            require(!returned.isEmpty() && !GriefRules.ground(sl,floor),"Grief removal");
        });
        h.runAfterDelay(34,()->{
            host.moveTo(Vec3.atBottomCenterOf(center.east(2)));
            host.invulnerableTime=0;
            require(host.hurt(sl.damageSources().generic(),1) && AimuTattoo.beats(host)==2,"Lost independent speed");
        });
        h.runAfterDelay(46,()->{
            require(frames.get(PULSE).getAnalogOutput()==1 && SealLab.stored(sl,host)==1,"Orphan heartbeat fired");
            recall(PULSE);
            require(Loan.rooted(sl,host) && !Loan.pulse(host),"Recall cleared root");
            recall(ROOT);
            System.out.println("SEAL_REVERSE beat=1 stored=1 groundRemoved=1 echo=0 recall=root");
            h.runAfterDelay(58,()->{
                require(SealLab.stored(sl,host)==0,"Orphan charge did not decay");
                done();
            });
        });
    }

    void silentClose() {
        var host=mob(0,1);
        var donor=mob(3,1);
        require(BitterPotatoManager.afflictEntity(sl,donor,28),"Grief donor");
        var grief=KnifeRuleGameTest.take(h,ConceptRules.entity(user,donor),"grief:heart");
        var floor=center.south().below();
        require(ConceptRules.apply(ConceptRules.block(user,floor),grief),"Ground missing");
        give(host,lend(ROOT));
        give(host,lend(PULSE));
        arm(ROOT,PULSE);
        for (int t:new int[]{18,30,42}) h.runAfterDelay(t,()->{
            host.invulnerableTime=0;
            require(host.hurt(sl.damageSources().generic(),1),"Charge failed");
        });
        h.runAfterDelay(44,()->{
            require(SealLab.stored(sl,host)==3,"Incomplete charge");
            require(SealLab.interact(user,frames.get(PULSE)) && Loan.pulse(host) && Loan.rooted(sl,host),
                    "Closing the lab recalled independent loans");
            require(SealLab.stored(sl,host)==3,"Closing refunded the charge");
            for (var frame:frames.values()) {
                require(Loan.foreign(sl,frame.getItem().copy()),"A closed trial accepted copied credentials");
            }
            arm(ROOT,PULSE);
        });
        h.runAfterDelay(62,()->{
            host.moveTo(Vec3.atBottomCenterOf(center.east(2)));
            host.invulnerableTime=0;
            require(host.hurt(sl.damageSources().generic(),1) && AimuTattoo.beats(host)==0,"Reopening bypassed cap");
        });
        for (int i=70;i<=119;i++) h.runAfterDelay(i,()->require(output(ROOT)==1
                && SealLab.stored(sl,host)==3,"Stale ground echoed"));
        h.runAfterDelay(126,()->{
            require(SealLab.stored(sl,host)==2 && output(ROOT)==1,"Silent decay");
            host.invulnerableTime=0;
            require(host.hurt(sl.damageSources().generic(),1) && AimuTattoo.beats(host)==1,"No free slot after decay");
            recall(ROOT);
            var frame=frames.get(PULSE);
            var recovered=frame.getItem().copy();
            require(Loan.foreign(sl,recovered),"Second seal lost its seat after first recall");
            frame.setItem(ItemStack.EMPTY);
            require(!Loan.foreign(sl,recovered),"Removing the original seal left it locked");
            Loan.recall(sl,recovered);
            require(!Loan.lent(recovered) && !Loan.pulse(host),"Portable recall did not work");
            System.out.println("SEAL_CLOSED max=3 reopen=0 replay=0 decay=2 available=1 portable=1");
        });
        h.runAfterDelay(289,()->{
            require(SealLab.stored(sl,host)==0,"Reserve did not expire");
            done();
        });
    }

    void isolate() {
        var host=mob(0,1);
        var donor=mob(3,1);
        var floor=center.south().below();
        require(BitterPotatoManager.afflictEntity(sl,donor,28),"No burden");
        var grief=KnifeRuleGameTest.take(h,ConceptRules.entity(user,donor),"grief:heart");
        require(ConceptRules.apply(ConceptRules.block(user,floor),grief),"No ground");
        give(host,lend(ROOT));
        give(host,lend(PULSE));
        arm(ROOT,PULSE);
        h.runAfterDelay(18,()->{
            var listener=new SealLabGameTest.Listener();
            listener.begin();
            try {
                require(host.hurt(sl.damageSources().generic(),1),"No hit");
                require(listener.knocks==2 && SealLab.stored(sl,host)==1,"Not one sound per seal");
            } finally { listener.end(); }
        });
        h.runAfterDelay(22,()->{
            require(output(PULSE)==6 && output(ROOT)==6,"Missing warning before discharge");
            host.moveTo(Vec3.atBottomCenterOf(center.east(18)));
        });
        h.runAfterDelay(26,()->host.moveTo(Vec3.atBottomCenterOf(center.east(2))));
        for(int t=27;t<55;t++) h.runAfterDelay(t,()->require(output(PULSE)==1 && output(ROOT)==1
                && SealLab.stored(sl,host)==1,"Isolated heartbeat escaped"));
        h.runAfterDelay(110,()->{
            require(SealLab.stored(sl,host)==0 && Loan.rooted(sl,host) && Loan.pulse(host),"Isolation lost a loan");
            recall(ROOT);
            recall(PULSE);
            System.out.println("CARE_ALERT warning=6 chains=2 outside=18 replay=0 decay=0 originals=2");
            done();
        });
    }

    void contact() {
        var host=mob(0,1);
        var other=mob(2,1);
        give(host,lend(RIDE));
        give(host,lend(FLAT));
        arm(RIDE,FLAT);
        Flat2dCapabilityProvider.get(other).orElseThrow().set2d(true);
        h.runAfterDelay(44,()->{
            require(frames.get(RIDE).getAnalogOutput()==8 || output(RIDE)==8,"No contact preview");
            other.moveTo(Vec3.atBottomCenterOf(center.offset(4,0,1)));
        });
        h.runAfterDelay(82,()->{
            require(has(host,FLAT) && has(host,RIDE) && !has(other,RIDE),"Broken contact retargeted");
            recall(FLAT);
            recall(RIDE);
            System.out.println("SEAL_CONTACT armed=1 broken=1 transferred=0");
            done();
        });
    }

    private void done() {
        for (var frame:frames.values()) {
            frame.setItem(ItemStack.EMPTY);
            frame.discard();
        }
        actors.forEach(Entity::discard);
        for (int x=-5;x<=5;x++) for (int z=-5;z<=4;z++) {
            sl.removeBlock(center.offset(x,0,z),false);
            sl.removeBlock(center.offset(x,-1,z),false);
        }
        h.succeed();
    }
}
