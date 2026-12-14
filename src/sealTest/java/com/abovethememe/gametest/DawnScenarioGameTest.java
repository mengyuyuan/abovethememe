package com.abovethememe.gametest;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.anomaly.AnomalyRules;
import com.abovethememe.core.authorbrush.*;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.network.StoryProofPacket;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;

import static com.abovethememe.core.authorbrush.StoryProof.*;

final class DawnScenarioGameTest {
    private final GameTestHelper h;
    private final ServerLevel sl;
    private final ServerPlayer a,b;
    private final BlockPos west,east;
    private final String phrase=DawnClause.read(DawnClause.SAMPLE).revise();
    private final boolean requireOp=ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.get();

    DawnScenarioGameTest(GameTestHelper h) {
        this.h=h;
        sl=h.getLevel();
        a=writer();
        b=writer();
        west=h.absolutePos(new BlockPos(2,2,2));
        east=west.east(5);
        floor(west);
        floor(east);
    }
    ServerPlayer writer() {
        var p=KnifeRuleGameTest.actor(h);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        return p;
    }
    void floor(BlockPos center) {
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++)
            sl.setBlockAndUpdate(center.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        sl.setBlockAndUpdate(center,Blocks.BELL.defaultBlockState());
    }
    void check(boolean ok,String msg) { h.assertTrue(ok,msg); }
    StoryProofPacket see(ServerPlayer author,String line) { return review(author,READ,line,""); }
    StoryProofPacket pick(ServerPlayer p,int index,BlockPos block) {
        p.moveTo(block.getX()+.5,block.getY()+1.5,block.getZ()+.5,0,90);
        p.setXRot(90);
        return review(p,index,phrase,"");
    }
    void write(ServerPlayer author,BlockPos bell) {
        pick(author,BELL,bell);
        pick(author,CORNER_A,bell.north().west().below());
        var proof=pick(author,CORNER_B,bell.south().east().below());
        check((proof.flags()&READY)!=0,"Incomplete court "+proof);
        var result=review(author,WRITE,phrase,proof.receipt());
        check((result.flags()&LISTENING)!=0,"Failed to bind "+result);
        check((review(author,WRITE,phrase,proof.receipt()).flags()&DONE)==0,"Replayed receipt");
    }
    void ring(BlockPos bell) {
        check(((BellBlock)Blocks.BELL).attemptToRing(a,sl,bell,Direction.NORTH),"Bell did not ring");
    }
    Mob fall(int x,int z) {
        var cow=h.spawnWithNoFreeWill(EntityType.COW,x,2,z);
        cow.setHealth(0);
        cow.die(cow.damageSources().generic());
        return cow;
    }
    void rules() {
        long day=sl.getDayTime();
        String two=phrase.replace("三次","两次");
        ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.set(false);
        try {
            write(a,west);
            write(b,east);
            ring(west);
            ring(west);
            check(see(a,phrase).status().contains("1/3") && see(b,phrase).status().contains("0/3"),"Same tick or wrong bell");
            var stale=see(b,phrase);
            var fresh=see(b,two);
            check(review(b,WRITE,two,fresh.receipt()).status().contains("0/2"),"Rewrite not applied");
            check(!review(a,WITHDRAW,phrase,stale.receipt()).status().isBlank(),"Foreign draft revoked");
            check(!DawnBook.held(fall(3,2)),"Premature hold");
            String law="善良代偿律";
            AnomalyRules.write(a,law,true);
            AnomalyRules.write(b,law,true);
            AnomalyRules.write(a,law,false);
            var sample=h.spawnWithNoFreeWill(EntityType.COW,4,2,2);
            check(AnomalyRules.spareLastGift(sl,sample),"Later source lost");
            AnomalyRules.write(b,law,false);
            check(!AnomalyRules.spareLastGift(sl,sample),"Law did not clear");
            sample.discard();
        } finally { ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.set(requireOp); }
        h.runAfterDelay(2,()->{
            ring(west);
            ring(east);
            check(!DawnBook.held(fall(3,3)),"Second strike already held");
        });
        h.runAfterDelay(4,()->{
            ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.set(false);
            try {
                ring(west);
                check(!DawnBook.held(fall(7,3)),"Wrong courtyard");
                var victim=fall(2,3);
                check(DawnBook.held(victim) && victim.isAlive(),"First death not held");
                check(!DawnBook.held(fall(1,2)),"Held more than one");
                var live=see(a,phrase);
                check((live.flags()&HELD)!=0,"No held controls");
                boolean authorized=ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.get();
                try {
                    ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.set(false);
                    check((review(a,SAVE,phrase,live.receipt()).flags()&DONE)==0 && DawnBook.held(victim),"Unauthorized save");
                    ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.set(true);
                    check((review(a,SAVE,phrase,see(a,phrase).receipt()).flags()&DONE)!=0 && !DawnBook.held(victim)
                            && victim.getHealth()==victim.getMaxHealth(),"Could not save");
                } finally { ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.set(authorized); }
                ring(east);
                var held=fall(8,2);
                check(DawnBook.held(held),"B lost own page");
                var before=see(b,two);
                var result=review(b,WITHDRAW,two,before.receipt());
                check((result.flags()&DONE)!=0 && (result.flags()&CAN_SAVE)==0,"Missing settlement");
                WorldConceptHandler.createTimeStopZone(sl,held.position(),1.5f,8,null,null);
                sl.setDayTime(day+48000);
                DawnBook.tick(sl.getServer());
                check(DawnBook.held(held) && held.isAlive(),"Settled while time stopped");
                h.runAfterDelay(14,()->{
                    check(!held.isAlive() && !DawnBook.held(held) && victim.isAlive(),"Bad settlement after thaw");
                    sl.setDayTime(day);
                    System.out.println("DAWN_DUO clocks=2 courts=2 writers=2 dedup=1 early=0 wrong=0 quota=1 save=1 settled=1 source=1");
                    h.succeed();
                });
            } finally { ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.set(requireOp); }
        });
    }

