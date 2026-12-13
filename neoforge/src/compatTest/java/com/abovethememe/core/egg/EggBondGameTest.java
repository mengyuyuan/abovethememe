package com.abovethememe.core.egg;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.EggAction;
import com.abovethememe.network.EggSignal;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;
import java.util.function.Consumer;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EggBondGameTest {
    private static FakePlayer player(GameTestHelper h, int x) {
        var p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "EggTest" + x));
        var pos = h.absolutePos(new BlockPos(x,4,4));
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        p.setOnGround(true);
        return p;
    }

    private static ItemStack shell() { return new ItemStack(ModItems.QUANTUM_EGG.get()); }

    // Each assertion sequence owns both seats for one synchronous step, even in a parallel batch.
    private static void scenario(GameTestHelper h, Consumer<EggLedger> test) {
        var book = EggLedger.get(h.getLevel().getServer());
        var saved = book.seats.clone();
        book.session.reset();
        book.seats[0] = new CompoundTag();
        book.seats[1] = new CompoundTag();
        try {
            test.accept(book);
        } finally {
            System.arraycopy(saved, 0, book.seats, 0, 2);
            book.session.reset();
            book.setDirty();
        }
        h.succeed();
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void eggsConsentAndPersistence(GameTestHelper h) {
        scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            var original = shell();
            h.assertTrue(EggBond.place(a,a,original) && original.isEmpty(),"First shell");
            h.assertTrue(!EggBond.place(a,b,shell()),"Unwilling recipient");
            b.setShiftKeyDown(true);
            h.assertTrue(EggBond.place(a,b,shell()),"Second shell");
            EggBond.confirm(book,0,0);
            h.assertTrue(EggBond.mode(book,0,true)==EggSignal.WAITING && EggBond.mode(book,1,true)==EggSignal.ASK,"One-sided stream");
            h.assertTrue(!EggBond.canRelay(book,0,book.session.epoch,1),"Images before both confirmations");
            EggBond.left(a);
            EggBond.confirm(book,1,12);
            h.assertTrue(!book.locked(),"Stale consent");
            EggBond.confirm(book,0,19);
            h.assertTrue(book.locked() && EggBond.mode(book,0,true)==EggSignal.OPEN,"Mutual lock");
            int epoch = book.session.epoch;
            h.assertTrue(EggBond.canRelay(book,0,epoch,22) && EggBond.canRelay(book,1,epoch,22),"No video after confirmation");
            h.assertTrue(!EggBond.canRelay(book,-1,epoch,22) && !EggBond.canRelay(book,0,epoch-1,22),"Third party or stale video");
            book.session.nextFrame[0] = 24;
            h.assertTrue(!EggBond.canRelay(book,0,epoch,23),"No rate limit");
            EggBond.died(a);
            EggBond.left(b);
            h.assertTrue(!EggBond.canRelay(book,0,epoch,100) && !EggBond.canRelay(book,0,book.session.epoch,100),
                    "Logout retained image permission");
            EggBond.act(b,new EggAction(book.session.epoch,EggAction.RELEASE,-1,""));
            h.assertTrue(!EggBond.take(b,b) && !EggBond.take(a,a),"Key or direct withdrawal");
            h.assertTrue(EggBond.mode(book,0,false)==EggSignal.AWAY,"Offline status");
            var loaded = EggLedger.load(book.save(new CompoundTag(),h.getLevel().registryAccess()));
            h.assertTrue(loaded.locked() && loaded.occupied(a.getUUID()) && loaded.occupied(b.getUUID()),"Pair lost on reload");
            h.assertTrue(EggBond.mode(loaded,1,true)==EggSignal.OPEN,"No reconnect");
            h.assertTrue(!EggBond.canRelay(loaded,0,loaded.session.epoch,101),"Image permission persisted on disk");
            b.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MILK_BUCKET));
            b.startUsingItem(InteractionHand.MAIN_HAND);
            h.assertTrue(!b.isUsingItem(),"Drank while wearing");
        });
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=100)
    public static void eggsTokensAndSilence(GameTestHelper h) {
        var cow = h.spawnWithNoFreeWill(EntityType.COW,6,4,4);
        h.runAfterDelay(4, () -> scenario(h, book -> {
            var a = player(h,4);
            var eggs = new ItemStack(Items.EGG,2);
            var shard = new ItemStack(Items.ECHO_SHARD);
            h.assertTrue(EggBond.awaken(a,eggs,shard) && eggs.isEmpty() && shard.isEmpty(),"Ritual");
            h.assertTrue(!EggBond.awaken(a,new ItemStack(Items.EGG,2),new ItemStack(Items.ECHO_SHARD)),"Second pair");
            var first = a.getInventory().getItem(0);
            var stale = first.copy();
            h.assertTrue(EggBond.place(a,a,first) && EggBond.take(a,a),"Pending withdrawal failed");
            h.assertTrue(!EggBond.place(a,a,stale),"Duplicate used after rotating seal");
            h.assertTrue(EggBond.place(a,a,a.getInventory().getItem(0)),"Reissue failed");
            h.assertTrue(EggBond.place(a,cow,a.getInventory().getItem(1)),"Feed creature");
            int epoch = book.session.epoch;
            EggBond.act(a,new EggAction(epoch-1,EggAction.VIEW,-1,""));
            h.assertTrue(!book.locked(),"Stale key accepted");
            EggBond.act(a,new EggAction(epoch,EggAction.VIEW,-1,""));
            h.assertTrue(book.locked() && !EggBond.take(a,cow),"Creature link removable");
            h.assertTrue(!EggBond.canRelay(book,0,book.session.epoch,100),"Mob accepted private game frames");
            a.setShiftKeyDown(true);
            EggBond.act(a,new EggAction(book.session.epoch,EggAction.RELEASE,cow.getId(),""));
            h.assertTrue(book.locked(),"Remote withdrawal");
            EggBond.died(cow);
            h.assertTrue(book.locked() && EggBond.mode(book,0,false)==EggSignal.SILENT,"Death freed the survivor");
        }));
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=190)
    public static void eggsBeaconAndCase(GameTestHelper h) {
        var base = new BlockPos(4,3,4);
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) h.setBlock(base.offset(x,-1,z),Blocks.IRON_BLOCK);
        h.setBlock(base,Blocks.BEACON);
        h.runAfterDelay(104, () -> scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            var beacon = (BeaconBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(base));
            h.assertTrue(beacon != null && !beacon.getBeamSections().isEmpty(),"Beacon not lit");
            h.assertTrue(EggBond.place(a,a,shell()) && EggBond.place(b,b,shell()),"Pair");
            EggBond.confirm(book,0,0);
            EggBond.confirm(book,1,0);
            var box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
            a.setItemInHand(InteractionHand.MAIN_HAND,box);
            a.setShiftKeyDown(true);
            for (int tick=0;tick<159;tick++) EggBond.ritual(book,0,a,b);
            h.assertTrue(book.locked() && book.session.ritual[0]==159,"Early release or no progress");
            a.hurtTime = 1;
            EggBond.ritual(book,0,a,b);
            a.hurtTime = 0;
            h.assertTrue(book.session.ritual[0]==0,"Interruption");
            for (int tick=0;tick<160;tick++) EggBond.ritual(book,0,a,null);
            h.assertTrue(book.locked() && book.session.ritual[0]==0,"Remote without knife");
            a.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            for (int tick=0;tick<160;tick++) EggBond.ritual(book,0,a,null);
            h.assertTrue(!book.locked() && EggBond.protectedItem(box) && ContainmentBoxItem.isSealed(box),"Containment failed");
            var copy = box.copy();
            h.assertTrue(EggBond.openCase(a,box) && !EggBond.openCase(a,copy),"Cloned case");
            h.assertTrue(a.getInventory().countItem(ModItems.QUANTUM_EGG.get())==2,"Reissued count");
            a.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            h.assertTrue(EggBond.place(a,a,a.getInventory().getItem(1))
                    && EggBond.place(b,b,a.getInventory().getItem(2)), "Reissued pair unusable");
            EggBond.confirm(book,0,20);
            EggBond.confirm(book,1,20);
            for (int tick=0;tick<160;tick++) EggBond.ritual(book,0,a,b);
            h.assertTrue(!book.locked() && ContainmentBoxItem.isSealed(box), "Local containment failed");
            h.assertTrue(!EggBond.openCase(a,copy), "Old seal valid after new containment");
        }));
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void eggsEyesAndVoice(GameTestHelper h) {
        var cat = h.spawnWithNoFreeWill(EntityType.CAT,4,3,4);
        h.setBlock(new BlockPos(4,3,7),Blocks.OAK_PLANKS);
        cat.setYHeadRot(0);
        cat.setXRot(0);
        String normal = InnerVoice.sense(cat,new CompoundTag());
        cat.hurtTime = 8;
        h.assertTrue(!normal.equals(InnerVoice.sense(cat,new CompoundTag())),"Static thought");
        var frame = EggFrame.capture(cat);
        h.assertTrue(frame.vision()==EggFrame.CAT && !frame.cells().isEmpty(),"Empty cat frame");
        var packet = new EggSignal(123,EggSignal.OPEN,false,normal,true,frame);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            EggSignal.encode(packet,buf);
            h.assertTrue(EggSignal.decode(buf).equals(packet) && !buf.isReadable(),"View packet mismatch");
        } finally { buf.release(); }
        h.succeed();
    }
}
