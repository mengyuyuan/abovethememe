package com.abovethememe.core.egg;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.CalligraphyDeathLedger;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.EggAction;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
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

    private static boolean hasPair(EggLedger book, net.minecraft.world.entity.player.Player p) {
        var inv = p.getInventory();
        if (inv.countItem(ModItems.QUANTUM_EGG.get()) != 1) return false;
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            var stack = inv.getItem(slot);
            if (!EggBond.paired(stack)) continue;
            int seat = book.free(stack);
            return seat >= 0 && book.free(EggBond.partner(stack)) == 1-seat;
        }
        return false;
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
    public static void entangledEggInHand(GameTestHelper h) {
        scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            var hand = InteractionHand.OFF_HAND;
            a.setItemInHand(hand, shell());
            h.assertTrue(EggBond.paired(a.getItemInHand(hand)), "Fresh pair model");
            EggBond.act(a,new EggAction(0,EggAction.TOGGLE_PRESET,1,""));
            var result = a.getItemInHand(hand).use(a.level(), a, hand);
            var last = a.getItemInHand(hand);
            h.assertTrue(result.getObject() == last && book.free(last)==1 && !EggBond.paired(last)
                    && !EggBond.preset(last), "Offhand did not keep the unmarked singleton");
            h.assertTrue(!EggBond.place(a,a,last) && book.free(last)==1,"Rejected placement ate the partner");
            h.assertTrue(EggBond.place(a,b,last) && a.getItemInHand(hand).isEmpty()
                    && !EggBond.sendsView(book,0) && EggBond.sendsView(book,1),"Second use or preset failed");
            var pair = EggBond.sever(a,a,EggCord.key(book,0));
            var copy = EggLedger.unpack(EggLedger.pack(pair));
            a.setItemInHand(hand,copy);
            h.assertTrue(EggBond.paired(copy) && book.free(EggBond.partner(copy))==1,"Pair lost across save");
            h.assertTrue(EggBond.place(a,b,copy) && !EggBond.paired(a.getItemInHand(hand))
                    && !EggBond.place(a,a,pair), "Stale bundle or reversed order");
            h.assertTrue(EggBond.place(a,a,a.getItemInHand(hand)) && book.locked(),"Reversed pair could not connect");
        });
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void presetFollowsTheShell(GameTestHelper h) {
        scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            var first = book.issue(0,ItemStack.EMPTY);
            var second = book.issue(1,ItemStack.EMPTY);
            a.setItemInHand(InteractionHand.MAIN_HAND,first);
            a.setItemInHand(InteractionHand.OFF_HAND,second);
            var press = new EggAction(0,EggAction.TOGGLE_PRESET,0,"");
            EggBond.act(a,press);
            h.assertTrue(EggBond.preset(first) && !EggBond.preset(second) && book.free(first)==0
                    && !book.occupied(a.getUUID()),"Preset must not reserve, consume or change the other shell");
            EggBond.act(a,press);
            h.assertTrue(!EggBond.preset(first),"Cancel while held");
            EggBond.act(a,press);
            h.assertTrue(EggBond.place(a,a,first) && !book.locked(),"Waiting for second shell");
            book.session.reset();
            h.assertTrue(EggBond.place(a,b,second) && book.locked(),"Connect");
            h.assertTrue(EggBond.access(book,0)==EggSignal.WATCH_ONLY && EggBond.access(book,1)==EggSignal.PEER_WATCH_ONLY,
                    "First update must already be one-way without granting interface sharing");
            var returned = EggBond.sever(a,a,EggCord.key(book,0));
            h.assertTrue(book.free(returned)==0 && !EggBond.preset(returned),"Sever must return a neutral shell");
        });
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void presetSecondShell(GameTestHelper h) {
        scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            h.assertTrue(EggBond.place(a,a,shell()),"First shell");
            var second = shell();
            a.setItemInHand(InteractionHand.OFF_HAND,second);
            EggBond.act(a,new EggAction(0,EggAction.TOGGLE_PRESET,1,""));
            h.assertTrue(!EggBond.place(a,a,second) && EggBond.preset(second),"Rejected use lost preset");
            h.assertTrue(EggBond.place(a,b,second) && EggBond.sendsView(book,0) && !EggBond.sendsView(book,1),
                    "Direction belongs to the wearer of the marked egg");
            EggBond.act(b,new EggAction(book.session.epoch,EggAction.SET_WATCH_ONLY,0,""));
            h.assertTrue(EggBond.access(book,0)==0 && EggBond.access(book,1)==0,"Resume both directions");
        });
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void oneWayWorldAndInterface(GameTestHelper h) {
        scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            h.assertTrue(EggBond.place(a,a,shell()) && EggBond.place(a,b,shell()),"Pair setup");
            var s = book.session;
            var on = new EggAction(s.epoch,EggAction.SET_WATCH_ONLY,1,"");
            var off = new EggAction(s.epoch,EggAction.SET_WATCH_ONLY,0,"");
            EggBond.act(a,on);
            EggBond.act(a,on);
            h.assertTrue(!EggBond.sendsView(book,0) && EggBond.sendsView(book,1)
                    && EggBond.access(book,0)==EggSignal.WATCH_ONLY
                    && EggBond.access(book,1)==EggSignal.PEER_WATCH_ONLY,"World directions or duplicate update");
            h.assertTrue(!EggBond.canRelay(book,1,s.epoch,100),"Direction granted live access");
            s.share[0] = s.share[1] = true;
            h.assertTrue(!EggBond.canRelay(book,0,s.epoch,100) && EggBond.canRelay(book,1,s.epoch,100),
                    "Watcher must not transmit, source must still transmit");
            EggBond.act(player(h,8),off);
            EggBond.act(b,off);
            h.assertTrue(!EggBond.sendsView(book,0),"Another player enabled the watcher's outgoing view");
            EggBond.act(b,on);
            h.assertTrue(!EggBond.canRelay(book,0,s.epoch,100) && !EggBond.canRelay(book,1,s.epoch,100),
                    "Both opted out of sending");
            EggBond.act(a,off);
            h.assertTrue(EggBond.canRelay(book,0,s.epoch,100) && !EggBond.canRelay(book,1,s.epoch,100),
                    "Reverse direction");
            EggBond.act(b,off);
            h.assertTrue(EggBond.canRelay(book,0,s.epoch,100) && EggBond.canRelay(book,1,s.epoch,100),
                    "Two-way recovery required a second interface grant");
            EggBond.act(a,on);
            var loaded = EggLedger.load(book.save(new CompoundTag(),h.getLevel().registryAccess()));
            h.assertTrue(!EggBond.sendsView(loaded,0) && EggBond.sendsView(loaded,1)
                    && !EggBond.canRelay(loaded,1,loaded.session.epoch,100),"Persist direction only");
            EggBond.left(b);
            EggBond.act(a,off);
            h.assertTrue(!EggBond.sendsView(book,0) && !s.share[0] && !s.share[1],"Stale switch after logout");
            a.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            EggBond.act(a,new EggAction(s.epoch,EggAction.SEVER,-1,""));
            h.assertTrue(!book.locked() && EggBond.sendsView(book,0) && EggBond.sendsView(book,1),
                    "Reissued eggs kept a previous pair's direction");
        });
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void directClickAndPersistence(GameTestHelper h) {
        scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            var original = shell();
            h.assertTrue(EggBond.place(a,a,original) && original.isEmpty(),"First shell");
            a.setItemInHand(InteractionHand.MAIN_HAND,shell());
            var event = new PlayerInteractEvent.EntityInteract(a,InteractionHand.MAIN_HAND,b);
            EggEvents.contact(event);
            h.assertTrue(!b.isShiftKeyDown() && event.isCanceled() && a.getMainHandItem().isEmpty()
                    && book.locked() && EggBond.mode(book,0,true)==EggSignal.OPEN,"Direct contact did not connect");
            h.assertTrue(!EggBond.canRelay(book,0,book.session.epoch,1),"Contact must not grant GUI sharing");
            book.session.share[0]=true;
            h.assertTrue(!EggBond.canRelay(book,0,book.session.epoch,1),"One-sided image stream");
            book.session.share[1]=true;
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
            var action=new EggAction(book.session.epoch,EggAction.SEVER,-1,"");
            EggBond.act(a,action);
            h.assertTrue(book.locked(),"Empty hand cut a bond");
            a.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            EggBond.act(a,action);
            EggBond.act(a,action);
            h.assertTrue(!book.locked() && !EggBond.wearing(a) && !EggBond.wearing(b)
                    && hasPair(book, a),"Quick cut or stale action failed");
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
            h.assertTrue(hasPair(book, a), "Ritual should issue one entangled pair");
            var first = a.getInventory().getItem(0);
            var stale = first.copy();
            h.assertTrue(EggBond.place(a,a,first) && EggBond.take(a,a),"Pending withdrawal failed");
            h.assertTrue(!EggBond.place(a,a,stale),"Duplicate used after rotating seal");
            h.assertTrue(EggBond.place(a,a,a.getInventory().getItem(0)),"Reissue failed");
            h.assertTrue(EggBond.place(a,cow,a.getInventory().getItem(0)),"Feed creature");
            int epoch = book.session.epoch;
            EggBond.act(a,new EggAction(epoch-1,EggAction.VIEW,-1,""));
            h.assertTrue(book.locked() && !book.session.share[0],"Stale key changed bond");
            EggBond.act(a,new EggAction(epoch,EggAction.VIEW,-1,""));
            h.assertTrue(book.locked() && !EggBond.take(a,cow),"Creature link removable");
            h.assertTrue(!EggBond.canRelay(book,0,book.session.epoch,100),"Mob accepted private game frames");
            a.setShiftKeyDown(true);
            EggBond.act(a,new EggAction(book.session.epoch,EggAction.RELEASE,cow.getId(),""));
            h.assertTrue(book.locked(),"Remote withdrawal");
            EggBond.died(cow);
            h.assertTrue(book.locked() && EggBond.mode(book,0,false)==EggSignal.SILENT,"Death freed the survivor");
            a.setShiftKeyDown(false);
            a.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            var focus=ConceptRules.self(a);
            var key=ConceptRules.entries(focus).stream().map(OpenTraitSeverScreenPacket.TraitEntry::keyId)
                    .filter(k->k.startsWith("egg:")).findFirst().orElseThrow();
            var request=new SeverTraitRequestPacket(focus.mode(),a.getId(),focus.pos(),
                    OpenTraitSeverScreenPacket.KIND_RULE,0,key,0);
            ConceptKnifeDispatcher.handleTraitSeverRequest(a,request);
            h.assertTrue(!book.locked() && hasPair(book, a),
                    "Cutting a silent bond failed");
            h.assertTrue(EggBond.place(a,a,a.getInventory().getItem(1)),"Recovered shell invalid");
            h.assertTrue(new EggCord().cut(focus,key.substring(4)).isEmpty() && EggBond.wearing(a),
                    "Stale menu claimed a new shell");
        }));
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=190)
    public static void eggsBeaconAndCase(GameTestHelper h) {
        // Some Forge GameTest arenas are deep underground with stone above the cleared volume.
        var level=h.getLevel();
        var anchor=h.absolutePos(new BlockPos(4,3,4));
        int top=level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,anchor.getX(),anchor.getZ());
        var pos=anchor.atY(Math.max(anchor.getY(),top+1));
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++)
            level.setBlockAndUpdate(pos.offset(x,-1,z),Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos,Blocks.BEACON.defaultBlockState());
        h.runAfterDelay(104, () -> scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            a.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
            b.setPos(pos.getX()+2.5,pos.getY()+1,pos.getZ()+.5);
            var beacon = (BeaconBlockEntity)level.getBlockEntity(pos);
            h.assertTrue(beacon != null && !beacon.getBeamSections().isEmpty(),"Beacon not lit at "+pos);
            h.assertTrue(EggBond.place(a,a,shell()) && EggBond.place(b,b,shell()),"Pair");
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
            h.assertTrue(hasPair(book, a),"Reissued count");
            a.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            h.assertTrue(EggBond.place(a,a,a.getInventory().getItem(1))
                    && EggBond.place(b,b,a.getInventory().getItem(1)), "Reissued pair unusable");
            for (int tick=0;tick<160;tick++) EggBond.ritual(book,0,a,b);
            h.assertTrue(!book.locked() && ContainmentBoxItem.isSealed(box), "Local containment failed");
            h.assertTrue(!EggBond.openCase(a,copy), "Old seal valid after new containment");
            level.removeBlock(pos,false);
            for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) level.removeBlock(pos.offset(x,-1,z),false);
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
        var packet = new EggSignal(123,EggSignal.OPEN,false,normal,true,frame,0,"",
                EggSignal.INJURY,new EggSignal.Trail("minecraft:overworld",cat.blockPosition()));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            EggSignal.encode(packet,buf);
            h.assertTrue(EggSignal.decode(buf).equals(packet) && !buf.isReadable(),"View packet mismatch");
        } finally { buf.release(); }
        h.succeed();
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void eggsGiveAndReserve(GameTestHelper h) {
        scenario(h, book -> {
            var a = player(h,4);
            var b = player(h,6);
            var stranger = player(h,7);
            h.assertTrue(EggResonance.transfer(book,0,a,b,100)==EggResonance.Gift.INVALID,"Unbound gift");
            h.assertTrue(EggBond.place(a,a,shell()) && EggBond.place(b,b,shell()),"Pair");
            a.setHealth(20); b.setHealth(18);
            a.setAirSupply(300); b.setAirSupply(15);
            h.assertTrue(EggResonance.transfer(book,0,a,stranger,100)==EggResonance.Gift.INVALID,"Third party accepted");
            h.assertTrue(EggResonance.transfer(book,0,a,b,100)==EggResonance.Gift.AIR
                    && a.getAirSupply()==200 && b.getAirSupply()==115 && a.getHealth()==20,"Oxygen priority");
            var loaded = EggLedger.load(book.save(new CompoundTag(),h.getLevel().registryAccess()));
            h.assertTrue(EggResonance.transfer(loaded,0,a,b,299)==EggResonance.Gift.TIRED,"Reload bypassed cooldown");
            h.assertTrue(EggResonance.transfer(loaded,0,a,b,300)==EggResonance.Gift.LIFE
                    && a.getHealth()==18 && b.getHealth()==20,"Partial gift cost");
            h.assertTrue(EggResonance.transfer(loaded,0,a,b,500)==EggResonance.Gift.FULL && a.getHealth()==18,"Full cost");
            a.setHealth(4); b.setHealth(3);
            h.assertTrue(EggResonance.transfer(loaded,0,a,b,500)==EggResonance.Gift.LOW && b.getHealth()==3,"Life reserve");
            a.setAirSupply(100); b.setAirSupply(0);
            h.assertTrue(EggResonance.transfer(loaded,0,a,b,500)==EggResonance.Gift.LOW && b.getAirSupply()==0,"Air reserve");
        });
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void eggsHoldAndMemory(GameTestHelper h) {
        var cow = h.spawnWithNoFreeWill(EntityType.COW,6,4,4);
        scenario(h, book -> {
            var a = player(h,4);
            h.assertTrue(EggBond.place(a,a,shell()) && EggBond.place(a,cow,shell()),"Pair");
            var memory = book.seats[1];
            var gesture = book.session.interaction[0];
            gesture.begin(0,cow);
            h.assertTrue(!gesture.complete(1,cow) && !gesture.complete(30,cow),"Tap or double bill");
            gesture.begin(40,cow);
            gesture.request();
            h.assertTrue(!gesture.complete(40,cow) && !gesture.complete(69,cow)
                    && gesture.complete(70,cow) && !gesture.complete(71,cow),"Two packets in one server tick");
            gesture.begin(100,cow);
            gesture.request();
            h.assertTrue(!gesture.complete(130,a),"Partner changed");
            gesture.begin(200,cow);
            gesture.cancel();
            h.assertTrue(!gesture.complete(230,cow),"Cancelled hold");
            gesture.begin(300,cow);
            gesture.request();
            h.assertTrue(gesture.complete(330,cow) && !gesture.complete(331,cow),"Hold must be single use");
            gesture.begin(400,cow);
            gesture.request();
            h.assertTrue(!gesture.complete(471,cow),"Stale hold");
            memory.putUUID("fear",a.getUUID());
            memory.putLong("fearUntil",h.getLevel().getGameTime()+1200);
            h.assertTrue(InnerVoice.reply(cow,a,memory).contains("这双手"),"Forgot attacker");
            cow.setHealth(1); a.setHealth(6);
            h.assertTrue(EggResonance.transfer(book,0,a,cow,500)==EggResonance.Gift.LIFE
                    && cow.getHealth()==3 && a.getHealth()==4,"Mob aid or reserve");
            h.assertTrue(!memory.hasUUID("fear") && memory.getUUID("rescuer").equals(a.getUUID())
                    && InnerVoice.reply(cow,a,memory).contains("我记得"),"No rescue memory");
        });
    }

    @GameTest(template="arena", batch="egg_pair", timeoutTicks=80)
    public static void eggsReturnThroughLife(GameTestHelper h) {
        var cow = h.spawnWithNoFreeWill(EntityType.COW,6,4,4);
        var other = h.spawnWithNoFreeWill(EntityType.COW,7,4,4);
        scenario(h, book -> {
            var a = player(h,4);
            h.assertTrue(EggBond.place(a,a,shell()) && EggBond.place(a,cow,shell()),"Pair");
            int epoch = book.session.epoch;
            book.session.heard[0] = "你还在吗？";
            var id = cow.getUUID();
            var place = cow.position();
            long time = System.currentTimeMillis();
            CalligraphyDeathLedger.recordDeath(h.getLevel(),cow,time);
            EggBond.died(cow);
            cow.discard();
            EggBond.reconstructed(other.getUUID(),other);
            var loaded = EggLedger.load(book.save(new CompoundTag(),h.getLevel().registryAccess()));
            h.assertTrue(EggBond.mode(loaded,0,false)==EggSignal.SILENT && loaded.occupied(id)
                    && "你还在吗？".equals(loaded.seats[1].getString("lastWords"))
                    && loaded.seats[1].getLong("lastPos")==cow.blockPosition().asLong(),"Lost death site or wrong rebinding");
            book.seats[1].putInt("knocks",2);
            var record = CalligraphyDeathLedger.consumeEligibleDeaths(h.getLevel(),place,.1,time,16)
                    .stream().filter(rec->rec.recordId().equals(id)).findFirst().orElseThrow();
            var alive = CalligraphyDeathLedger.reconstructEntity(h.getLevel(),record);
            h.assertTrue(alive!=null && !id.equals(alive.getUUID()) && book.occupied(alive.getUUID())
                    && !book.occupied(id) && book.session.epoch!=epoch && book.locked()
                    && EggBond.mode(book,0,true)==EggSignal.OPEN && !book.seats[1].contains("lastPos"),"No reunion");
            h.assertTrue(book.seats[1].getBoolean("returned") && InnerVoice.reunion(book.seats[1]).contains("两下")
                    && !book.seats[1].contains("knocks") && !book.seats[1].contains("returned"),"Knock memory");
            h.assertTrue(!EggBond.take(a,alive) && CalligraphyDeathLedger.reconstructEntity(h.getLevel(),record)==null,
                    "Return unlocked shell or revived twice");
        });
    }
}
