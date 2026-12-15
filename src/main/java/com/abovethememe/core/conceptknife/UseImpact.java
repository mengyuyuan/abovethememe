package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.function.BooleanSupplier;

/** Direct operations made in a single observed callback, separate from
 * the normal attack and the victim's own response to taking damage. */
final class UseImpact {
    private final LivingEntity user;
    private final Entity projectile;
    private final boolean contact;
    private final CompoundTag note,damageCuts,fireCuts,pushCuts,healCuts;
    private final String hold;
    private final CompoundTag damageFlip,healFlip,pushFlip;
    private HashMap<String,LivingEntity> targets;

    UseImpact(LivingEntity user,ItemStack item,String hold,CompoundTag note,Part damage,Part fire,Part push,Part heal) {
        this(user,ConceptRules.data(item),hold,note,damage,fire,push,heal,null);
    }

    UseImpact(LivingEntity user,CompoundTag data,String hold,CompoundTag note,Part damage,Part fire,Part push,Part heal,Entity projectile) {
        this.projectile=projectile;
        contact=projectile!=null || UseEmissions.click(hold) || damage==Part.HIT_DAMAGE || damage==Part.FINISH_DAMAGE;
        this.user=user;
        this.hold=hold;
        this.note=note;
        damageCuts=cuts(data,damage);
        fireCuts=cuts(data,fire);
        pushCuts=cuts(data,push);
        healCuts=cuts(data,heal);
        damageFlip=ImpactFlip.flags(data,damage);
        healFlip=ImpactFlip.flags(data,heal);
        pushFlip=ImpactFlip.flags(data,push);
    }

    private static CompoundTag cuts(CompoundTag data,Part part) {
        return part!=null && data!=null && data.get(part.field) instanceof CompoundTag cuts ? cuts : null;
    }

    // Map roles independently. A source-less pulse stays source-less.
    private String role(Entity entity,LivingEntity recipient) {
        if (entity==null) return "";
        // A detached direct effect has no projectile of its own.
        if (entity==user || entity==projectile) return "user";
        return entity==recipient ? "target" : null;
    }

    private String address(LivingEntity who,String operation) {
        return (who==user ? "user/" : "target/")+operation;
    }

    // Record one recipient's sequence per operation, even if the item
    // affects a crowd. Never multiply the dose by the original crowd size.
    boolean select(LivingEntity recipient,String key) {
        if (note==null) return false;
        if (recipient==user) return true;
        if (targets==null) targets=new HashMap<>();
        var first=targets.putIfAbsent(key,recipient);
        return first==null || first==recipient;
    }

    private void record(Part channel,String slot,LivingEntity who,CompoundTag row) {
        if (who==user) row.putBoolean("self",true);
        var group=note.getCompound(channel.name);
        var sequence=group.getList(slot,Tag.TAG_COMPOUND);
        sequence.add(row);
        group.put(slot,sequence);
        note.put(channel.name,group);
    }

    boolean damage(LivingEntity who,DamageSource source,float amount,BooleanSupplier original) {
        return damage(who,source,amount,original,null);
    }

    boolean damage(LivingEntity who,DamageSource source,float amount,BooleanSupplier original,MeleeSweep.Area area) {
        if (user!=null && who.level()!=user.level() || !Float.isFinite(amount) || amount<=0 || source.sourcePositionRaw()!=null)
            return original.getAsBoolean();
        String direct=role(source.getDirectEntity(),who),attacker=role(source.getEntity(),who);
        var type=source.typeHolder().unwrapKey();
        if (direct==null || attacker==null || type.isEmpty()) return original.getAsBoolean();
        String cause=type.get().location().toString();
        String slot=area==null ? address(who,cause) : "nearby/"+cause;
        if (ReleaseSamples.removed(damageCuts,slot,hold)) {
            // Keep follow-up actions gated on a successful contact, even
            // when the damage itself now lives on a separate sheet.
            return contact && who.isAlive() && !who.isInvulnerableTo(source);
        }
        boolean flipped=ImpactFlip.reversed(damageFlip,slot,hold);
        boolean accepted;
        if (flipped) {
            if (!who.isAlive()) return false;
            float before=who.getHealth();
            who.heal(amount);
            accepted=who.getHealth()>before;
        } else accepted=original.getAsBoolean();
        // Remember the source operation, never a second synthetic channel.
        // An evicted sample can then be learned again from this same tool.
        if (accepted && select(who,"damage/"+slot)) {
            var row=new CompoundTag();
            row.putString("cause",cause);
            if (area!=null) row.put("sweep",area.save());
            row.putFloat("value",amount);
            if (!direct.isEmpty()) row.putString("direct",direct);
            if (!attacker.isEmpty()) row.putString("attacker",attacker);
            record(Part.USE_DAMAGE,slot,who,row);
        }
        // Contact still happened at full health. Preserve the arrow's remaining effects.
        return accepted || flipped;
    }

