package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/** The launch establishes identity. Collision only selects a participant;
 * observe actual operations inside the projectile tick, never nearby events. */
public final class FlightImpact {
    private static final String DATA="abovethememe:flight";
    private static final ThreadLocal<FlightImpact> ACTIVE=new ThreadLocal<>();
    private static final Part[] PARTS={Part.SHOT_DAMAGE,Part.SHOT_STATUS,Part.SHOT_FIRE,Part.SHOT_PUSH,Part.SHOT_HEAL,
            Part.SHOT_BLINK,Part.SHOT_COOLDOWN,Part.SHOT_SOUND,Part.SHOT_PARTICLE};
    private static final Pattern SUFFIX=Pattern.compile(
            "@shot/(?:use|release|held|block|first|entity|left|throw|complete|swing|check|start|mine)/[a-z0-9_.-]+:[a-z0-9_./-]+(?:#[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})?");

    static boolean validSuffix(String suffix) { return SUFFIX.matcher(suffix).matches(); }

    static boolean altered(ItemStack stack) {
        var data=ConceptRules.data(stack);
        if (data!=null) for (var part:PARTS)
            if (data.contains(part.field) || ImpactFlip.supports(part) && data.contains(ImpactFlip.field(part))) return true;
        return false;
    }

    // A reversed heal may synchronously call hurt. Do not let it create a
    // damage sample or replace the current collision's selected recipient.
    static FlightImpact suspend() {
        var previous=ACTIVE.get();
        if (previous!=null) ACTIVE.remove();
        return previous;
    }

    static void resume(FlightImpact previous) {
        if (previous!=null) ACTIVE.set(previous);
    }

    // The bow, a borrowed launcher and a finite volley must filter the same
    // fields. Copy all launch modes until the projectile type is known.
    static CompoundTag mask(CompoundTag source,String suffix) {
        var result=new CompoundTag();
        if (source==null || source.isEmpty()) return result;
        for (var part:PARTS) {
            if (source.get(part.field) instanceof CompoundTag cuts) {
                var selected=new CompoundTag();
                for (var slot:cuts.getAllKeys())
                    if (cuts.hasUUID(slot) && (suffix==null || slot.endsWith(suffix)))
                        selected.putUUID(slot,cuts.getUUID(slot));
                if (!selected.isEmpty()) result.put(part.field,selected);
            }
            if (!ImpactFlip.supports(part)) continue;
            String field=ImpactFlip.field(part);
            if (!(source.get(field) instanceof CompoundTag flips)) continue;
            var selected=new CompoundTag();
            for (var slot:flips.getAllKeys()) {
                if (!flips.contains(slot,Tag.TAG_BYTE) || flips.getByte(slot)!=1) continue;
                String mode=ReleaseSamples.suffix(slot);
                if (suffix==null ? validSuffix(mode) : suffix.equals(mode)) selected.putBoolean(slot,true);
            }
            if (!selected.isEmpty()) result.put(field,selected);
        }
        return result;
    }

    static String key(ItemStack stack) {
        return ObservedItemUse.heldKey(stack)+"/impact";
    }

    static String profile(ItemStack stack,Part part) {
        return key(stack)+(part.flightMedia() ? "/"+part.channel().name : "");
    }

    private static String stage(Part part,String hold) {
        if (part.press() && UseEmissions.click(hold)) return hold.substring(1);
        return part.release() ? "release" : part.continuous() ? "held" : "use";
    }

    // Separate observations by the complete recipe. Keep the original ticket
    // address on the bottle itself so 0.17.35 cuts and transferred launchers
    // still agree about which effect is absent.
    private static String mode(ItemStack stack,String profile) {
        return stack.getItem() instanceof net.minecraft.world.item.ThrowablePotionItem
                ? ObservedItemUse.itemMode(stack,false) : ReleaseSamples.mode(profile);
    }

    static String suffix(ItemStack stack,Part part,String type) {
        return suffix(stack,part,type,"");
    }

    static String suffix(ItemStack stack,Part part,String type,String hold) {
        return "@shot/"+stage(part,hold)+"/"+type+mode(stack,key(stack));
    }

