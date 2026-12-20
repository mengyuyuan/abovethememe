package com.abovethememe.core.authorbrush;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.abovethememe.core.authorbrush.InkSentence.*;
import static com.abovethememe.core.authorbrush.SceneWriting.*;

/** Ordinary bodies, boats, projectiles, primed explosives and mounted items share physical terms. */
final class SceneObjects {
    private SceneObjects() {}
    static void physicalWords(List<String> lines,Entity e) {
        lines.add("发光="+on(e.isCurrentlyGlowing()));
        lines.add("重力="+on(!e.isNoGravity()));
        if (!(e instanceof ItemFrame)) {
            lines.add("位置=~ ~3 ~");
            lines.add("动量=0 0.8 0");
        }
        lines.add("无敌="+on(e.isInvulnerable()));
        lines.add("隐身="+on(e.isInvisible()));
        lines.add("静音="+on(e.isSilent()));
        lines.add("燃烧="+Math.max(0,e.getRemainingFireTicks()/20));
    }

    static List<String> words(Entity e) {
        var words=new ArrayList<String>();
        if (e instanceof PrimedTnt tnt) words.add("引信="+tnt.getFuse());
        if (e instanceof Projectile) words.add("归属=我");
        if (e instanceof ItemFrame frame) {
            words.add("旋转="+frame.getRotation());
            if (frame.getItem().isEmpty()) words.add("物品=苹果");
            else {
                var item=SceneMatter.itemWords(frame.getItem());
                item.removeIf(s->s.startsWith("数量="));
                words.addAll(item);
            }
        }
        if (!(e instanceof ItemFrame)) words.add("名字="+(e.hasCustomName()?e.getName().getString():"无"));
        if (!(e instanceof ItemFrame)) SceneCompat.entityWords(e,words);
        physicalWords(words,e);
        return words;
    }
    static void write(ServerPlayer writer,Entity e,Map<String,String> input) {
        var changes=new ArrayList<Runnable>();
        var fields=new LinkedHashMap<>(input);
        if (e instanceof PrimedTnt tnt && fields.containsKey("引信")) {
            int ticks=integer(fields.remove("引信"),0,32767);
            changes.add(()->tnt.setFuse(ticks));
        }
        if (e instanceof Projectile shot && fields.containsKey("归属")) {
            var owner=SceneBody.find(writer,e,fields.remove("归属"));
            changes.add(()->shot.setOwner(owner));
        }
        if (e instanceof ItemFrame frame && fields.containsKey("旋转")) {
            int rotation=integer(fields.remove("旋转"),0,7);
            changes.add(()->frame.setRotation(rotation));
        }
        if (!(e instanceof ItemFrame)) changes.add(0,SceneCompat.entityEdit(e,fields));
        var item=new LinkedHashMap<String,String>();
        for (var pair:fields.entrySet()) {
            String key=pair.getKey(),value=pair.getValue();
            if (e instanceof ItemFrame && (List.of("物品","名字","名称","耐久","批注","附魔","储能").contains(key) || key.startsWith("数据."))) item.put(key,value);
            else if ("名字".equals(key) || "名称".equals(key)) changes.add(()->{
                e.setCustomName(clear(value)?null:Component.literal(value));
                e.setCustomNameVisible(!clear(value));
            });
            else changes.add(physical(writer,e,key,value));
        }
        if (e instanceof ItemFrame frame && !item.isEmpty()) {
            if (frame.getItem().isEmpty() && !item.containsKey("物品")) throw error("展示框还是空的，请先写物品");
            ItemStack base=frame.getItem().isEmpty()?new ItemStack(Items.STICK):frame.getItem();
            var revised=SceneMatter.item(writer,base,item);
            changes.add(()->frame.setItem(revised));
        }
        changes.forEach(Runnable::run);
    }

    static Runnable physical(ServerPlayer writer,Entity body,String key,String value) {
        return switch (key) {
            case "发光","无敌","静音","隐身","重力","无重力" -> {
                boolean enabled=flag(value);
                yield ()->{
                    switch(key) {
                        case "发光" -> body.setGlowingTag(enabled);
                        case "无敌" -> body.setInvulnerable(enabled);
                        case "静音" -> body.setSilent(enabled);
                        case "隐身" -> {
                            if (body instanceof LivingEntity living) {
                                if (enabled) living.forceAddEffect(QuillPort.effect("minecraft:invisibility",-1,0),writer);
                                else living.removeEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY);
                            }
                            body.setInvisible(enabled);
                        }
                        case "重力" -> body.setNoGravity(!enabled);
                        case "无重力" -> body.setNoGravity(enabled);
                    }
                };
            }
            case "位置" -> {
                Vec3 at=SceneBody.position((net.minecraft.server.level.ServerLevel)body.level(),body.position(),value);
                yield ()->body.teleportTo(at.x,at.y,at.z);
            }
            case "燃烧" -> {
                int n=integer(value.replaceFirst("秒$",""),0,Integer.MAX_VALUE/20);
                yield ()->body.setRemainingFireTicks(n*20);
            }
            case "动量","速度矢量" -> {
                String[] v=coords(value);
                Vec3 motion=new Vec3(number(v[0],-64,64),number(v[1],-64,64),number(v[2],-64,64));
                yield ()->{body.setDeltaMovement(motion);body.hurtMarked=true;};
            }
            default -> throw error("这个对象没有「"+key+"」");
        };
    }
}