    void heal(LivingEntity who,float amount,Runnable original) {
        if (user!=null && who.level()!=user.level()) {
            original.run();
            return;
        }
        String slot=address(who,"heal");
        if (ReleaseSamples.removed(healCuts,slot,hold)) return;
        boolean accepted;
        if (ImpactFlip.reversed(healFlip,slot,hold)) accepted=harm(user,projectile,who,amount);
        else {
            float before=who.getHealth();
            original.run();
            accepted=who.getHealth()>before;
        }
        // Don't teach a cancelled or ineffective heal. Keep the requested
        // dose so a nearly full recipient cannot reduce a 4 HP spell to 1.
        if (accepted && select(who,slot)) {
            var row=new CompoundTag();
            row.putFloat("value",amount);
            record(Part.HEAL,slot,who,row);
        }
    }

    // A heal has no original damage type. Attribute a new magic hit to the
    // current caster, and keep its synchronous reactions out of the sample.
    private static boolean harm(LivingEntity user,Entity projectile,LivingEntity who,float amount) {
        var hit=HitEffects.suspend();
        var cast=UseEmissions.suspend();
        var flight=FlightImpact.suspend();
        try {
            var sources=who.damageSources();
            return who.hurt(user==null ? sources.magic() : sources.indirectMagic(projectile!=null ? projectile : user,user),amount);
        } finally {
            FlightImpact.resume(flight);
            UseEmissions.resume(cast);
            HitEffects.resume(hit);
        }
    }

    boolean fire(LivingEntity who,float seconds) {
        return fire(who,seconds,0);
    }

    boolean fire(LivingEntity who,float seconds,int ticks) {
        if (user!=null && who.level()!=user.level()) return false;
        String slot=address(who,"fire");
        if (ReleaseSamples.removed(fireCuts,slot,hold)) return true;
        if (select(who,slot)) {
            var row=new CompoundTag();
            row.putFloat("value",seconds);
            if (ticks>0) row.putInt("ticks",ticks);
            record(Part.USE_FIRE,slot,who,row);
        }
        return false;
    }

    int pushSign(LivingEntity who,double strength,double x,double z,MeleeSweep.Area area) {
        if (user!=null && who.level()!=user.level()) return 1;
        String slot=area==null ? address(who,"push") : "nearby/push";
        if (ReleaseSamples.removed(pushCuts,slot,hold)) return 0;
        // A projectile may reach the target after its owner has logged out.
        // Its stored direction still works, but no new relative frame exists.
        if (user!=null && select(who,slot)) {
            var row=new CompoundTag();
            row.putDouble("value",strength);
            if (area!=null) row.put("sweep",area.save());
            if (x==0 && z==0) row.putBoolean("vertical",true);
            else {
                double angle=Math.atan2(z,x);
                // A parallel sweep follows the new wielder's facing. A radial
                // impulse points along the line to each new recipient.
                double radial=HitEffects.bearing(user,who);
                double facing=HitEffects.bearing(user,user);
                boolean parallel=area!=null && (Math.abs(Math.sin(angle-facing))<1e-5
                        || Math.abs(Math.sin(angle-radial))>1e-5);
                if (parallel) row.putBoolean("parallel",true);
                row.putDouble("turn",angle-(parallel ? facing : radial));
            }
            record(Part.USE_PUSH,slot,who,row);
        }
        return ImpactFlip.reversed(pushFlip,slot,hold) ? -1 : 1;
    }

    static String slot(Part kind,ListTag rows) {
        if (rows.isEmpty()) return "";
        var row=rows.getCompound(0);
        String name=switch (kind) {
            case USE_DAMAGE -> row.getString("cause");
            case USE_FIRE -> "fire";
            case HEAL -> "heal";
            default -> "push";
        };
        if ((kind==Part.USE_DAMAGE || kind==Part.USE_PUSH) && row.contains("sweep")) return "nearby/"+name;
        return (row.getBoolean("self") ? "user/" : "target/")+name;
    }

    static String title(Part kind,String slot) {
        String who=slot.startsWith("user/") ? "自身" : "目标";
        return kind==Part.USE_DAMAGE ? who+" · "+slot.substring(slot.indexOf('/')+1) : who;
    }

    static String describe(Part kind,ListTag rows) {
        var first=rows.getCompound(0);
        String area=first.contains("sweep") ? "扫过"+(first.getCompound("sweep").getBoolean("caster")
                ? "自身" : "受击者")+"周围的非友方，跳过攻击者和主目标。" : "";
        if ((kind==Part.USE_DAMAGE || kind==Part.HEAL) && ImpactFlip.reversed(rows)) {
            double total=0;
            for (int i=0;i<rows.size();i++) total+=rows.getCompound(i).getFloat("value");
            return area+(kind==Part.HEAL ? "翻面后造成魔法伤害 " : "翻面后直接治疗 ")+(float)total+" 点"
                    +(rows.size()>1 ? "，分 "+rows.size()+" 次" : "")+"。"+ImpactFlip.summary(rows);
        }
        if (kind==Part.HEAL) {
            double total=0;
            for (int i=0;i<rows.size();i++) total+=rows.getCompound(i).getFloat("value");
            return "基础治疗 "+(float)total+" 点"+(rows.size()>1 ? "，分 "+rows.size()+" 次" : "")
                    +"，按接收者当前的生命上限和治疗规则结算。"+ImpactFlip.summary(rows);
        }
        String value=Double.toString(first.getDouble("value"));
        String action=switch (kind) {
            case USE_DAMAGE -> "基础伤害 "+value+" 点，按新目标的防御和免疫结算";
            case USE_FIRE -> "点燃 "+value+" 秒";
            default -> (ImpactFlip.reversed(rows) ? "反向推力 " : "击退力度 ")+value+"，随新方向转动";
        };
        return area+action+(rows.size()>1 ? "，共 "+rows.size()+" 次" : "")+"。"+ImpactFlip.summary(rows);
    }

