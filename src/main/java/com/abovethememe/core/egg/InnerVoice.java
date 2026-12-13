package com.abovethememe.core.egg;

import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.network.EggSignal;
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

    private static boolean afraid(LivingEntity e, Player listener, CompoundTag memory) {
        return memory.hasUUID("fear") && listener.getUUID().equals(memory.getUUID("fear"))
                && e.level().getGameTime() < memory.getLong("fearUntil");
    }

    private static boolean sees(LivingEntity e, LivingEntity other) {
        return other != null && e.level() == other.level() && other.isAlive() && !other.isSpectator()
                && !other.isInvisible()
                && e.distanceToSqr(other) <= 24 * 24 && e.hasLineOfSight(other);
    }

    static void look(LivingEntity e, ServerPlayer listener, CompoundTag memory) {
        if (!(e instanceof Mob mob) || mob.isSleeping() || mob.getTarget() != null || mob.isNoAi()
                || mob instanceof Warden || mob instanceof ImpostorEntity) return;
        if (afraid(e,listener,memory)) {
            if (sees(e,listener)) mob.getLookControl().setLookAt(2*e.getX()-listener.getX(),e.getEyeY(),
                    2*e.getZ()-listener.getZ());
            return;
        }
        var danger = e.getLastHurtByMob();
        if (sees(e,danger)) mob.getLookControl().setLookAt(danger);
        else if (sees(e,listener)) mob.getLookControl().setLookAt(listener);
        else if (e instanceof TamableAnimal pet && sees(e,pet.getOwner())) mob.getLookControl().setLookAt(pet.getOwner());
    }

    static String reunion(CompoundTag memory) {
        // Only knocks made while this particular shell was silent count.
        int knocks = memory.getInt("knocks");
        memory.remove("knocks");
        memory.remove("returned");
        return switch (knocks) {
            case 0 -> "刚才好黑。你还在吗？";
            case 1 -> "黑的时候，我听见你敲了一下。";
            case 2 -> "你敲了两下。第二下，我也敲了。";
            default -> "你一直在敲。我就是顺着声音回来的。";
        };
    }

    static String reply(LivingEntity e, ServerPlayer listener, CompoundTag memory) {
        if (e instanceof Player) return "";
        if (EggResonance.distress(e) == EggSignal.BREATH)
            return e.isUnderWater() ? "再给我一口气……就快到水面了。" : "水……我要回水里去。";
        if (e.isOnFire() || e.isFreezing() || e.hurtTime > 0) return sense(e,memory);
        if (e.isSleeping()) return "……梦里也有人在敲。";
        if (e instanceof ImpostorEntity) return "……你也看得见我眼里的你？";
        if (e instanceof Warden) return "谁在我里面走路？";
        if (e instanceof Mob mob && mob.getTarget() != null) return sense(e,memory);
        if (afraid(e,listener,memory)) return "我认得你。上次就是这双手。";
        if (e.getHealth() <= e.getMaxHealth() * .25f) return "你还在吗……我有些站不稳。";
        if (sees(e,e.getLastHurtByMob())) return "小声点。伤我的那个还在这里。";
        boolean near = sees(e,listener);
        if (memory.hasUUID("rescuer") && listener.getUUID().equals(memory.getUUID("rescuer")))
            return !near ? "听见了。是上次救我的那个人。" : memory.getBoolean("gaveAir")
                    ? "原来那一口气是你给我的。" : "我记得，是你把心跳分给了我。";
        if (e instanceof TamableAnimal pet && pet.isOwnedBy(listener))
            return pet.isInSittingPose() ? "你让我等的。我没走。" : near ? "你在这里，也在我脑袋里！" : "我闻不到你。再敲一下。";
        if (near && e instanceof Animal animal
                && (animal.isFood(listener.getMainHandItem()) || animal.isFood(listener.getOffhandItem())))
            return "听见了！你手里那份是给我的吗？";
        if (e.level() != listener.level()) return "这里的天不一样。声音却很近。";
        if (e instanceof Villager) return "等等，这一声算谁付的？";
        if (e instanceof Chicken) return "……壳里面还有一个我？";
        if (e instanceof Cat) return near ? "我看见你了。不许再敲。" : "喵。你藏在哪里？";
        if (e instanceof Sheep sheep && sheep.isSheared()) return "听见了。能把毛也送来吗？";
        if (e instanceof EnderDragon) return "这么小的声音，怎么会比整座岛还近？";
        if (!near) return e.distanceToSqr(listener) <= 144 ? "就在附近。为什么看不到你？" : "你在哪儿？声音像从我肚子里传来的。";
        return switch ((int)((e.level().getGameTime()/60 + e.getId()) % 3)) {
            case 0 -> "看到了。刚才是你在敲？";
            case 1 -> "你没有张嘴。我怎么听见的？";
            default -> "别动。我想看看你眼里的我。";
        };
    }

    public static String sense(LivingEntity e, CompoundTag memory) {
        if (e instanceof Player) return "";
        long now = e.level().getGameTime();
        if (e.getAirSupply() < 50 && e.isUnderWater()) return "上面……得回到水面……";
        if (e instanceof WaterAnimal && e.getAirSupply() < 80) return "水……我要回水里去。";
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
        if (e instanceof Chicken) return e.level().isNight() ? "树上有没有能睡觉的地方？" : "刚才那粒东西动了一下。";
        if (e instanceof Cat) return e.level().isNight() ? "屋顶上还有脚步声。" : "找块暖一点的地方趴着。";
        if (e instanceof Cow || e instanceof Sheep) return e.level().isRainingAt(e.blockPosition())
                ? "草叶上的雨水流进鼻子了。" : "这里的草尝起来怎么样？";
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
