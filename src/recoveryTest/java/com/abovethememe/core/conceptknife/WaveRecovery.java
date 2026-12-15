package com.abovethememe.core.conceptknife;

import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ToolRecoveryGameTest.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Run wave_seed and wave_resume in separate game servers on the same world.
 * The handoff file contains player identities and a stale paper only. The
 * world must independently restore the pending cast and its projectile data. */
final class WaveRecovery {
    private static final ToolRatings RULE=new ToolRatings();
    private static final String REST=ToolRatings.PREFIX+PulseRuns.CUT;

    private static ServerPlayer join(GameTestHelper h,UUID id,int z) {
        var user=player(h,id);
        user.setGameMode(GameType.SURVIVAL);
        var pos=h.absolutePos(new BlockPos(5,4,z));
        user.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        user.setYHeadRot(0);
        h.getLevel().addNewPlayer(user);
        h.assertTrue(h.getLevel().getEntity(id)==user,"Missing player "+id);
        return user;
    }

    private static void leave(GameTestHelper h,ServerPlayer user) {
        h.getLevel().removePlayerImmediately(user,Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        h.assertTrue(h.getLevel().getEntity(user.getUUID())==null,"Actor still present");
    }

    private static Snowball check(GameTestHelper h,ServerPlayer owner,boolean replay) {
        var shots=h.getLevel().getEntitiesOfClass(Snowball.class,
                new AABB(h.absolutePos(new BlockPos(5,4,5))).inflate(12),e->!e.isRemoved());
        h.assertTrue(shots.size()==(owner==null ? 0 : 1),"Unexpected wave at test tick "+h.getTick()+" "+shots);
        if (owner==null) return null;
        var shot=shots.get(0);
        h.assertTrue(shot.getOwner()==owner && KnifeCombatMemory.isReplay(shot)==replay
                && shot.distanceToSqr(owner)<9,"Wrong projectile or sender at tick "+h.getTick());
        return shot;
    }

    private static ItemStack take(GameTestHelper h,RuleLayer.Focus focus,String path,String suffix) {
        var keys=ConceptRules.entries(focus).stream().filter(row->!row.severed()
                && row.keyId().startsWith(ToolRatings.PREFIX+path+"/") && row.keyId().endsWith(suffix))
                .map(row->row.keyId().substring(ToolRatings.PREFIX.length())).toList();
        h.assertTrue(keys.size()==1,"Wrong number of matches for "+path+" "+keys);
        var paper=RULE.cut(focus,keys.get(0));
        h.assertTrue(!paper.isEmpty() && RULE.cut(focus,keys.get(0)).isEmpty(),"Failed single cut "+path);
        return paper;
    }

    // Only the emitted projectiles are controlled. Use the normal held
    // callback, detached paper, cadence menu and carrier activation.
    private static void start(GameTestHelper h,ServerPlayer p) {
        var level=h.getLevel();
        var brush=new ItemStack(Items.BRUSH);
        p.setItemInHand(MAIN_HAND,brush);
        p.startUsingItem(MAIN_HAND);
        h.assertTrue(p.getUseItem()==brush && p.getUseItemRemainingTicks()>14,"Cannot start controlled channel");
        for (int tick:new int[]{0,6,14}) {
            int left=p.getUseItemRemainingTicks()-tick;
            try (var source=AbilitySource.enter(p,brush,left)) {
                UseEmissions.tick(brush,p,left,()->{
                    var ball=EntityType.SNOWBALL.create(level);
                    ball.setOwner(p);
                    ball.setPos(p.getEyePosition());
                    ball.setDeltaMovement(0,0,.23);
                    h.assertTrue(level.addFreshEntity(ball),"Sample did not spawn");
                });
            }
            check(h,p,false).discard();
        }
        p.stopUsingItem();
        String suffix=HeldPulse.suffix(UseEmissions.key(brush,ToolRatings.Part.HOLD_SHOT));
        var paper=take(h,ConceptRules.item(p,MODE_OFFHAND_ITEM,brush),"hold_shot/item","minecraft:snowball"+suffix);
        var sheet=ConceptRules.item(p,MODE_OFFHAND_ITEM,paper);
        var row=ConceptRules.entries(sheet).stream().filter(WavePicker::cadence).findFirst().orElseThrow();
        var request=new SeverTraitRequestPacket(sheet.mode(),0,sheet.pos(),row.kind(),row.traitBit(),row.keyId(),0);
        h.assertTrue(ConceptRules.cut(sheet,request),"Cannot enable whole burst");
        var stick=new ItemStack(Items.STICK);
        h.assertTrue(ConceptRules.apply(ConceptRules.item(p,MODE_OFFHAND_ITEM,stick),paper) && paper.isEmpty(),
                "Cannot move burst to stick");
        p.setItemInHand(MAIN_HAND,stick);
        stick.use(level,p,MAIN_HAND);
    }

    static void seed(GameTestHelper h) {
        var source=join(h,UUID.randomUUID(),2);
        var receiver=join(h,UUID.randomUUID(),9);
        start(h,source);
        var first=check(h,source,true);
        var paper=take(h,ConceptRules.self(source),"rest","");
        var state=new CompoundTag();
        state.putUUID("source",source.getUUID());
        state.putUUID("receiver",receiver.getUUID());
        state.put("expired",save(paper));
        h.assertTrue(ConceptRules.apply(ConceptRules.entity(source,receiver),paper) && paper.isEmpty(),
                "Cannot transfer the two remaining shots");
        h.assertTrue(first.getOwner()==source,"In-flight projectile changed owner");
        first.discard();
        h.runAfterDelay(2,()->{
            check(h,null,false);
            leave(h,receiver);
            leave(h,source);
            System.out.println("WAVE_WORLD_SEED controlled=0,6,14 source=1 in_flight=original connected_ticks=2");
            RecoveryStages.finish(h,state);
        });
    }

    static void resume(GameTestHelper h,CompoundTag state) {
        var source=join(h,state.getUUID("source"),2);
        var expired=load(state.getCompound("expired"));
        h.assertTrue(!expired.isEmpty() && !ConceptRules.apply(ConceptRules.self(source),expired),
                "Old ticket resumed twice after restart");
        // The original user is present for longer than the entire burst.
        // No recipient exists until the second login.
        for (int t=1;t<=18;t++) h.runAfterDelay(t,()->check(h,null,false));
        h.runAfterDelay(19,()->{
            var receiver=join(h,state.getUUID("receiver"),9);
            var focus=ConceptRules.self(receiver);
            h.assertTrue(ConceptRules.entries(focus).stream().anyMatch(r->r.keyId().startsWith(REST)),
                    "No restored pending burst for returning player");
            check(h,null,false);
            for (int t=1;t<=17;t++) {
                int offset=t;
                h.runAfterDelay(t,()->{
                    if (offset==4 || offset==12) check(h,receiver,true).discard();
                    else check(h,null,false);
                    if (offset!=17) return;
                    h.assertTrue(ConceptRules.entries(focus).stream().noneMatch(r->r.keyId().startsWith(REST)),
                            "Finished process still available");
                    leave(h,receiver);
                    leave(h,source);
                    System.out.println("WAVE_WORLD_RESUME offline_ticks=19 offline_shots=0 resume=4,12"
                            +" source=1 receiver=2 total=3 expired=blocked remaining=0");
                    RecoveryStages.finish(h,state);
                });
            }
        });
    }
}
