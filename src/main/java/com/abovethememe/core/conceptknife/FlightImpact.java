package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/** The launch establishes identity. Collision only selects a participant;
 * observe actual operations inside the projectile tick, never nearby events. */
public final class FlightImpact {
    private static final String DATA="abovethememe:flight";
    private static final ThreadLocal<FlightImpact> ACTIVE=new ThreadLocal<>();
    private static final Part[] PARTS={Part.SHOT_DAMAGE,Part.SHOT_STATUS,Part.SHOT_FIRE,Part.SHOT_PUSH};
    private static final Pattern SUFFIX=Pattern.compile(
            "@shot/(?:use|release|held)/[a-z0-9_.-]+:[a-z0-9_./-]+(?:#[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})?");

    static boolean validSuffix(String suffix) { return SUFFIX.matcher(suffix).matches(); }

    static boolean altered(ItemStack stack) {
        var data=ConceptRules.data(stack);
        if (data!=null) for (var part:PARTS) if (data.contains(part.field)) return true;
        return false;
    }

    static String key(ItemStack stack) {
        return ObservedItemUse.heldKey(stack)+"/impact";
    }

    private static String stage(Part part) {
        return part.release() ? "release" : part.continuous() ? "held" : "use";
    }

    static String suffix(ItemStack stack,Part part,String type) {
        return "@shot/"+stage(part)+"/"+type+ReleaseSamples.mode(key(stack));
    }

    static String title(String title,String slot) {
        String suffix=ReleaseSamples.suffix(slot);
        if (!validSuffix(suffix)) return title;
        int end=suffix.indexOf('#');
        String type=suffix.substring(suffix.indexOf('/',6)+1,end<0 ? suffix.length() : end);
        String stage=suffix.startsWith("@shot/release/") ? "松手" : suffix.startsWith("@shot/held/") ? "按住" : "右键";
        return title+" · "+stage+" · "+type;
    }

    // Read before the item can be consumed, but bind only after successful insertion.
    static final class Launch {
        final String profile,phase;
        final boolean learn;
        final CompoundTag cuts=new CompoundTag();

        Launch(ItemStack stack,Part part,boolean learn) {
            profile=key(stack);
            phase=stage(part);
            this.learn=learn;
            var data=ConceptRules.data(stack);
            if (data!=null) for (var child:PARTS)
                if (data.contains(child.field)) cuts.put(child.field,data.getCompound(child.field).copy());
        }

        void stamp(Projectile shot,ResourceLocation type,LivingEntity user) {
            String suffix="@shot/"+phase+"/"+type+ReleaseSamples.mode(profile);
            FlightImpact.stamp(shot,learn ? profile : null,suffix,user.getUUID(),cuts);
        }
    }

    static void stamp(Projectile shot,String profile,String suffix,UUID owner,CompoundTag cuts) {
        if (!validSuffix(suffix)) return;
        var tag=new CompoundTag();
        for (var part:PARTS) {
            var group=cuts.getCompound(part.field);
            if (group.isEmpty()) continue;
            var subset=new CompoundTag();
            for (String slot:group.getAllKeys()) {
                if (group.hasUUID(slot) && slot.endsWith(suffix)) subset.putUUID(slot,group.getUUID(slot));
            }
            if (!subset.isEmpty()) tag.put(part.field,subset);
        }
        if (profile!=null && owner!=null) {
            tag.putString("profile",profile);
            tag.putUUID("owner",owner);
        }
        if (tag.isEmpty()) return;
        tag.putString("suffix",suffix);
        shot.getPersistentData().put(DATA,tag);
    }

    private final Projectile shot;
    private final String suffix;
    private final CompoundTag data;
    private LivingEntity victim,user;
    private UseImpact impact;
    private CompoundTag note;

    private FlightImpact(Projectile shot,CompoundTag tag) {
        this.shot=shot;
        data=tag;
        suffix=tag.getString("suffix");
    }

