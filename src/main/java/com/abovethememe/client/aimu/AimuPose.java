package com.abovethememe.client.aimu;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.client.slice.EntitySliceRenderHandler;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.network.AimuPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The server chooses a gesture and witness. Restore the shared player model after rendering. */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class AimuPose {
    private static final int DURATION = 50;
    private record Cue(int entityId,long end,float yaw,int gesture,long released,int duration) {
        float weight(long now,float partial) {
            return duration==0?1:1-ease(now-released+partial,0,duration);
        }
        boolean expired(long now) {
            return now>=end || duration!=0 && now-released>=duration;
        }
    }
    private static final Map<UUID, Cue> cues = new HashMap<>();

    private AimuPose() {}

    public static void accept(AimuPacket packet) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (packet.poseTicks() == 0) {
            var old = cues.get(packet.uuid());
            if (old==null || old.entityId!=packet.entityId()) return;
            // Removing or hollowing the actual decal must also remove the pose.
            if (!packet.worn() || !packet.intact() || !packet.active()) cues.remove(packet.uuid());
            else if (old.duration==0) cues.put(packet.uuid(),new Cue(old.entityId,old.end,old.yaw,old.gesture,
                    level.getGameTime(),packet.impact()?4:7));
            return;
        }
        // A tracking packet can precede the player's spawn packet.
        cues.put(packet.uuid(), new Cue(packet.entityId(), level.getGameTime() + packet.poseTicks(), packet.poseYaw(),packet.gesture(),0,0));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || cues.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        if (level == null) cues.clear();
        else cues.values().removeIf(cue -> cue.expired(level.getGameTime()));
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer p)) return;
        var cue = cues.get(p.getUUID());
        if (cue != null && cue.entityId == p.getId()) cues.remove(p.getUUID());
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) cues.clear();
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { cues.clear(); }

    /** Vanilla shares one model among players of the same skin type. Save only fields we edit. */
    public static final class Snapshot {
        private final ModelPart[] parts;
        private final PartPose[] poses;

        private Snapshot(PlayerModel<?> m) {
            parts = new ModelPart[]{m.head, m.body, m.leftArm, m.rightArm, m.leftLeg, m.rightLeg,
                    m.hat, m.jacket, m.leftSleeve, m.rightSleeve, m.leftPants, m.rightPants};
            poses = new PartPose[parts.length];
            for (int i = 0; i < parts.length; i++) poses[i] = parts[i].storePose();
        }

        public void restore() {
            for (int i = 0; i < parts.length; i++) {
                var pose = poses[i];
                // ModelPart.loadPose also resets scale, which might belong to another renderer.
                parts[i].setPos(pose.x, pose.y, pose.z);
                parts[i].setRotation(pose.xRot, pose.yRot, pose.zRot);
            }
        }
    }

    private static float ease(float tick, float start, float end) {
        float u = Mth.clamp((tick - start) / (end - start), 0, 1);
        return u * u * (3 - 2 * u);
    }

    @Nullable
    public static Snapshot animate(AbstractClientPlayer player, PlayerModel<?> model, PoseStack stack, float partial) {
        var cue = cues.get(player.getUUID());
        if (cue == null || cue.entityId != player.getId() || !player.isAlive() || player.isSpectator()
                || player.getPose() != Pose.STANDING || player.isPassenger() || player.isUsingItem()
                || player.isFallFlying() || player.isSwimming()
                || (player == Minecraft.getInstance().player && !player.onGround())
                || Flat2dCapabilityProvider.get(player).map(IFlat2dCapability::is2d).orElse(false)
                || EntitySliceRenderHandler.resolveLiquidFormForRender(player) != LivingLiquefactionHandler.LIQUID_NONE)
            return null;
        long now=player.level().getGameTime();
        float tick=DURATION-(cue.end-now)+partial;
        float weight=cue.weight(now,partial);
        if (tick<=0 || tick>=DURATION || weight<=0) return null;

        var snapshot = new Snapshot(model);
        float turn = weight * ease(tick, 0, 13) * (1 - ease(tick, 39, 50));
        float lean = ease(tick, 8, 21) * (1 - ease(tick, 36, 46));
        float glance = ease(tick, 14, 24) * (1 - ease(tick, 35, 44));
        // Preserve the stride as the actor walks off. Only fold into open space.
        double dx=player.getX()-player.xo, dz=player.getZ()-player.zo;
        float walking=ease((float)Math.sqrt(dx*dx+dz*dz),.015f,.16f);
        float direction=cue.yaw+(cue.gesture==0?0:180);
        float facing=direction*Mth.DEG_TO_RAD;
        var shoulders=player.getBoundingBox().contract(0,-.76,0).deflate(.02);
        boolean open=player.level().noCollision(player,shoulders.move(-.39*Mth.sin(facing),0,.39*Mth.cos(facing)));
        lean*=(1-.8f*walking)*(open?1:.24f);
        glance*=1-.55f*walking;
        float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        float angle = Mth.wrapDegrees(direction - yaw);
        // After vanilla's mirrored model scale, positive local Y corresponds to a clockwise world turn.
        stack.mulPose(Axis.YP.rotationDegrees(turn * angle));
        float side = (player.getUUID().getLeastSignificantBits() & 1) == 0 ? 1 : -1;
        float step = cue.duration==0?Mth.sin(turn * Mth.TWO_PI) * Math.abs(angle) / 180f:0;
        if (cue.gesture != 0) {
            AimuGestures.perform(model,cue.gesture,tick,turn,lean,glance,side,step,walking);
        } else {
            float pitch = .81f * lean;
            float twist = .26f * side * glance;
            float hipZ = 3.65f * lean;
            float stance = -.31f * lean;
            float hipY = 24 - 12 * Mth.cos(stance);
            float sin = Mth.sin(pitch), cos = Mth.cos(pitch);
            float st = Mth.sin(twist), ct = Mth.cos(twist);

            // Model Y points down. Rotate around the hips so feet stay planted and the neck
            // and arm sockets follow the torso instead of splitting at the waist.
            float x = -12 * sin * st, y = hipY - 12 * cos, z = hipZ - 12 * sin * ct;
            blend(model.body, turn, x, y, z, pitch, twist, 0);
            blend(model.head, turn, x, y, z, .22f * lean - .31f * glance, side * 1.48f * glance, side * .11f * glance);
            for (int sign = -1; sign <= 1; sign += 2) {
                float lift = Math.max(0, sign * step);
                var leg = sign < 0 ? model.rightLeg : model.leftLeg;
                blend(leg, turn*(1-walking), 1.9f * sign, hipY - lift, hipZ, stance - .24f * lift, -.08f * sign * lean, -.08f * sign * lean);
                var arm = sign < 0 ? model.rightArm : model.leftArm;
                float reach = 5 * sign;
                float sweep = open && side == sign ? .29f * ease(tick, 18, 26) * (1 - ease(tick, 27, 34)) : 0;
                blend(arm, turn, x + reach * ct + 2 * sin * st, y + 2 * cos, z - reach * st + 2 * sin * ct,
                        .34f * lean + .22f * sign * step + sweep, twist, -sign * (.11f + .33f * lean + sweep));
            }
        }
        follow(model.hat, model.head);
        follow(model.jacket, model.body);
        follow(model.leftSleeve, model.leftArm);
        follow(model.rightSleeve, model.rightArm);
        follow(model.leftPants, model.leftLeg);
        follow(model.rightPants, model.rightLeg);
        return snapshot;
    }

    static void blend(ModelPart part, float t, float x, float y, float z, float rx, float ry, float rz) {
        part.setPos(Mth.lerp(t,part.x,x), Mth.lerp(t,part.y,y), Mth.lerp(t,part.z,z));
        part.setRotation(Mth.lerp(t,part.xRot,rx), Mth.lerp(t,part.yRot,ry), Mth.lerp(t,part.zRot,rz));
    }

    private static void follow(ModelPart target, ModelPart anchor) {
        target.setPos(anchor.x, anchor.y, anchor.z);
        target.setRotation(anchor.xRot, anchor.yRot, anchor.zRot);
    }
}
