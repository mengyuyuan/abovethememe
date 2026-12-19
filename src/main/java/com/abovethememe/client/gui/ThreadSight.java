package com.abovethememe.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import static com.abovethememe.client.gui.ThreadCanvas.clamp;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Local projection only. No ray cast or inspection packet is sent while aiming. */
final class ThreadSight {
    private ThreadSight() {}

    static boolean anchored(int entityId) {
        return Minecraft.getInstance().screen instanceof TraitSeverScreen view && view.focusedOn(entityId);
    }

    record Anchor(float x, float y, float span) {}

    static Anchor project(int mode,int id,BlockPos pos,int w,int h) {
        var level = Minecraft.getInstance().level;
        Vec3 world = null;
        double height = 1;
        if (mode == MODE_BLOCK) world = Vec3.atCenterOf(pos);
        else if (level != null && (mode == MODE_ENTITY || mode == MODE_ITEM_ENTITY)) {
            var entity = level.getEntity(id);
            if (entity != null) {
                height = entity.getBbHeight();
                world = entity.getPosition(ThreadMesh.partial()).add(0,mode==MODE_ITEM_ENTITY ? .21 : height*.55,0);
            }
        }
        var p = world == null ? null : ThreadMesh.project(world,w,h);
        if (p == null) return new Anchor(w*.5f,h*.5f,12);
        var top = ThreadMesh.project(world.add(0,height*.32,0),w,h);
        float span = top==null ? 8 : clamp(Math.abs(p.y-top.y),6,h*.19f);
        return new Anchor(clamp(p.x,8,w-8),clamp(p.y,12,h-18),span);
    }
}
