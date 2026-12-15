package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.FlightRhythmPacket;
import com.abovethememe.network.FlightRhythmPacket.Trail;
import com.abovethememe.network.FlightVisualPacket.Sample;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Controlled client feedback, real launch, grant, trigger and restore paths. */
final class FlightRhythmGameTestCases {
    private static final ResourceLocation CRIT=ResourceLocation.tryParse("minecraft:crit");
    private static final ResourceLocation BUBBLE=ResourceLocation.tryParse("minecraft:bubble");
    private static final byte[] COUNTS={2,0,1,2};
    private static final float[] FRAMES={0,.25f,0,0,.125f,0, .5f,0,-.25f,0,0,-.125f};
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool=HeldPulseGameTest.donor();
    private final String slot;
    private String ticket;

    FlightRhythmGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        user=player(h,h.absolutePos(new BlockPos(3,4,6)));
        user.setYRot(-90);
        user.setYHeadRot(-90);
        ConceptRules.write(tool).putString("mode","flight_rhythm_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
        slot=CRIT+FlightImpact.suffix(tool,Part.USE_SHOT,"minecraft:arrow");
    }

    private Arrow launch() {
        var shot=EntityType.ARROW.create(level);
        shot.setOwner(owner);
        shot.setPos(owner.getX(),owner.getEyeY(),owner.getZ()+.5);
        shot.setDeltaMovement(0,0,1);
        shot.setCritArrow(true);
        try (var scope=AbilitySource.enter(owner,tool,-1)) {
            h.assertTrue(UseEmissions.invoke(tool,owner,false,true,()->level.addFreshEntity(shot)),"Arrow launch failed");
        }
        return shot;
    }

    private static void tick(Arrow shot) {
        shot.tickCount++;
        FlightImpact.tick(shot,()->{});
    }

    private ListTag rows() {
        var rows=HitEffects.observed(level,tool,Part.SHOT_PARTICLE,slot);
        h.assertTrue(rows!=null && rows.size()==1,"Missing critical trail "+slot);
        return rows;
    }

