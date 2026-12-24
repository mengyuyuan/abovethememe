package com.abovethememe.core.conceptknife;

import com.abovethememe.mixin.OwnerFollowAccess;
import com.abovethememe.mixin.TemptAccess;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import static com.abovethememe.core.conceptknife.FollowRules.*;

/** Resolve the species' own test on a detached instance, never a pointer to
 * the original selector. Prototypes belong to a level and are never spawned. */
public final class FollowMotion {
    record Profile(TemptAccess bait,double speed,double start,double stop) {}
    private final Map<String,Profile> profiles=new HashMap<>();

    static Profile profile(ServerLevel level,Piece p) {
        var profiles=ActionSites.get(level).following.profiles;
        String key=p.type()+"/"+p.slot().path();
        var result=profiles.get(key);
        if (result!=null) return result;
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(p.type()).orElse(null);
        if (type==null) return null;
        try {
            if (!(type.create(level) instanceof Mob mob)) return null;
            var wrapped=find(mob,p.slot());
            if (wrapped==null) return null;
            if (wrapped.getGoal() instanceof TemptAccess g)
                result=new Profile(g,g.above$speed(),0,2.5);
            else if (wrapped.getGoal() instanceof OwnerFollowAccess g)
                result=new Profile(null,g.above$speed(),g.above$start(),g.above$stop());
            if (result!=null) profiles.put(key,result);
            return result;
        } catch (RuntimeException | LinkageError missing) { return null; }
    }

    static boolean accepts(Profile profile,Piece p,Player candidate) {
        if (!p.senses()) return true;
        if (p.slot().owner()) return candidate.getUUID().equals(p.owner());
        try { return profile.bait.above$accepts(candidate); }
        catch (RuntimeException | LinkageError unavailable) { return false; }
    }
    static Player nearest(ServerLevel level,Vec3 position,Entity self,Profile profile,Piece p) {
        double range=p.slot().owner() ? Math.max(32,profile.start) : 10;
        double best=range*range;
        // The cutting player can also be the recorded owner. They cannot follow
        // themselves. Keep the real binding for pets, items and other recipients.
        boolean ownTrail=self instanceof Player && p.slot().owner() && self.getUUID().equals(p.owner());
        Player found=null;
        for (var next:level.players()) {
            if (self==next || !next.isAlive() || next.isSpectator()) continue;
            double distance=position.distanceToSqr(next.position());
            if (distance<=best && (ownTrail || accepts(profile,p,next))) {
                found=next;
                best=distance;
            }
        }
        return found;
    }