    static String title(String title,String slot) {
        String suffix=ReleaseSamples.suffix(slot);
        if (!validSuffix(suffix)) return title;
        int end=suffix.indexOf('#');
        String type=suffix.substring(suffix.indexOf('/',6)+1,end<0 ? suffix.length() : end);
        String stage=suffix.startsWith("@shot/release/") ? "松手" : suffix.startsWith("@shot/held/") ? "按住"
                : UseEmissions.stage("@"+suffix.substring(6,suffix.indexOf('/',6)));
        return title+" · "+stage+" · "+type;
    }

    // Read before the item can be consumed, but bind only after successful insertion.
    static final class Launch {
        final String profile,phase,mode;
        final boolean learn;
        final CompoundTag cuts,grants;

        Launch(ItemStack stack,Part part,boolean learn,String hold) {
            profile=key(stack);
            phase=stage(part,hold);
            mode=mode(stack,profile);
            this.learn=learn;
            cuts=mask(ConceptRules.data(stack),null);
            grants=MiningGrants.on(stack);
        }

        void stamp(Entity shot,ResourceLocation type,LivingEntity user) {
            String suffix="@shot/"+phase+"/"+type+mode;
            FlightImpact.stamp(shot,learn ? profile : null,suffix,user.getUUID(),cuts);
            LandingGrants.stamp(shot,grants);
        }
    }

    static void stamp(Entity shot,String profile,String suffix,UUID owner,CompoundTag cuts) {
        if (!validSuffix(suffix)) return;
        var tag=mask(cuts,suffix);
        if (profile!=null && owner!=null) {
            tag.putString("profile",profile);
            tag.putUUID("owner",owner);
        }
        if (tag.isEmpty()) return;
        tag.putString("suffix",suffix);
        shot.getPersistentData().put(DATA,tag);
        // A replay is stamped before spawn. Its viewers receive the mask at StartTracking.
        if (shot.level().getEntity(shot.getId())==shot) FlightVisuals.attached(shot);
    }

    private final Entity shot;
    private final String suffix;
    private final CompoundTag data;
    private LivingEntity victim,user,doseRecipient,arrival;
    private UseImpact impact;
    private HitMedia media;
    private Runnable landing;
    private CompoundTag note;

    private FlightImpact(Entity shot,CompoundTag tag) {
        this.shot=shot;
        data=tag;
        suffix=tag.getString("suffix");
    }

    static CompoundTag data(Entity shot) {
        return shot.getPersistentData().get(DATA) instanceof CompoundTag tag ? tag : null;
    }

    static LivingEntity owner(Entity e) {
        if (e instanceof Projectile p) return p.getOwner() instanceof LivingEntity living ? living : null;
        if (e instanceof AreaEffectCloud cloud) return cloud.getOwner();
        if (e instanceof EvokerFangs fangs) return fangs.getOwner();
        return ShotOwner.owner(e);
    }

    // A bottle can already be gone when the cloud applies its first dose.
    // Copy the flight's original identity and cuts, never a nearby item's state.
    public static void spawned(Entity child) {
        var scope=ACTIVE.get();
        if (scope==null || !(child instanceof AreaEffectCloud cloud) || child.isRemoved()
                || !(scope.shot instanceof Projectile || ShotOwner.plain(scope.shot))
                || scope.shot.level()!=child.level() || ItemPowerActivation.inCallback()
                || VanillaAndForgeCloud.isReplay(child) || child.getPersistentData().contains(DATA)) return;
        var caster=cloud.getOwner();
        if (caster!=null && caster==owner(scope.shot)) {
            child.getPersistentData().put(DATA,scope.data.copy());
            FlightVisuals.attached(child);
        }
    }

    // A deflection or a transferred owner keeps the launch-time cuts but
    // cannot teach the old tool the new wielder's effects.
    private boolean learn() {
        return learn(shot,data,user);
    }

    static boolean learn(Entity shot,CompoundTag data,LivingEntity user) {
        return user!=null && data.hasUUID("owner") && data.getUUID("owner").equals(user.getUUID())
                && owner(shot)==user && !KnifeCombatMemory.isReplay(shot) && !VanillaAndForgeCloud.isReplay(shot);
    }

    private UseImpact actions() {
        if (impact==null) {
            user=owner(shot);
            if (learn()) note=new CompoundTag();
            impact=new UseImpact(user,data,suffix,note,Part.SHOT_DAMAGE,Part.SHOT_FIRE,Part.SHOT_PUSH,Part.SHOT_HEAL,shot);
        }
        return impact;
    }

