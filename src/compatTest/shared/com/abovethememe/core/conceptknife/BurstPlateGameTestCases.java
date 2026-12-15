package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** The original heals the user. A stone redirects each pulse using the
 * face clicked during installation, even after the editor is reopened. */
final class BurstPlateGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos pos;
    private final ServerPlayer owner;
    private final ItemStack tool=HeldPulseGameTest.donor();
    private final Focus stone;
    private int clock;

    BurstPlateGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        pos=h.absolutePos(new BlockPos(5,4,3));
        owner=player(h,pos.west(2));
        ConceptRules.write(tool).putString("mode","burst_plate_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
        stone=ConceptRules.block(owner,pos);
    }

    private void record(boolean present) {
        owner.startUsingItem(MAIN_HAND);
        h.assertTrue(owner.getUseItem()==tool,"Missing held use");
        owner.setHealth(4);
        int amount=0;
        for (int tick:new int[]{1,4,8}) {
            int left=duration(tool,owner)-tick;
            int dose=++amount;
            try (var source=AbilitySource.enter(owner,tool,left)) {
                UseEmissions.tick(tool,owner,left,()->owner.heal(dose));
            }
            h.assertTrue(owner.getHealth()==4+(present ? dose*(dose+1)/2 : 0),"Donor pulse at "+tick);
        }
        owner.stopUsingItem();
    }

    private void edit(String axis,int before,int after) {
        String prefix=DirectionRules.EDIT+axis+":"+before+":direct/host/hold_heal/";
        var rows=ConceptRules.entries(stone).stream().filter(r->!r.severed() && r.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Missing burst option "+prefix);
        String request=rows.get(0).keyId()+"/"+after;
        h.assertTrue(ActionRoutes.configure(stone,request) && !ActionRoutes.configure(stone,request),
                "Cannot change "+axis+" or stale edit accepted");
    }

    private void place(Cow cow,BlockPos at) {
        cow.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
    }

    private Cow witness(int distance) {
        var at=pos.south(distance);
        var cow=h.spawn(EntityType.COW,h.relativePos(at));
        cow.setNoAi(true);
        place(cow,at);
        return cow;
    }

    private void power(boolean high) {
        level.setBlockAndUpdate(pos.north(),(high ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState());
        h.assertTrue(level.hasNeighborSignal(pos)==high,"Unexpected power state");
    }

    private void tick() {
        clock++;
        int now=level.getServer().getTickCount()+clock;
        var runs=ActionSites.get(level).pulses;
        runs.tick(level,now);
        runs.tick(level,now);
    }

    private void burst(Cow near,Cow far,ServerPlayer visitor) {
        near.setHealth(2);
        far.setHealth(2);
        if (visitor==null) power(true);
        else {
            visitor.setHealth(4);
            visitor.move(MoverType.SELF,new Vec3(0,-.1,0));
        }
        // The first wave lands immediately, then the original gaps are 3 and 4 ticks.
        for (int t=0;t<=9;t++) {
            if (t==1) place(near,pos.south(3).east(2));
            if (t==5) place(near,pos.south(3));
            if (visitor==null) ActionSites.power(level,pos);
            else ActionSites.stepped(level,pos,visitor);
            if (t>0) tick();
            h.assertTrue(near.getHealth()==(t<7 ? 3 : 6) && far.getHealth()==(t<3 ? 2 : 4),
                    (visitor==null ? "Power" : "Step")+" tick "+t+" near="+near.getHealth()+" far="+far.getHealth());
            h.assertTrue(owner.getHealth()==4 && (visitor==null || visitor.getHealth()==4),"Healed owner or visitor");
        }
        if (visitor==null) power(false);
        h.assertTrue(!PulseRuns.bound(level,pos),"Spent waves remained on stone");
    }

    void transfer() {
        record(true);
        var donor=held(owner,tool);
        var slot="user/heal"+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_HEAL));
        var sheet=take(h,donor,"hold_heal/item",slot);
        String ticket=ConceptRules.key(sheet);
        record(false);
        var paper=held(owner,sheet);
        var row=ConceptRules.entries(paper).stream().filter(WavePicker::cadence).findFirst().orElseThrow();
        var packet=new SeverTraitRequestPacket(paper.mode(),0,paper.pos(),row.kind(),row.traitBit(),row.keyId(),0);
        h.assertTrue(row.keyId().endsWith("/0") && ConceptRules.cut(paper,packet),"Missing whole-burst cadence");
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        give(h,stone.on(Direction.SOUTH),reload(sheet));
        edit("blockedge",0,2);
        edit("recipient",0,2);
        var near=witness(3);
        var far=witness(6);
        var visitor=player(h,pos.above());
        level.addNewPlayer(visitor);
        try {
            burst(near,far,null);
            edit("blockedge",2,1);
            burst(near,far,visitor);
            var back=take(h,stone,"take/hold_heal","");
            h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.read(stone)==null,"Stone retained or lost grant");
            near.setHealth(2);
            far.setHealth(2);
            var another=player(h,pos.above());
            another.move(MoverType.SELF,new Vec3(0,-.1,0));
            power(true);
            for (int t=0;t<9;t++) tick();
            h.assertTrue(near.getHealth()==2 && far.getHealth()==2 && visitor.getHealth()==4,"Detached stone still fired");
            give(h,donor,reload(back));
            h.assertTrue(!ToolRatings.altered(tool),"Original remained severed");
            record(true);
        } finally {
            level.removePlayerImmediately(visitor,Entity.RemovalReason.DISCARDED);
            near.discard();
            far.discard();
        }
        System.out.println("BURST_PLATE_HEAL controlled=1,2,3 offsets=0,3,7 power=near/far/near step=near/far/near repeat=0 visitor=0 detached=0 ticket=1");
        h.succeed();
    }
}
