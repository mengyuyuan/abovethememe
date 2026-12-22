package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.BrushTraces.Mark;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.SceneHistory;
import com.abovethememe.core.authorbrush.SceneWriting;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.util.EntityUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.core.authorbrush.InkSentence.*;

/** Targets under one sight line. An incident and a living subject can occupy the same place. */
record SceneFocus(String scope,String address,String expect,String title,Entity entity,BlockPos place,Mark trace) {
    static SceneFocus record(Mark m) {
        return new SceneFocus(LOG,Integer.toString(m.id()),SceneHistory.stamp(m.entry()),TraceStory.tell(m),null,m.pos(),m);
    }
    static SceneFocus log(RealityLogEntry.ClientView e) {
        var visible=WorldWriting.mark(e.id());
        return record(visible!=null?visible:new Mark(e,Minecraft.getInstance().player.blockPosition()));
    }
    static SceneFocus ongoing(Entity e) {
        return new SceneFocus(com.abovethememe.core.authorbrush.LiveScene.NOW,e.getUUID().toString(),"",
                InkMoment.describe(e),e,e.blockPosition(),null);
    }
    String key() { return scope+"@"+address; }
    SceneFocus expected(String stamp) { return new SceneFocus(scope,address,stamp,title,entity,place,trace); }
    static SceneFocus entity(Entity e) {
        if (e instanceof ItemEntity drop)
            return new SceneFocus(DROP,e.getUUID().toString(),BuiltInRegistries.ITEM.getKey(drop.getItem().getItem()).toString(),
                    drop.getItem().getHoverName().getString(),e,null,null);
        return new SceneFocus(e instanceof LivingEntity?BODY:OBJECT,e.getUUID().toString(),"",e.getName().getString(),e,null,null);
    }
    static SceneFocus block(BlockPos p) {
        var b=Minecraft.getInstance().level.getBlockState(p).getBlock();
        return new SceneFocus(BLOCK,p.getX()+","+p.getY()+","+p.getZ(),BuiltInRegistries.BLOCK.getKey(b).toString(),
                b.getName().getString(),null,p.immutable(),null);
    }
    static SceneFocus world() {
        return new SceneFocus(WORLD,"","","天地",null,null,null);
    }
    static SceneFocus otherHand() {
        var player=Minecraft.getInstance().player;
        var stack=player.getMainHandItem().getItem() instanceof AuthorBrushItem?player.getOffhandItem():player.getMainHandItem();
        return stack.isEmpty() || stack.getItem() instanceof AuthorBrushItem?null:
                new SceneFocus(HAND,"",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),stack.getHoverName().getString(),null,null,null);
    }
    static List<SceneFocus> scan(Mark mark) {
        var mc=Minecraft.getInstance();
        var player=mc.player;
        List<SceneFocus> pages=new ArrayList<>();
        Entity moment=mc.screen==null?InkMoment.pick(mc):null;
        if (moment!=null) { pages.add(ongoing(moment));InkMoment.alternatives(pages,moment); }
        if (mark!=null && !mark.entry().locked() && !mark.entry().redacted()) pages.add(record(mark));
        Vec3 eye=player.getEyePosition(),end=eye.add(player.getLookAngle().scale(SceneWriting.REACH-.6));
        var hit=mc.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,player.isInWater()?ClipContext.Fluid.NONE:ClipContext.Fluid.ANY,player));
        Vec3 tip=hit.getLocation();
        Entity front=null;
        double closest=Double.POSITIVE_INFINITY;
        for (Entity e:mc.level.getEntities(player,new AABB(eye,tip).inflate(.45),Entity::isAlive)) {
            if (e.isSpectator() || !(e.isPickable() || e instanceof ItemEntity || e instanceof LivingEntity ||
                    e instanceof net.minecraft.world.entity.projectile.Projectile || e instanceof net.minecraft.world.entity.item.PrimedTnt)) continue;
            var reach=e.getBoundingBox().inflate(e instanceof ItemEntity?.27:.11);
            var at=reach.contains(eye)?eye:reach.clip(eye,tip).orElse(null);
            if (at==null || e.distanceToSqr(player)>SceneWriting.REACH*SceneWriting.REACH) continue;
            double dist=eye.distanceToSqr(at);
            if (dist<closest) { closest=dist;front=e; }
        }
        if (front==null && mc.crosshairPickEntity!=null) front=EntityUtils.unwrapLiving(mc.crosshairPickEntity);
        if (front!=null && front!=player) {
            var living=EntityUtils.unwrapLiving(front);
            pages.add(entity(living!=null?living:front));
        }
        if (hit.getType()==HitResult.Type.BLOCK) pages.add(block(hit.getBlockPos()));
        if (pages.isEmpty()) pages.add(world());
        pages.add(new SceneFocus(SELF,"","",player.getName().getString(),player,null,null));
        var held=otherHand();
        if (held!=null) pages.add(held);
        if (player.getDeltaMovement().y<-.37 && !player.onGround() && moment==null && !player.isInWater())
            pages.add(0,ongoing(player));
        if (!WORLD.equals(pages.get(0).scope())) pages.add(world());
        return pages;
    }
    String label() {
        if (BODY.equals(scope) && entity instanceof Player) return "玩家";
        if (DROP.equals(scope)) return "落物";
        if (HAND.equals(scope) && Minecraft.getInstance().player.getOffhandItem().getItem() instanceof AuthorBrushItem) return "主手";
        return scope;
    }
    Vec3 at() {
        if (entity!=null && !SELF.equals(scope)) return entity.getBoundingBox().getCenter();
        if (trace!=null && trace.body()>=0) {
            var body=Minecraft.getInstance().level.getEntity(trace.body());
            if (body!=null) return body.getBoundingBox().getCenter();
        }
        return place==null?null:Vec3.atCenterOf(place);
    }
}
