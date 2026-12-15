package com.abovethememe.core.egg;

import com.abovethememe.network.EggSignal;
import com.abovethememe.photo.Photos;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import static com.abovethememe.network.EggSignal.*;

/** One ephemeral interaction per listener. The cost and cooldown belong to the giving shell. */
public final class EggResonance {
    public static final int HOLD = 30, COOLDOWN = 200;
    public static final int IN_PRINT = 16; // EggSignal.access, independent of the UI and direction flags
    private long began = -1, answerAt = -1, quietUntil, lookUntil, traceAfter;
    private LivingEntity partner;
    private boolean requested;

    void cancel() {
        requested = false;
        began = -1;
        partner = null;
    }

    void begin(long now, LivingEntity peer) {
        requested = false;
        began = now;
        partner = peer;
    }

    void request() {
        if (began >= 0) requested = true;
    }

    boolean complete(long now, LivingEntity peer) {
        if (began < 0) return false;
        if (partner != peer || now < began || now-began > HOLD+40) {
            cancel();
            return false;
        }
        // Even if the two packets arrived together during chunk loading, settle once after 30 server ticks.
        if (!requested || now-began < HOLD) return false;
        cancel();
        return true;
    }

    void reunion(long now) {
        lookUntil = now + 30;
        quietUntil = now + 94;
    }

    void ask(long now) {
        if (answerAt < 0) answerAt = now + 9;
    }

    boolean answer(long now, ServerPlayer listener, LivingEntity peer, CompoundTag memory) {
        boolean due = answerAt >= 0 && now >= answerAt;
        if (due) {
            answerAt = -1;
            lookUntil = now + 22;
            quietUntil = now + 66;
        }
        if (now < lookUntil) InnerVoice.look(peer,listener,memory);
        return due;
    }

    boolean quiet(long now) { return now < quietUntil; }

    static int distress(LivingEntity e) {
        if (e.getAirSupply() < Math.min(100, e.getMaxAirSupply() / 2)) return BREATH;
        if (e.getHealth() <= e.getMaxHealth() * .25f) return WEAK;
        if (e.isOnFire() || e.isFreezing() || e.hurtTime > 0) return INJURY;
        return SAFE;
    }

    void trace(EggLedger book, int i, ServerPlayer p, LivingEntity peer, long now) {
        var seat = book.seats[1-i];
        if (!book.locked() || seat.getBoolean("player") || now < traceAfter) return;
        boolean dead = seat.getBoolean("silent");
        boolean awake=peer!=null && peer.isAlive() && !(peer instanceof Player) && !peer.isRemoved();
        boolean paper=seat.hasUUID("photo");
        if (!dead && !awake && !paper) return;
        traceAfter = now + 12;
        Trail trail;
        if (paper && !Photos.inPrint(p,seat.getUUID("photo"))) {
            trail=Photos.printTrail(p,seat.getUUID("photo"));
        } else if (dead) {
            trail=seat.contains("lastPos")?new Trail(seat.getString("dimension"),BlockPos.of(seat.getLong("lastPos"))):null;
        } else if (awake) {
            trail=new Trail(peer.level().dimension().location().toString(),peer.blockPosition());
        } else trail=null;
        if (dead && seat.getInt("knocks") < 3) {
            seat.putInt("knocks",seat.getInt("knocks")+1);
            book.setDirty();
        }
        String words = dead ? seat.getString("lastWords") : "";
        if (paper && trail==null && !dead) words="只听见纸页摩擦的声音。";
        ModNetwork.sendToPlayer(p,new EggSignal(book.session.epoch,dead?SILENT:awake?OPEN:AWAY,false,words,true,
                null,paper?IN_PRINT:0,"",-1,trail));
    }

    enum Gift { AIR, LIFE, FULL, TIRED, LOW, INVALID }

    static Gift transfer(EggLedger book, int i, ServerPlayer from, LivingEntity to, long now) {
        if (!book.locked() || i < 0 || i > 1 || from == to || book.index(from.getUUID()) != i
                || to == null || book.index(to.getUUID()) != 1-i || book.seats[1-i].getBoolean("silent")
                || !from.isAlive() || from.isSpectator() || from.isRemoved()
                || !to.isAlive() || to.isSpectator() || to.isRemoved()) return Gift.INVALID;
        var seat = book.seats[i];
        if (seat.getLong("aidAfter") > now) return Gift.TIRED;
        boolean breath = distress(to) == BREATH;
        if (breath) {
            int amount = Math.min(100, Math.min(from.getAirSupply()-100,to.getMaxAirSupply()-to.getAirSupply()));
            if (amount <= 0) return Gift.LOW;
            int old = to.getAirSupply();
            to.setAirSupply(old + amount);
            int gain = Math.min(amount,to.getAirSupply()-old);
            if (gain <= 0) return Gift.FULL;
            from.setAirSupply(from.getAirSupply()-gain);
        } else {
            float old = to.getHealth();
            if (old >= to.getMaxHealth()) return Gift.FULL;
            float amount = Math.min(4,Math.min(from.getHealth()-4,to.getMaxHealth()-old));
            if (!(amount > 0)) return Gift.LOW;
            // Honour cancelled or reduced healing. Never charge for more than two hearts.
            to.heal(amount);
            float gain = Math.min(amount,to.getHealth()-old);
            if (!(gain > 0)) return Gift.FULL;
            from.setHealth(Math.max(4,from.getHealth()-gain));
        }
        seat.putLong("aidAfter",now+COOLDOWN);
        if (!(to instanceof Player)) {
            var memory = book.seats[1-i];
            memory.putUUID("rescuer",from.getUUID());
            memory.putBoolean("gaveAir",breath);
            memory.remove("fear");
            memory.remove("fearUntil");
        }
        book.setDirty();
        return breath ? Gift.AIR : Gift.LIFE;
    }

    void tick(EggLedger book, int i, ServerPlayer p, LivingEntity peer, long now) {
        if (!complete(now,peer)) return;
        var gift = transfer(book,i,p,peer,now);
        if (gift == Gift.INVALID) return;
        String line = switch (gift) {
            case AIR -> "你把一口气渡了过去。";
            case LIFE -> "你把一截心跳渡了过去。";
            case LOW -> "再多给一点，你自己就撑不住了。";
            case FULL -> "另一端没有接住。没有消耗。";
            case TIRED -> "还要等 " + ((book.seats[i].getLong("aidAfter")-now+19)/20) + " 秒。";
            default -> "";
        };
        boolean given = gift == Gift.AIR || gift == Gift.LIFE;
        int epoch = book.session.epoch;
        quietUntil = now + 55;
        ModNetwork.sendToPlayer(p,new EggSignal(epoch,OPEN,peer instanceof Player,line,given,null));
        if (given && peer instanceof ServerPlayer target)
            ModNetwork.sendToPlayer(target,new EggSignal(epoch,OPEN,true,
                    gift == Gift.AIR ? "肺里突然多了一口气。" : "胸口多跳了一拍。疼痛退了些。",true,null));
        else if (given) answerAt = now + 42;
    }
}