    // A deflection or a transferred owner keeps the launch-time cuts but
    // cannot teach the old tool the new wielder's effects.
    private boolean learn() {
        return user!=null && data.hasUUID("owner") && data.getUUID("owner").equals(user.getUUID())
                && shot.getOwner()==user && !KnifeCombatMemory.isReplay(shot);
    }

    private UseImpact actions() {
        if (impact==null) {
            if (shot.getOwner() instanceof LivingEntity owner) user=owner;
            if (learn()) note=new CompoundTag();
            impact=new UseImpact(user,data,suffix,note,Part.SHOT_DAMAGE,Part.SHOT_FIRE,Part.SHOT_PUSH,shot);
        }
        return impact;
    }

    private void finish(ServerLevel level) {
        if (note==null || note.isEmpty() || !learn()) return;
        // Keep one bounded history record per projectile and launch phase.
        // Repeating the long phase/type/mode suffix on every effect would
        // exhaust a tool's sample budget with only a few different shots.
        ObservedItemUse.get(level).hits.remember(data.getString("profile")+suffix,note,null);
    }

    public static void tick(Entity entity,Runnable tick) {
        var parent=ACTIVE.get();
        FlightImpact scope=null;
        if (entity instanceof Projectile shot && entity.level() instanceof ServerLevel
                && shot.getPersistentData().get(DATA) instanceof CompoundTag data)
            scope=new FlightImpact(shot,data);
        if (scope==null && parent==null) {
            tick.run();
            return;
        }
        if (scope==null) ACTIVE.remove();
        else ACTIVE.set(scope);
        try {
            tick.run();
            if (scope!=null) scope.finish((ServerLevel)entity.level());
        } finally {
            if (parent==null) ACTIVE.remove();
            else ACTIVE.set(parent);
        }
    }

    static void hit(Projectile shot,LivingEntity victim) {
        var scope=ACTIVE.get();
        if (scope!=null && scope.shot==shot && victim.level()==shot.level()) scope.victim=victim;
    }

    static UseImpact contact(LivingEntity recipient) {
        var scope=ACTIVE.get();
        if (scope==null || scope.victim==null || ItemPowerActivation.inCallback()
                || recipient!=scope.victim && recipient!=scope.shot.getOwner()) return null;
        return scope.actions();
    }

    static boolean damage(LivingEntity victim,DamageSource cause,float amount,BooleanSupplier original) {
        var scope=ACTIVE.get();
        if (scope==null) return original.getAsBoolean();
        // A custom projectile may supply its own direct identity even when
        // it never dispatches the platform's cancellable collision event.
        if (cause.getDirectEntity()==scope.shot) hit(scope.shot,victim);
        var action=contact(victim);
        ACTIVE.remove();
        try {
            return action==null ? original.getAsBoolean() : action.damage(victim,cause,amount,original);
        } finally {
            ACTIVE.set(scope);
        }
    }

    private static FlightImpact source(LivingEntity who,Entity from) {
        var scope=ACTIVE.get();
        if (scope==null) return null;
        if (from==scope.shot && who!=scope.shot.getOwner()) hit(scope.shot,who);
        if (contact(who)==null) return null;
        return from==null || from==scope.shot || from==scope.user || from==who ? scope : null;
    }

    static boolean blockStatus(LivingEntity who,MobEffectInstance effect,Entity from) {
        var scope=source(who,from);
        if (scope==null) return false;
        var id=ToolWorkHooks.statusId(effect);
        return id!=null && scope.data.getCompound(Part.SHOT_STATUS.field)
                .hasUUID(HitStatuses.slot(who==scope.user,id.toString())+scope.suffix);
    }

    static void applied(LivingEntity who,MobEffectInstance effect,Entity from,boolean forced) {
        var scope=source(who,from);
        if (scope==null || scope.note==null) return;
        var id=ToolWorkHooks.statusId(effect);
        if (id==null) return;
        boolean self=who==scope.user;
        String slot=HitStatuses.slot(self,id.toString());
        if (scope.actions().select(who,"status/"+slot))
            HitStatuses.record(scope.note,slot,self,id.toString(),effect,forced,
                    from==scope.shot ? scope.user : from,scope.user);
    }
}