    // Some projectiles (including a pearl hitting a block) charge their
    // caster fall damage without an entity collision or a damage source
    // pointing back to the shot. Keep this association local to its tick.
    static void arrival(Entity shot,LivingEntity caster) {
        var scope=ACTIVE.get();
        if (scope!=null && scope.shot==shot && caster==owner(shot)) scope.arrival=caster;
    }

    static BlinkTransfer.Scope blink(LivingEntity who) {
        var scope=ACTIVE.get();
        if (scope==null || ItemPowerActivation.inCallback() || ConceptItemGrafting.isInItemPowerProxy()
                || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()) return null;
        var caster=owner(scope.shot);
        if (caster==null || who!=caster && who!=scope.victim) return null;
        scope.actions();
        return new BlinkTransfer.Scope(caster,scope.victim,scope.data.getCompound(Part.SHOT_BLINK.field),
                scope.suffix,scope.learn() ? scope.note : null,scope.shot,false);
    }

    static boolean cooldown(net.minecraft.world.item.ItemCooldowns tracker,net.minecraft.world.item.Item item,int ticks) {
        var scope=ACTIVE.get();
        if (scope==null || ItemPowerActivation.inCallback() || ConceptItemGrafting.isInItemPowerProxy()
                || !(owner(scope.shot) instanceof net.minecraft.world.entity.player.Player player)
                || player.getCooldowns()!=tracker) return false;
        String id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
        if (scope.data.getCompound(Part.SHOT_COOLDOWN.field).hasUUID(id+scope.suffix)) return true;
        String profile=scope.data.getString("profile");
        if (!(profile.startsWith(id+"@") || profile.startsWith(id+"#")) || !learn(scope.shot,scope.data,player))
            return false;
        scope.actions();
        if (scope.note!=null && scope.user==player) CooldownTransfer.record(scope.note,id,ticks);
        return false;
    }

    static HitMedia media() {
        var scope=ACTIVE.get();
        if (scope==null || ItemPowerActivation.inCallback() || ConceptItemGrafting.isInItemPowerProxy()
                || DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()) return null;
        if (scope.media==null) {
            var caster=owner(scope.shot);
            scope.media=new HitMedia(scope.shot,caster,scope.data,scope.suffix,learn(scope.shot,scope.data,caster));
        }
        return scope.media;
    }

    private void finish(ServerLevel level) {
        FlightVisuals.advanced(shot,data);
        if (media!=null && learn(shot,data,owner(shot))) {
            // Large trails must never displace a damage, status or sound sample.
            var sample=new CompoundTag();
            media.finish(sample);
            for (String channel:sample.getAllKeys()) {
                var batch=new CompoundTag();
                batch.put(channel,sample.get(channel));
                ObservedItemUse.get(level).hits.remember(data.getString("profile")+"/"+channel+suffix,batch,null);
            }
        }
        if (note==null || note.isEmpty() || !learn()) return;
        // Keep one bounded history record per projectile and launch phase.
        // Repeating the long phase/type/mode suffix on every effect would
        // exhaust a tool's sample budget with only a few different shots.
        ObservedItemUse.get(level).hits.remember(data.getString("profile")+suffix,note,null);
    }

    public static boolean tracked(Entity entity) {
        return ACTIVE.get()!=null || !(entity instanceof LivingEntity) && (entity.getPersistentData().contains(DATA)
                || LandingGrants.tracked(entity) || entity.getPersistentData().contains(ReturningCast.ANCHOR));
    }

    public static void tick(Entity entity,Runnable tick) {
        if (ReturningCast.returning(entity)) return;
        var parent=ACTIVE.get();
        FlightImpact scope=null;
        if (entity.level() instanceof ServerLevel && entity.getPersistentData().get(DATA) instanceof CompoundTag data
                && (entity instanceof Projectile || entity instanceof AreaEffectCloud
                || entity instanceof EvokerFangs || ShotOwner.plain(entity)))
            scope=new FlightImpact(entity,data);
        else if (entity.level() instanceof ServerLevel && LandingGrants.tracked(entity))
            scope=new FlightImpact(entity,new CompoundTag());
        if (scope==null && parent==null) {
            tick.run();
            return;
        }
        if (scope==null) ACTIVE.remove();
        else ACTIVE.set(scope);
        try {
            tick.run();
            if (scope!=null) scope.finish((ServerLevel)entity.level());
            if (scope!=null && scope.landing!=null) {
                ACTIVE.remove();
                scope.landing.run();
            }
        } finally {
            if (parent==null) ACTIVE.remove();
            else ACTIVE.set(parent);
        }
    }

