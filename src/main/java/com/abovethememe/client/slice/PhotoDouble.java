package com.abovethememe.client.slice;

import com.abovethememe.core.conceptknife.LivingGate;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.nbt.CompoundTag;

/** A local rendering stand-in. Its appearance has no server link or gameplay capability. */
public final class PhotoDouble extends RemotePlayer {
    private int gate,fluid,tint;
    private float gateYaw,age;

    public PhotoDouble(ClientLevel level,GameProfile profile) { super(level,profile); }

    public void show(CompoundTag frame) {
        int portal=frame.getInt("GateView"),liquid=frame.getInt("FluidView");
        gate=portal>=LivingGate.NETHER_X && portal<=LivingGate.GATEWAY ? portal : 0;
        fluid=liquid==LivingLiquefactionHandler.LIQUID_WATER || liquid==LivingLiquefactionHandler.LIQUID_LAVA ? liquid : 0;
        tint=frame.contains("FluidTint") ? frame.getInt("FluidTint") : -1;
        age=frame.getInt("ViewTick");
        gateYaw=frame.getFloat("GateYaw");
    }

    public void animate(float tick,float yaw) { age=tick; gateYaw=yaw; }

    public void useProgress(int remaining) {
        if (isUsingItem()) useItemRemaining=Math.max(0,remaining);
    }

    public boolean shaped() { return gate!=0 || fluid!=0; }

    public float pictureWidth() {
        if (gate==LivingGate.END) return 3;
        if (gate==LivingGate.NETHER_X || gate==LivingGate.NETHER_Z) return 2;
        return shaped()?1:getBbWidth();
    }
    public float pictureHeight() {
        if (gate==LivingGate.END) return .14f;
        if (gate==LivingGate.NETHER_X || gate==LivingGate.NETHER_Z) return 3.02f;
        return shaped()?1.02f:getBbHeight();
    }

    void draw(PoseStack stack,MultiBufferSource out,int light) {
        stack.pushPose();
        try {
            if (gate!=0) new GateMesh(stack,out).draw(this,gate,age,gateYaw);
            else FluidBlockView.draw(this,tint,fluid,age,1,stack,out,light);
        } finally { stack.popPose(); }
    }
}