    void preview() {
        ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.set(false);
        try {
            var state=AuthorRealityWorldData.get(sl.getServer()).getOrCreatePlayerState(a.getUUID());
            int start=state.getTension();
            for (String line:new String[]{DawnClause.SAMPLE,"它死了","给我施加状态 missing_mod:lost","模组 missing_mod 不再生成",phrase}) {
                var proof=see(a,line);
                check((proof.flags()&READY)==0 && !proof.note().isBlank(),"Missing diagnostic "+line+proof);
                check((review(a,WRITE,line,proof.receipt()).flags()&DONE)==0,"Blocked draft accepted "+line);
            }
            check(see(a,"月下山河静").details().contains("仅旁白"),"Narration missing");
            check(StoryScriptCompiler.compile(phrase+"杀死周围怪物").stream().noneMatch(StoryScriptCompiler.StoryBeat::understood),
                    "Trailing verb escaped");
            check(state.getTension()==start && see(a,phrase).status().isBlank(),"Preview spent tension or armed");
            var server=sl.getServer();
            var data=AuthorRealityWorldData.get(server);
            double base=data.getGlobalDamageScale();
            String key="global_damage_scale";
            String undo="撤回本人法则 "+key;
            check(AuthoredLaws.apply(server,a,key,"0.125"),"Source A");
            var receipt=see(a,undo).receipt();
            check(AuthoredLaws.apply(server,b,key,"2.0"),"Source B");
            check((review(a,WRITE,undo,receipt).flags()&DONE)==0,"Stale law receipt");
            check((review(a,WRITE,undo,see(a,undo).receipt()).flags()&DONE)!=0
                    && data.getGlobalDamageScale()==2.0,"Hidden source changed top");
            check((review(b,WRITE,undo,see(b,undo).receipt()).flags()&DONE)!=0
                    && data.getGlobalDamageScale()==base,"Resurrected A");
            check(AuthoredLaws.apply(server,a,key,"0.25") && AuthoredLaws.apply(server,b,key,"1.75"),"Layering");
            review(b,WRITE,undo,see(b,undo).receipt());
            check(data.getGlobalDamageScale()==0.25,"Earlier source not restored");
            data.setGlobalDamageScale(0.5);
            review(a,WRITE,undo,see(a,undo).receipt());
            check(data.getGlobalDamageScale()==0.5,"External edit overwritten");
            data.setGlobalDamageScale(base);
            System.out.println("DAWN_LAW stale=blocked firstRemoved=2.0 lastRemoved=base prior=0.25 external=0.5");
            write(a,west);
            ring(west);
            check((review(a,WITHDRAW,phrase,see(a,phrase).receipt()).flags()&DONE)!=0,"Cannot withdraw");
            ring(west);
            check(see(a,phrase).status().isBlank(),"Stale listener");
            write(a,east);
            sl.removeBlock(east,false);
            floor(east);
            ring(east);
            check(see(a,phrase).status().contains("0/3"),"Replacement bell inherited strikes");
            review(a,WITHDRAW,phrase,see(a,phrase).receipt());
            System.out.println("DAWN_PROOF person=blocked vague=blocked registry=blocked mod=blocked missing=blocked narration=1 spent=0 replaced=0 revoked=1");
        } finally { ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.set(requireOp); }
        h.succeed();
    }
}