    private static boolean validRole(String value) {
        return value.isEmpty() || value.equals("user") || value.equals("target");
    }

    static boolean valid(Part kind,ListTag rows) {
        var first=rows.getCompound(0);
        String cause=first.getString("cause");
        if (first.contains("sweep") && (kind!=Part.USE_DAMAGE && kind!=Part.USE_PUSH || first.getBoolean("self")
                || MeleeSweep.Area.read(first.getCompound("sweep"))==null)) return false;
        if (kind==Part.USE_DAMAGE) {
            var id=ResourceLocation.tryParse(cause);
            if (id==null || !id.toString().equals(cause)) return false;
        }
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (!java.util.Objects.equals(first.get("sweep"),row.get("sweep"))) return false;
            if (kind==Part.USE_DAMAGE && row.contains("sweep") && (!"user".equals(row.getString("direct"))
                    || !"user".equals(row.getString("attacker")))) return false;
            if (row.getBoolean("self")!=first.getBoolean("self") || !cause.equals(row.getString("cause"))
                    || !validRole(row.getString("direct")) || !validRole(row.getString("attacker"))) return false;
            double value=row.getDouble("value");
            if (!Double.isFinite(value) || value<=0 || !Double.isFinite(row.getDouble("turn"))) return false;
            if (kind!=Part.USE_PUSH && !Float.isFinite((float)value)) return false;
        }
        return true;
    }

    static Holder<DamageType> type(ServerLevel level,ResourceLocation id) {
        return level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolder(ResourceKey.create(Registries.DAMAGE_TYPE,id)).orElse(null);
    }

    private static Entity entity(String role,LivingEntity user,LivingEntity target) {
        return role.isEmpty() ? null : role.equals("user") ? user : target;
    }

    static boolean apply(Part kind,ListTag rows,LivingEntity user,LivingEntity target,boolean directed) {
        var first=rows.getCompound(0);
        var who=!directed && first.getBoolean("self") ? user : target;
        boolean reverse=ImpactFlip.supports(kind) && ImpactFlip.reversed(rows);
        var type=kind==Part.USE_DAMAGE && !reverse ? type((ServerLevel)user.level(),ResourceLocation.tryParse(first.getString("cause"))) : null;
        if (kind==Part.USE_DAMAGE && !reverse && type==null) return false;
        if (first.contains("sweep")) {
            var area=MeleeSweep.Area.read(first.getCompound("sweep"));
            if (area==null) return false;
            for (var other:area.recipients(user,target,directed)) applyTo(kind,rows,user,other,reverse,type);
        } else applyTo(kind,rows,user,who,reverse,type);
        return true;
    }

    private static void applyTo(Part kind,ListTag rows,LivingEntity user,LivingEntity who,
                                boolean reverse,Holder<DamageType> type) {
        double direction=HitEffects.bearing(user,who);
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (kind==Part.HEAL && reverse) {
                harm(user,null,who,row.getFloat("value"));
            } else if (kind==Part.HEAL || kind==Part.USE_DAMAGE && reverse) {
                who.heal(row.getFloat("value"));
            } else if (kind==Part.USE_DAMAGE) {
                var direct=entity(row.getString("direct"),user,who);
                var attacker=entity(row.getString("attacker"),user,who);
                // Immunity is normal gameplay, not a missing resource.
                who.hurt(new DamageSource(type,direct,attacker),row.getFloat("value"));
            } else if (kind==Part.USE_FIRE) {
                // A raw duration write can also shorten an existing burn. Preserve
                // that behavior and fractional seconds without rounding to whole seconds.
                if (row.getInt("ticks")>0) who.setRemainingFireTicks(row.getInt("ticks"));
                else ToolWorkHooks.ignite(who,row.getFloat("value"));
            } else {
                knockback(who,row,row.getBoolean("parallel") ? HitEffects.bearing(user,user) : direction,reverse);
            }
        }
    }

    static void knockback(LivingEntity who,CompoundTag row,double direction,boolean reverse) {
        double angle=direction+row.getDouble("turn");
        int sign=row.getBoolean("vertical") ? 0 : reverse ? -1 : 1;
        who.knockback(row.getDouble("value"),sign*Math.cos(angle),sign*Math.sin(angle));
    }
}