    static void refresh(LivingEntity actor) {
        if (!(actor instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
        var selector=mob.goalSelector;
        var old=selector.getAvailableGoals().stream().map(WrappedGoal::getGoal).filter(Pursue.class::isInstance).toList();
        old.forEach(selector::removeGoal);
        var list=attached(body(mob,false));
        if (list==null) return;
        for (int i=list.size()-1;i>=0;i--) {
            var p=parse(list.getString(i));
            if (p==null) continue;
            var settings=profile(level,p);
            if (settings!=null) selector.addGoal(1,new Pursue(mob,p,settings));
        }
    }
    /** Use the recipient's navigator and goal arbitration. Releasing LOOK
     * alone must not stop a path that another goal owns. */
    static final class Pursue extends Goal {
        final Mob mob;
        final Profile settings;
        final Piece part;
        Player target;
        private net.minecraft.world.level.pathfinder.Path last;
        private int wait;
        Pursue(Mob mob,Piece part,Profile settings) {
            this.mob=mob;
            this.part=part;
            this.settings=settings;
            setFlags(part.walks() ? EnumSet.of(Flag.LOOK,Flag.MOVE) : EnumSet.of(Flag.LOOK));
        }
        private boolean idle() {
            return mob.isPassenger() || mob.isLeashed()
                    || mob instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isOrderedToSit();
        }
        @Override public boolean canUse() {
            if (idle() || !(mob.level() instanceof ServerLevel level)) return false;
            target=nearest(level,mob.position(),mob,settings,part);
            return target!=null && (!part.walks() || mob.distanceToSqr(target)>=settings.start*settings.start);
        }
        @Override public boolean canContinueToUse() {
            if (idle() || target==null || !target.isAlive() || target.isSpectator() || target.level()!=mob.level()
                    || !accepts(settings,part,target)) return false;
            double distance=mob.distanceToSqr(target);
            double range=part.slot().owner() ? Math.max(32,settings.start) : 10;
            return distance<=range*range && (!part.walks() || !part.slot().owner() || distance>settings.stop*settings.stop);
        }
        @Override public void start() { wait=0; }
        private void halt() {
            if (last!=null && mob.getNavigation().getPath()==last) mob.getNavigation().stop();
            last=null;
        }
        @Override public void stop() { halt(); target=null; }
        @Override public void tick() {
            if (target==null) return;
            mob.getLookControl().setLookAt(target,30,30);
            if (!part.walks()) return;
            if (mob.distanceToSqr(target)<=settings.stop*settings.stop) { halt(); return; }
            if (--wait>0) return;
            wait=5;
            if (mob.getNavigation().moveTo(target,settings.speed)) last=mob.getNavigation().getPath();
            else wait=1; // A newly spawned mob can select a target before its first ground tick.
        }
    }

    public static void living(LivingEntity actor) {
        if (!(actor.level() instanceof ServerLevel level)) return;
        var list=attached(body(actor,false));
        if (actor instanceof Mob mob) {
            // Goal selectors are transient, including after chunk reload.
            if (list!=null && (mob.tickCount<=1 || mob.tickCount%40==0)
                    && mob.goalSelector.getAvailableGoals().stream().noneMatch(w->w.getGoal() instanceof Pursue))
                refresh(mob);
        } else if (actor.tickCount%3==0 && list!=null && actor.isAlive() && !actor.isSpectator()) {
            act(level,actor,list);
        }
    }
    public static void dropped(ItemEntity drop) {
        if (!(drop.level() instanceof ServerLevel level) || !drop.isAlive()) return;
        var list=attached(ConceptRules.data(drop.getItem()));
        if (list!=null) act(level,drop,list);
    }
    private static void act(ServerLevel level,Entity actor,ListTag list) {
        for (int i=list.size()-1;i>=0;i--) {
            var p=parse(list.getString(i));
            if (p==null) continue;
            var settings=profile(level,p);
            if (settings==null) continue;
            var target=nearest(level,actor.position(),actor,settings,p);
            if (target==null) continue;
            if (p.walks()) {
                if (actor instanceof ItemEntity drop) drift(drop,target,settings.speed);
                else if (!actor.isPassenger()) {
                    Vec3 delta=target.position().subtract(actor.position());
                    if (delta.lengthSqr()>settings.stop*settings.stop) {
                        Vec3 dir=new Vec3(delta.x,0,delta.z).normalize();
                        Vec3 v=actor.getDeltaMovement();
                        actor.setDeltaMovement(dir.scale(.26*settings.speed).add(0,
                                actor.horizontalCollision && actor.onGround() ? .42 : v.y,0));
                        actor.hurtMarked=true;
                    }
                }
            } else if (actor.tickCount%6==0) {
                if (actor instanceof ServerPlayer viewer)
                    level.sendParticles(viewer,ParticleTypes.END_ROD,true,target.getX(),target.getEyeY()+.4,target.getZ(),2,.12,.1,.12,0);
                else {
                    Vec3 ray=target.getEyePosition().subtract(actor.position()).normalize();
                    level.sendParticles(ParticleTypes.END_ROD,actor.getX(),actor.getY()+.2,actor.getZ(),0,ray.x,ray.y,ray.z,.1);
                }
            }
            return;
        }
    }
    static void drift(ItemEntity drop,Player target,double speed) {
        Vec3 delta=target.position().add(0,.35,0).subtract(drop.position());
        if (delta.lengthSqr()<.25) return;
        Vec3 step=delta.normalize().scale(Math.min(.48,.29*speed));
        if (drop.horizontalCollision && drop.onGround()) step=new Vec3(step.x,.4,step.z);
        drop.setDeltaMovement(step.add(0,.04,0));
        drop.hasImpulse=true;

    }

    public static ItemStack finish(ItemStack food,LivingEntity eater,Supplier<ItemStack> meal) {
        var list=attached(ConceptRules.data(food));
        if (list==null) return meal.get();
        var before=list.copy();
        int count=food.getCount();
        var result=meal.get();
        // A creative bite keeps the item, so detach the papers only after a successful finish.
        if (food.getCount()>=count && result==food && !(eater instanceof Player p && p.getAbilities().instabuild)) return result;
        if (!food.isEmpty()) ConceptRules.clear(food,LIST);
        if (result!=food && !result.isEmpty() && attached(ConceptRules.data(result))!=null) ConceptRules.clear(result,LIST);
        for (var value:before) change(body(eater,true),value.getAsString(),true);
        refresh(eater);
        return result;
    }
}
