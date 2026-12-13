package com.abovethememe.core.egg;

import com.abovethememe.entity.ImpostorEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

/** Short, state-driven observations. A player is never assigned invented thoughts. */
public final class InnerVoice {
    private InnerVoice() {}

    public static String sense(LivingEntity e, CompoundTag memory) {
        if (e instanceof Player) return "";
        long now = e.level().getGameTime();
        if (e.getAirSupply() < 50 && e.isUnderWater()) return "上面……得回到水面……";
        if (e.isOnFire()) return "烫！水在哪里？";
        if (e.hurtTime > 0 || e.getHealth() < e.getMaxHealth() * .22F) return "疼……别再过来了。";
        if (e.isFreezing()) return "好冷，腿快动不了了。";
        if (e.isSleeping()) return "……呼……";
        if (e instanceof ImpostorEntity imp) {
            if (imp.getTarget() != null) return "再等一下。要等它落单。";
            if (imp.isPlayerDisguise()) return "他们刚才是这样走路的。";
            return "别动。看起来和它们一样就好。";
        }
        if (e instanceof Creeper c && c.getSwellDir() > 0) return "再近一点……就是现在。";
        if (e instanceof EnderMan end && end.isCreepy()) return "他看见我了。";
        if (e instanceof Mob mob && mob.getTarget() != null) {
            var target = mob.getTarget();
            if (!mob.hasLineOfSight(target)) return "去哪了？刚才还在这边。";
            if (mob instanceof Warden) return "那边有动静……";
            if (mob instanceof Zombie) return "饿……就在前面。";
            if (mob instanceof IronGolem) return "不能让它进村。";
            if (mob instanceof Wolf) return "不许靠近！";
            return mob.distanceToSqr(target) < 9 ? "够近了。" : "别跑……";
        }
        if (e instanceof TamableAnimal pet && pet.isTame()) {
            if (pet.isInSittingPose()) {
                if (pet.getOwner() == null) return "他叫我等。那我就在这里等。";
                if (pet.distanceToSqr(pet.getOwner()) < 16) return "回来了！是熟悉的味道。";
                return "那个人还在附近。";
            }
            if (pet.getOwner() != null && pet.distanceToSqr(pet.getOwner()) > 64) return "等等我！";
        }
        if (e instanceof Animal animal) {
            var near = e.level().getNearestPlayer(e, 8);
            if (near != null && e.hasLineOfSight(near)) {
                if (memory.hasUUID("fear") && memory.getUUID("fear").equals(near.getUUID())
                        && now < memory.getLong("fearUntil")) return "就是他……离远一点。";
                if (animal.isFood(near.getMainHandItem()) || animal.isFood(near.getOffhandItem()))
                    return "他手里有吃的！是给我的吗？";
            }
            if (e instanceof Sheep sheep && sheep.isSheared()) return "风怎么直接吹到皮肤上了……";
            if (animal.isInLove()) return "那边有和我一样的气味。";
            if (animal.isBaby()) return "别走太快……我跟不上。";
        }
        if (e instanceof Villager v && v.isTrading()) return "这笔买卖能成。";
        if (e instanceof EnderDragon) return "这座岛……我已经绕了多少圈？";
        if (e instanceof Mob mob && !mob.getNavigation().isDone()) {
            var dest = mob.getNavigation().getTargetPos();
            if (dest != null && dest.getY() > mob.getY() + 2) return "得绕一条上去的路。";
            return "顺着这里，再走一会儿。";
        }
        if (e instanceof Warden) return "嘘……听。";
        if (e.isUnderWater()) return "水流轻轻推着我。";
        if (e instanceof Cow || e instanceof Sheep) return "这里的草尝起来怎么样？";
        return switch ((int)((now / 180 + e.getId()) & 3)) {
            case 0 -> "……";
            case 1 -> "先在这里歇一会儿。";
            case 2 -> "四周好安静。";
            default -> "再看看。";
        };
    }

    public static String body(ServerPlayer p) {
        if (p.getAirSupply() < 60) return "另一端的呼吸正在变弱。";
        if (p.hurtTime > 0) return "另一端传来一阵刺痛。";
        if (p.getHealth() <= 4) return "心跳细得几乎听不见。";
        if (p.getFoodData().getFoodLevel() <= 4) return "一阵空胃的绞痛。";
        return "";
    }
}