    static void collision(Projectile shot,net.minecraft.world.phys.HitResult result) {
        if (result instanceof net.minecraft.world.phys.EntityHitResult event
                && event.getEntity() instanceof LivingEntity target) hit(shot,target);
        var landing=LandingGrants.take(shot,result);
        if (landing==null) return;
        var scope=ACTIVE.get();
        if (scope!=null && scope.shot==shot) scope.landing=landing;
        else landing.run();
    }

    public static void hit(Entity shot,LivingEntity victim) {
        var scope=ACTIVE.get();
        if (scope!=null && scope.shot==shot && victim.level()==shot.level()) scope.victim=victim;
    }

    // A splash may hit the ground, and an instant dose needn't apply any
    // status. The potion call identifies just this recipient for this dose.
    public static void instant(Entity source,LivingEntity target,Runnable operation) {
        var scope=ACTIVE.get();
        if (scope==null || source!=scope.shot || target.level()!=source.level()) {
            operation.run();
            return;
        }
        var previous=scope.doseRecipient;
        scope.doseRecipient=target;
        try {
            operation.run();
        } finally {
            scope.doseRecipient=previous;
        }
    }

    static UseImpact healing(LivingEntity recipient) {
        var scope=ACTIVE.get();
        if (scope==null || ItemPowerActivation.inCallback()) return null;
        if (scope.doseRecipient!=null) return scope.doseRecipient==recipient ? scope.actions() : null;
        return contact(recipient);
    }

    static UseImpact contact(LivingEntity recipient) {
        var scope=ACTIVE.get();
        if (scope==null || scope.victim==null || ItemPowerActivation.inCallback()
                || recipient!=scope.victim && recipient!=owner(scope.shot)) return null;
        return scope.actions();
    }

    static boolean damage(LivingEntity victim,DamageSource cause,float amount,BooleanSupplier original) {
        var scope=ACTIVE.get();
        if (scope==null) return original.getAsBoolean();
        // A custom projectile may supply its own direct identity even when
        // it never dispatches the platform's cancellable collision event.
        var direct=cause.getDirectEntity();
        // Some continuous casts attribute the hit directly to the caster.
        // Require the same caster in both roles and a matching paired field
        // on the entity currently ticking. Never claim by time or proximity.
        if (direct==scope.shot) hit(scope.shot,victim);
        else if (ShotOwner.effect(scope.shot)) {
            if (direct!=null && direct==cause.getEntity() && direct==owner(scope.shot)) hit(scope.shot,victim);
            else scope.victim=null; // A different attacker must not inherit the previous contact.
        }
        var action=contact(victim);
        if (scope.arrival==victim && victim==owner(scope.shot) && direct==null && cause.getEntity()==null
                && cause.is(net.minecraft.world.damagesource.DamageTypes.FALL) && !ItemPowerActivation.inCallback()) {
            action=scope.actions();
            scope.arrival=null;
        }
        ACTIVE.remove();
        try {
            return action==null ? original.getAsBoolean() : action.damage(victim,cause,amount,original);
        } finally {
            ACTIVE.set(scope);
        }
    }

    public static boolean burn(Entity entity,int ticks) {
        if (ticks<=0 || ACTIVE.get()==null || !(entity instanceof LivingEntity who)) return false;
        var impact=contact(who);
        return impact!=null && impact.fire(who,ticks/20f,ticks);
    }

    private static FlightImpact source(LivingEntity who,Entity from) {
        var scope=ACTIVE.get();
        if (scope==null) return null;
        // A cloud or splash can select several targets even when the bottle hit a block.
        if (from==scope.shot || (scope.shot instanceof AreaEffectCloud || scope.shot instanceof ThrownPotion)
                && from!=null && from==owner(scope.shot)) hit(scope.shot,who);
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
