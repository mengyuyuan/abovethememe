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

import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;

/** The projectile carries selected frames, never a reusable ticket or donor inventory. */
final class LandingGrants {
    private static final String DATA="abovethememe:landing";
    private static final String ROLES=DATA+"_roles";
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
        if (shot.getOwner() instanceof LivingEntity owner) {
            stamp(shot,MiningGrants.body(owner));
            for (var worn:owner.getArmorSlots()) stamp(shot,EffectRoutes.worn(worn));
        }
    }

    static void stamp(Entity shot,CompoundTag grants) {
        if (!(shot instanceof Projectile) || grants==null) return;
        var payload=shot.getPersistentData().getCompound(DATA);
        var roles=shot.getPersistentData().getCompound(ROLES);
        for (String key:grants.getAllKeys()) {
            var state=grants.getCompound(key);
            if (!enabled(state) || payload.contains(key)) continue;
            var part=Part.parse(key);
            if (!TriggerRoutes.eligible(part,key,state)) continue;
            if (part.continuous() && PulseRuns.finite(state) && shot.level() instanceof ServerLevel level) {
                var burst=new CompoundTag();
                if (!HitEffects.copy(part,state,burst)) continue;
                burst.putInt(PulseRuns.MODE,state.getInt(PulseRuns.MODE));
                burst.putString(TAG_SOURCE_ITEM_ID,state.getString(TAG_SOURCE_ITEM_ID));
                RecipientRoutes.set(burst,RecipientRoutes.mode(state));
                if (part.launch()) FlightLinks.freeze(level,burst);
                payload.put(key,burst);
                continue;
            }
            var rows=HeldWaves.once(HitEffects.read(state));
            if (rows==null || !HitEffects.valid(part.channel(),rows)) continue;
            var frame=rows.copy();
            // The collision is the new visual anchor, including sounds
            // originally emitted at the caster's own location.
            if (part.channel().media()) for (int i=0;i<frame.size();i++) frame.getCompound(i).remove("self");
            payload.put(key,frame);
            int role=RecipientRoutes.mode(state);
            if (role!=RecipientRoutes.ORIGINAL) roles.putByte(key,(byte)role);
        }
        if (!roles.isEmpty()) shot.getPersistentData().put(ROLES,roles);
        if (!payload.isEmpty()) shot.getPersistentData().put(DATA,payload);
    }

    // Consume on the first accepted contact, even on a piercing arrow.
    // Apply after native collision so the graft cannot replace the original
    // hit or become a new observation on the launcher.
    static Runnable take(Projectile shot,HitResult hit) {
        if (!tracked(shot) || hit.getType()==HitResult.Type.MISS) return null;
        var data=shot.getPersistentData();
        var payload=data.getCompound(DATA);
        var roles=data.getCompound(ROLES);
        data.remove(ROLES);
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
                if (part.continuous() && payload.get(key) instanceof CompoundTag burst) {
                    PulseRuns.start(part,owner,burst,null,null,false,null,BurstOrigin.landing(owner,target,hit),target,protection);
                    continue;
                }
                var rows=payload.getList(key,Tag.TAG_COMPOUND);
                if (!HitEffects.valid(kind,rows)) continue;
                var state=new CompoundTag();
                RecipientRoutes.set(state,roles.getByte(key));
                if (RecipientRoutes.mode(state)==RecipientRoutes.ORIGINAL && needsTarget(kind,rows)
                        && (target==null || target.level()!=level || !target.isAlive())) continue;
                var partner=target==null || target.level()!=level ? owner : target;
                HitEffects.apply(kind,owner,partner,state,rows,hit.getLocation(),null,null,hit,protection);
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
