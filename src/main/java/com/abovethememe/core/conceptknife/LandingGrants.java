package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** The projectile carries only the selected frame, never a reusable ticket. */
final class LandingGrants {
    private static final String DATA="abovethememe:landing";
    private LandingGrants() {}

    private static boolean enabled(CompoundTag state) { return TriggerRoutes.mode(state)==TriggerRoutes.IMPACT; }

    static boolean active(CompoundTag grants) {
        if (grants!=null) for (String key:grants.getAllKeys()) if (enabled(grants.getCompound(key))) return true;
        return false;
    }

    static boolean tracked(Entity e) {
        return e instanceof Projectile && e.getPersistentData().contains(DATA,Tag.TAG_COMPOUND);
    }

    static void launched(Projectile shot) {
        if (ItemPowerActivation.inCallback() || KnifeCombatMemory.isReplay(shot)) return;
        if (shot.getOwner() instanceof LivingEntity owner) stamp(shot,MiningGrants.body(owner));
    }

    static void stamp(Entity shot,CompoundTag grants) {
        if (!(shot instanceof Projectile) || grants==null) return;
        var payload=shot.getPersistentData().getCompound(DATA);
        for (String key:grants.getAllKeys()) {
            var state=grants.getCompound(key);
            if (!enabled(state) || payload.contains(key)) continue;
            var part=Part.parse(key);
            if (!TriggerRoutes.eligible(part,key,state)) continue;
            var rows=HeldWaves.once(HitEffects.read(state));
            if (rows==null || !HitEffects.valid(part.channel(),rows)) continue;
            var frame=rows.copy();
            // The collision is the new visual anchor, including sounds
            // originally emitted at the caster's own location.
            if (part.channel().media()) for (int i=0;i<frame.size();i++) frame.getCompound(i).remove("self");
            payload.put(key,frame);
        }
        if (!payload.isEmpty()) shot.getPersistentData().put(DATA,payload);
    }

    // Consume on the first accepted contact, even on a piercing arrow.
    // Apply after native collision so the graft cannot replace the original
    // hit or become a new observation on the launcher.
    static Runnable take(Projectile shot,HitResult hit) {
        if (!tracked(shot) || hit.getType()==HitResult.Type.MISS) return null;
        var data=shot.getPersistentData();
        var payload=data.getCompound(DATA);
        data.remove(DATA);
        if (!(shot.getOwner() instanceof LivingEntity owner) || !(shot.level() instanceof ServerLevel level)) return null;
        var target=hit instanceof EntityHitResult contact && contact.getEntity() instanceof LivingEntity living ? living : null;
        int protection=target==null ? 0 : target.invulnerableTime;
        return ()->{
            if (owner.level()!=level || !owner.isAlive() || owner.isRemoved()) return;
            for (String key:payload.getAllKeys()) {
                var part=Part.parse(key);
                if (part==null || !part.sampled()) continue;
                var kind=part.channel();
                var rows=payload.getList(key,Tag.TAG_COMPOUND);
                if (!HitEffects.valid(kind,rows)) continue;
                boolean aimed=needsTarget(kind,rows);
                if (aimed && (target==null || target.level()!=level || !target.isAlive())) continue;
                var recipient=target==null || target.level()!=level ? owner : target;
                int after=recipient.invulnerableTime;
                // The arrow may just have started its target's hurt interval.
                // Preserve pre-existing immunity and the native hit's timer.
                boolean additional=aimed && kind==Part.USE_DAMAGE && !ImpactFlip.reversed(rows)
                        && after>protection && protection<=10;
                if (additional) recipient.invulnerableTime=protection;
                try {
                    HitEffects.apply(kind,owner,recipient,new CompoundTag(),rows,hit.getLocation(),null,null,hit);
                } finally {
                    if (additional) recipient.invulnerableTime=Math.max(after,recipient.invulnerableTime);
                }
            }
        };
    }

    static boolean needsTarget(Part kind,ListTag rows) {
        return switch (kind) {
            case USE_BLINK -> BlinkTransfer.targets(rows);
            case MOTION -> HitMotion.targets(rows);
            case IGNITE,KNOCKBACK -> true;
            case STATUS,HEAL,USE_DAMAGE,USE_FIRE,USE_PUSH -> !rows.getCompound(0).getBoolean("self");
            default -> false;
        };
    }
}