    private FlightRhythmPacket report(UUID token) {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            FlightRhythmPacket.encode(new FlightRhythmPacket(token,CRIT,COUNTS),buf);
            var packet=FlightRhythmPacket.decode(buf);
            h.assertTrue(!buf.isReadable() && packet.token().equals(token) && packet.particle().equals(CRIT)
                    && Arrays.equals(COUNTS,packet.counts()),"Bad rhythm codec");
            return packet;
        } finally { buf.release(); }
    }

    private void record(boolean negatives) {
        var shot=launch();
        try {
            var token=FlightVisuals.request(owner,shot).token();
            tick(shot);
            FlightVisuals.sample(owner,new Sample(token,CRIT,FRAMES));
            var first=rows().copy();
            h.assertTrue(!first.getCompound(0).contains("above$trail")
                    && first.getCompound(0).getIntArray("frames").length==16
                    && FlightTrails.playback(owner,user,first)==null,"Initial burst incorrectly timed");
            if (negatives) {
                var future=new byte[80];
                future[0]=2;
                future[79]=1;
                FlightVisuals.rhythm(owner,new FlightRhythmPacket(token,CRIT,future));
                h.assertTrue(first.equals(rows()),"Accepted a timeline ahead of the arrow");
            }
            for (int i=0;i<COUNTS.length;i++) tick(shot);
            var packet=report(token);
            if (negatives) {
                FlightVisuals.rhythm(user,packet);
                FlightVisuals.rhythm(owner,new FlightRhythmPacket(token,BUBBLE,COUNTS));
                FlightVisuals.rhythm(owner,new FlightRhythmPacket(token,CRIT,new byte[]{1,1}));
                h.assertTrue(first.equals(rows()) && HitEffects.slots(level,tool,Part.SHOT_PARTICLE).equals(Set.of(slot)),
                        "Different owner, unsampled type or mismatched first count changed the burst");
                var prefix=new byte[]{2,0,1};
                FlightVisuals.rhythm(owner,new FlightRhythmPacket(token,CRIT,prefix));
                FlightVisuals.rhythm(owner,new FlightRhythmPacket(token,CRIT,new byte[]{2,1,1,2}));
                h.assertTrue(Arrays.equals(prefix,rows().getCompound(0).getByteArray("above$trail")),
                        "Extension replaced a confirmed gap");
            }
            if (negatives) shot.discard(); // final report races an external removal
            FlightVisuals.rhythm(owner,packet);
            var timed=rows().copy();
            h.assertTrue(Arrays.equals(COUNTS,timed.getCompound(0).getByteArray("above$trail"))
                    && Arrays.equals(first.getCompound(0).getIntArray("frames"),timed.getCompound(0).getIntArray("frames")),
                    "Lost first burst or gap");
            if (negatives) {
                FlightVisuals.rhythm(owner,packet);
                FlightVisuals.rhythm(owner,new FlightRhythmPacket(token,CRIT,new byte[]{2,2}));
                h.assertTrue(timed.equals(rows()),"Repeated receipt rewrote the timeline");
            }
        } finally { shot.discard(); }
    }

    void validate() {
        record(true);
        playback(owner,user,rows());
        System.out.println("FLIGHT_RHYTHM_VALIDATE controlled first=2 counts=2,0,1,2 codecs=2 future=0 foreign=0 bubble=0 mismatch=0 duplicate=0 late_finish=1 launch_height=1");
        h.succeed();
    }

    private void playback(LivingEntity actor,LivingEntity target,ListTag rows) {
        var packet=FlightTrails.playback(actor,target,rows);
        h.assertTrue(packet!=null,"No trail for "+target);
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            Trail.encode(packet,buf);
            var decoded=Trail.decode(buf);
            var expected=FRAMES.clone();
            expected[1]+=owner.getEyeHeight();
            expected[7]+=owner.getEyeHeight();
            h.assertTrue(!buf.isReadable() && decoded.userId()==actor.getId() && decoded.userUUID().equals(actor.getUUID())
                    && decoded.targetId()==target.getId() && decoded.targetUUID().equals(target.getUUID())
                    && CRIT.equals(decoded.particle()) && Arrays.equals(COUNTS,decoded.counts())
                    && Arrays.equals(expected,decoded.frames()) && decoded.anchor()==null,"Wrong trail for "+target);
            var site=actor.position().add(1.125,2.5,-3.75);
            Trail.encode(FlightTrails.playback(actor,target,rows,site),buf);
            var landed=Trail.decode(buf);
            h.assertTrue(!buf.isReadable() && site.equals(landed.anchor())
                    && Arrays.equals(COUNTS,landed.counts()) && Arrays.equals(FRAMES,landed.frames()),
                    "Landing trail lost contact coordinates, applied eye height, or changed cadence");
            System.out.println("LANDING_TRAIL_ANCHOR fixed=1 eye_offset=0 rhythm=2,0,1,2 moving=preserved");
        } finally { buf.release(); }
    }

    // Fake players do not track network traffic. Observe the live timeline read
    // inside the grant callback, separately from validating the outgoing payload.
    private static final class Witness extends CompoundTag {
        private final int[] reads;
        Witness(CompoundTag original,int[] reads) {
            this.reads=reads;
            merge(original);
        }
        @Override public CompoundTag copy() { return new Witness(this,reads); }
        @Override public byte[] getByteArray(String key) {
            if ("above$trail".equals(key) && ItemPowerActivation.inCallback()) reads[0]++;
            return super.getByteArray(key);
        }
    }

    private void trigger(String stage,Focus carrier,LivingEntity actor,LivingEntity target,Runnable action) {
        var grants=MiningGrants.read(carrier);
        h.assertTrue(grants!=null && grants.size()==1,"Missing grant on "+stage);
        var key=grants.getAllKeys().iterator().next();
        h.assertTrue(Part.parse(key)==Part.SHOT_PARTICLE,"Wrong grant on "+stage);
        var loaded=HitEffects.read(grants.getCompound(key));
        playback(actor,target,loaded);
        var original=loaded.getCompound(0);
        int[] reads={0};
        loaded.set(0,new Witness(original,reads));
        try {
            action.run();
            h.assertTrue(reads[0]>0,"Timed playback not triggered by "+stage);
        } finally { loaded.set(0,original); }
    }

    private void transfer(Focus previous,Focus next) {
        var paper=take(h,previous,"take/shot_particle","");
        h.assertTrue(ticket.equals(ConceptRules.key(paper)) && MiningGrants.read(previous)==null,
                "Duplicate or changed ticket on "+previous.mode());
        give(h,next,reload(paper));
    }

    void move() {
        record(false);
        var source=held(owner,tool);
        var paper=take(h,source,"shot_particle/item",slot);
        ticket=ConceptRules.key(paper);
        var cut=launch();
        try {
            var mask=FlightVisuals.request(owner,cut);
            h.assertTrue(mask!=null && mask.hidden().equals(Set.of(CRIT)) && cut.isCritArrow(),"Missing critical mask");
        } finally { cut.discard(); }

        var host=new ItemStack(Items.STICK);
        give(h,held(owner,host),reload(paper));
        var stick=reload(host);
        var item=held(owner,stick);
        user.setItemInHand(MAIN_HAND,stick);
        var target=h.spawn(EntityType.COW,new BlockPos(6,4,6));
        target.moveTo(user.getX()+3,user.getEyeY()-target.getEyeHeight(),user.getZ(),0,0);
        h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(level,user,32)==target,"Missing aimed cow");
        trigger("stick",item,user,target,()->stick.use(level,user,MAIN_HAND));

        var body=ConceptRules.entity(owner,user);
        transfer(item,body);
        h.assertTrue(!UseGrants.held(user,stick),"Old stick activated");
        user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        trigger("player",body,user,target,()->h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"No skill"));
        h.assertTrue(target.getHealth()==target.getMaxHealth(),"Trail damaged the target");
        target.discard();

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        var bird=ConceptRules.entity(owner,hen);
        transfer(body,bird);
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Old skill activated");
        trigger("chicken",bird,hen,hen,()->lay(h,hen,hen.blockPosition()));

        var brick=user.blockPosition().below();
        level.setBlockAndUpdate(brick,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,brick);
        transfer(bird,floor);
        hen.discard();
        trigger("block",floor,user,user,()->user.move(MoverType.SELF,new Vec3(0,-.1,0)));

        var apple=new ItemStack(Items.APPLE);
        var food=held(owner,apple);
        transfer(floor,food);
        user.setGameMode(GameType.CREATIVE);
        trigger("apple",food,user,user,()->finish(user,apple));
        var remaining=user.getMainHandItem();
        h.assertTrue(remaining.is(Items.APPLE) && remaining.getCount()==1,"Lost reusable serving");
        transfer(held(owner,remaining),source);
        h.assertTrue(!ToolRatings.altered(tool),"Returned sheet left a cut");
        var restored=launch();
        try {
            var mask=FlightVisuals.request(owner,restored);
            h.assertTrue(restored.isCritArrow() && (mask==null || mask.hidden().isEmpty()),"Mask survived return");
        } finally { restored.discard(); }
        System.out.println("FLIGHT_RHYTHM_ROUTE controlled counts=2,0,1,2 stick=1 skill=1 egg=1 step=1 apple=1 ticket=1 restore=1");
        h.succeed();
    }
}
