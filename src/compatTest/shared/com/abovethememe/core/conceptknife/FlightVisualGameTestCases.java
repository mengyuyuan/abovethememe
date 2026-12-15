package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.HitMediaGameTest.HitMediaWitness;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.FlightVisualPacket;
import com.abovethememe.network.FlightVisualPacket.Sample;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Set;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Controlled client reports, real server-side sampling, cutting and outgoing particle packets. */
final class FlightVisualGameTestCases {
    private static final ResourceLocation CRIT=ResourceLocation.tryParse("minecraft:crit");
    private static final ResourceLocation HEART=ResourceLocation.tryParse("minecraft:heart");
    private static final UUID NO_TOKEN=new UUID(0,0);
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,other;
    private final ItemStack tool;
    private final String slot;

    FlightVisualGameTestCases(GameTestHelper h,String name) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        other=player(h,owner.blockPosition().south(4));
        other.setYRot(-90);
        other.setYHeadRot(-90);
        tool=HeldPulseGameTest.donor();
        ConceptRules.write(tool).putString("mode","flight_visual_"+name+"_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
        slot=CRIT+FlightImpact.suffix(tool,Part.USE_SHOT,"minecraft:arrow");
    }

    private Arrow useControlled() {
        var arrow=EntityType.ARROW.create(level);
        arrow.setOwner(owner);
        arrow.setPos(owner.getX(),owner.getEyeY(),owner.getZ()+.5);
        arrow.setDeltaMovement(0,0,1);
        arrow.setCritArrow(true);
        try (var scope=AbilitySource.enter(owner,tool,-1)) {
            h.assertTrue(UseEmissions.invoke(tool,owner,false,true,()->level.addFreshEntity(arrow)),
                    "Failed to launch critical arrow");
        }
        return arrow;
    }

    private FlightVisualPacket request(Arrow arrow) {
        var packet=FlightVisuals.request(owner,arrow);
        h.assertTrue(packet!=null && packet.entityId()==arrow.getId() && packet.entityUUID().equals(arrow.getUUID())
                && !NO_TOKEN.equals(packet.token()) && packet.hidden().isEmpty(),"Wrong observation "+packet);
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            FlightVisualPacket.encode(packet,buf);
            var decoded=FlightVisualPacket.decode(buf);
            h.assertTrue(packet.equals(decoded) && !buf.isReadable(),"Observation packet changed");
            return decoded;
        } finally { buf.release(); }
    }

    private static Sample frame(UUID token,ResourceLocation id,float y) {
        return new Sample(token,id,new float[]{0,y,0,0,.125f,0});
    }

    private void accept(UUID token) {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            Sample.encode(frame(token,CRIT,.25f),buf);
            FlightVisuals.sample(owner,Sample.decode(buf));
            h.assertTrue(!buf.isReadable() && slots().equals(Set.of(slot)),"Wrong critical trail "+slots());
        } finally { buf.release(); }
    }

    private Set<String> slots() { return HitEffects.slots(level,tool,Part.SHOT_PARTICLE); }

    void validate() {
        var old=useControlled();
        UUID expired;
        try {
            expired=request(old).token();
            h.assertTrue(expired.equals(request(old).token()),"Duplicate request issued another token");
        } finally { old.discard(); }
        var current=useControlled();
        try {
            var token=request(current).token();
            h.assertTrue(!expired.equals(token),"Launch token reused");
            FlightVisuals.sample(owner,frame(expired,CRIT,.25f));
            h.assertTrue(slots().isEmpty(),"Removed arrow still accepted reports");
            FlightVisuals.sample(other,frame(token,CRIT,.25f));
            h.assertTrue(slots().isEmpty(),"Other player contributed a trail");
            FlightVisuals.sample(owner,frame(token,HEART,.25f));
            h.assertTrue(slots().isEmpty(),"An arrow learned a heart particle");
            for (float bad:new float[]{Float.NaN,Float.POSITIVE_INFINITY}) {
                try {
                    frame(token,CRIT,bad);
                    h.assertTrue(false,"Non-finite coordinate accepted");
                } catch (IllegalArgumentException expected) {
                    h.assertTrue(slots().isEmpty(),"Malformed frame affected the tool");
                }
            }
            // Rejected reports must leave the real owner's first sample available.
            accept(token);
            var first=HitEffects.observed(level,tool,Part.SHOT_PARTICLE,slot).copy();
            FlightVisuals.sample(owner,frame(token,CRIT,.75f));
            h.assertTrue(first.equals(HitEffects.observed(level,tool,Part.SHOT_PARTICLE,slot)),
                    "A second report changed the recorded trail");
        } finally { current.discard(); }
        System.out.println("FLIGHT_VISUAL_VALIDATE controlled codec=1 token_reused_per_entity=1 wrong_user=0 heart=0 nan_inf=0 stale=0 crit=1 duplicate=0");
        h.succeed();
    }

    void transfer() {
        var first=useControlled();
        try { accept(request(first).token()); }
        finally { first.discard(); }
        var source=held(owner,tool);
        var paper=take(h,source,"shot_particle/item",slot);
        var cut=useControlled();
        try {
            var hidden=FlightVisuals.request(owner,cut);
            h.assertTrue(cut.isCritArrow() && hidden!=null && hidden.hidden().equals(Set.of(CRIT)),
                    "Missing visual cut or lost critical hit "+hidden);
            var stick=new ItemStack(Items.STICK);
            give(h,held(owner,stick),reload(paper));
            stick=reload(stick);
            other.setItemInHand(MAIN_HAND,stick);
            var cow=EntityType.COW.create(level);
            cow.moveTo(other.getX()+3,other.getEyeY()-cow.getEyeHeight(),other.getZ(),90,0);
            try (var probe=new HitMediaWitness(owner)) {
                h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,other,32)==cow,
                        "Missing new target");
                stick.use(level,other,MAIN_HAND);
                var packets=probe.particles.stream().filter(p->p.getParticle()==ParticleTypes.CRIT).toList();
                h.assertTrue(packets.size()==1 && cow.getHealth()==cow.getMaxHealth(),"Wrong replay "+packets);
                var p=packets.get(0);
                h.assertTrue(p.getCount()==0 && p.getMaxSpeed()==1 && p.getYDist()==.125f
                        && cow.position().add(0,.25,0).distanceToSqr(p.getX(),p.getY(),p.getZ())<.001,
                        "Critical trail lost its offset or velocity");
                give(h,source,take(h,held(owner,stick),"take/shot_particle",""));
                probe.particles.clear();
                stick.use(level,other,MAIN_HAND);
                h.assertTrue(probe.particles.stream().noneMatch(a->a.getParticle()==ParticleTypes.CRIT),"Old stick fired");
            } finally { cow.discard(); }
            var restored=useControlled();
            try {
                var next=FlightVisuals.request(owner,restored);
                h.assertTrue(!ToolRatings.altered(tool) && restored.isCritArrow() && (next==null || next.hidden().isEmpty()),
                        "New launch retained a hidden trail");
                var stillCut=FlightVisuals.request(owner,cut);
                h.assertTrue(stillCut!=null && stillCut.hidden().contains(CRIT),"Return changed the in-flight arrow");
            } finally { restored.discard(); }
        } finally { cut.discard(); }
        System.out.println("FLIGHT_VISUAL_TRANSFER controlled sample=crit hidden=0/1/0 critical_flag=kept stick=1/0 offset=.25 velocity=.125 snapshot=1");
        h.succeed();
    }
}
