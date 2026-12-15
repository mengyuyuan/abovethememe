package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Change the receiver of a paused effect without copying its payload or resetting its clock. */
final class BurstTailGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool=HeldPulseGameTest.donor();

    BurstTailGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        owner=player(h,pos.south(8));
        user=player(h,pos);
        ConceptRules.write(tool).putString("mode","tail_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
    }

    private void sequence(boolean active) {
        owner.setHealth(4);
        owner.startUsingItem(MAIN_HAND);
        for (int tick:new int[]{1,4,8}) {
            int left=duration(tool,owner)-tick;
            float amount=tick==1 ? 1 : tick==4 ? 2 : 3;
            try (var scope=AbilitySource.enter(owner,tool,left)) {
                UseEmissions.tick(tool,owner,left,()->owner.heal(amount));
            }
        }
        owner.stopUsingItem();
        h.assertTrue(owner.getHealth()==(active ? 10 : 4),"Unexpected source healing");
    }

    private ItemStack catchTail(ItemStack stick) {
        sequence(true);
        String slot="user/heal"+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_HEAL));
        var stream=take(h,held(owner,tool),"hold_heal/item",slot);
        sequence(false);
        give(h,held(owner,stick),reload(stream));
        var host=held(owner,stick);
        for (int i=0;i<2;i++) {
            var row=ConceptRules.entries(host).stream().filter(WavePicker::cadence).findFirst().orElseThrow();
            h.assertTrue(row.keyId().endsWith("/"+i) && ToolRatings.configure(host,row.keyId()),"No catch mode");
        }
        user.setHealth(4);
        user.setItemInHand(MAIN_HAND,stick);
        stick.use(level,user,MAIN_HAND);
        h.assertTrue(user.getHealth()==5,"Catch must emit only the first heal");
        var inv=user.getInventory();
        ItemStack tail=ItemStack.EMPTY;
        for (int i=0;i<inv.getContainerSize();i++) {
            if (!PulseRuns.tail(ConceptRules.key(inv.getItem(i)))) continue;
            h.assertTrue(tail.isEmpty(),"Duplicate tail");
            tail=inv.removeItemNoUpdate(i);
        }
        h.assertTrue(!tail.isEmpty(),"Missing saved tail");
        return reload(tail);
    }

    private String choice(Focus f,String holder,int role) {
        String prefix=DirectionRules.EDIT+"recipient:"+role+":direct/"+holder+"/hold_heal/resume/";
        var rows=ConceptRules.extend(f,java.util.List.of()).stream().filter(row->row.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Missing recipient setting "+prefix);
        return rows.get(0).keyId();
    }

    private void change(Focus f,String path,int role) {
        var request=new SeverTraitRequestPacket(f.mode(),0,f.pos(),
                com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE,0,path+"/"+role,0);
        h.assertTrue(ConceptRules.cut(f,request) && !ConceptRules.cut(f,request),"Role edit replayed or refused");
    }

    private void roundTrip() {
        var runs=ActionSites.get(level).pulses;
        var saved=new CompoundTag();
        runs.save(saved);
        var copy=new PulseRuns();
        copy.load(saved.copy());
        var next=new CompoundTag();
        copy.save(next);
        h.assertTrue(!saved.isEmpty() && saved.equals(next),"Changed tail data on reload");
        runs.load(next);
    }

    void run() {
        var stick=new ItemStack(Items.STICK);
        var tail=catchTail(stick);
        String id=ConceptRules.key(tail);
        change(held(owner,tail),choice(held(owner,tail),"paper",0),3);
        h.assertTrue(id.equals(ConceptRules.key(tail)),"Role edit changed the ticket");
        roundTrip();

        var saved=reload(tail);
        String old=choice(held(owner,saved),"paper",3);
        var stale=saved.copy();
        var second=take(h,held(owner,saved),"hold_heal/resume","/wave@held!4");
        h.assertTrue(!id.equals(ConceptRules.key(saved)) && !id.equals(ConceptRules.key(second))
                && !ConceptRules.key(saved).equals(ConceptRules.key(second)),"Split did not rotate both tickets");
        h.assertTrue(!ActionRoutes.configure(held(owner,saved),old+"/1")
                && !ActionRoutes.configure(held(owner,stale),old+"/1")
                && !ConceptRules.apply(ConceptRules.self(owner),stale),"Old two-wave paper still active");
        var book=new ItemStack(Items.BOOK);
        String rest=choice(held(owner,saved),"paper",3);
        var beforeMount=saved.copy();
        give(h,held(owner,book),saved);
        h.assertTrue(!ActionRoutes.configure(held(owner,beforeMount),rest+"/1")
                && !ConceptRules.apply(ConceptRules.self(owner),beforeMount),"Moved tail still editable on paper");
        change(held(owner,book),choice(held(owner,book),"host",3),1);
        book=reload(book);
        String prior=choice(held(owner,book),"host",1);
        var priorBook=book.copy();
        var detached=take(h,held(owner,book),"take/hold_heal/resume","");
        h.assertTrue(MiningGrants.on(book)==null && !ActionRoutes.configure(held(owner,priorBook),prior+"/3")
                && !UseGrants.held(user,priorBook),"Detached book still usable");
        choice(held(owner,detached),"paper",1);
        give(h,held(owner,book),reload(detached));
        String bound=choice(held(owner,book),"host",1);
        h.assertTrue(!prior.equals(bound),"Remount reused previous ticket");
        var oldBook=book.copy();
        roundTrip();

        var cow=EntityType.COW.create(level);
        cow.moveTo(user.getX(),user.getEyeY()-cow.getEyeHeight(),user.getZ()+3,0,0);
        cow.setNoAi(true);
        cow.setHealth(2);
        level.addNewPlayer(user);
        try {
            h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,user,32)==cow,
                    "Missing tail witness");
            String single=choice(held(owner,second),"paper",3);
            give(h,ConceptRules.entity(owner,user),reload(second));
            h.assertTrue(!ActionRoutes.configure(held(owner,second),single+"/1")
                    && !ConceptRules.apply(ConceptRules.self(owner),second),"Live wave still available on paper");
            user.setItemInHand(MAIN_HAND,book);
            book.use(level,user,MAIN_HAND);
            h.assertTrue(MiningGrants.on(book)==null && !ActionRoutes.configure(held(owner,oldBook),bound+"/3")
                    && !UseGrants.held(user,oldBook),"Old book changed or replayed a live tail");
            var runs=ActionSites.get(level).pulses;
            int start=level.getServer().getTickCount();
            for (int i=0;i<=10;i++) {
                runs.tick(level,start+i);
                runs.tick(level,start+i);
                h.assertTrue(cow.getHealth()==(i<3 ? 2 : 4) && user.getHealth()==(i<7 ? 5 : 8)
                        && owner.getHealth()==4,"Wrong tail recipient or time at +"+i);
                if (i==2) roundTrip();
            }
            h.assertTrue(ConceptRules.entries(ConceptRules.self(user)).stream()
                    .noneMatch(row->row.keyId().startsWith(ToolRatings.PREFIX+"rest/")),"Exhausted tail still cuttable");
            give(h,held(owner,tool),take(h,held(owner,stick),"take/hold_heal",""));
            h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.on(stick)==null,"Donor not restored");
            sequence(true);
        } finally {
            cow.discard();
            level.removePlayerImmediately(user,Entity.RemovalReason.DISCARDED);
        }
        System.out.println("BURST_TAIL_HEAL controlled=1/2/3 first=self paper=gaze@3 book=self@7 duplicate=0 stale=off remount=1 saved=1 restored=1");
        h.succeed();
    }
}
