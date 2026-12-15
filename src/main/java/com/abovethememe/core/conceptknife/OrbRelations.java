package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RelationBook.Edge;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.function.Supplier;

import static com.abovethememe.core.conceptknife.RelationBook.*;

/** The owner keeps the fixed end. A mobile destination is an entity UUID, or a
 * ticket travelling on one physical item/block. Old item tickets have no BODY. */
public final class OrbRelations {
    static final String KEY="relation:xp", MARK="abovethememe:xp_destination";
    static final String BODY="XpBody";
    static final String HINT="右键玩家、生物或方块，或在背包贴给一件物品。手持或丢出时吸引 12 格内的经验球，吃完转给食用者。按 X 切回，对空归还。";
    private static final String PULLED="abovethememe:xp_redirect_until";
    private OrbRelations() {}

    static UUID stamp(CompoundTag unit) {
        if (unit==null || !unit.contains(MARK)) return null;
        var tag=unit.getCompound(MARK);
        return tag.hasUUID(STAMP) ? tag.getUUID(STAMP) : null;
    }
    private static Edge ticket(RelationBook book,CompoundTag unit) {
        if (unit==null || !unit.contains(MARK)) return null;
        var edge=book.stamped(unit.getCompound(MARK));
        return portable(edge) ? edge : null;
    }
    private static boolean portable(Edge edge) {
        return edge!=null && edge.live() && edge.kind().equals(MAGNET) && !edge.data().hasUUID(BODY);
    }
    static Edge item(RelationBook book,ItemStack stack) {
        return stack.getCount()==1 ? ticket(book,ConceptRules.data(stack)) : null;
    }
    // Placement is already committed. Reissue the live ticket before the unit
    // enters block storage, so a copy of its former item cannot take over.
    static void placed(ServerLevel level,CompoundTag unit) {
        if (!unit.contains(MARK)) return;
        var book=RelationBook.get(level);
        var edge=ticket(book,unit);
        if (edge==null) {
            unit.remove(MARK);
            return;
        }
        var fresh=book.issue(edge.owner(),MAGNET,edge.data().copy());
        unit.getCompound(MARK).putUUID(STAMP,fresh.id());
    }
    static Edge attached(Focus f,RelationBook book) {
        var edge=book.current(f.actor().getUUID(),MAGNET);
        if (edge==null || !edge.live()) return null;
        if (f.item()) return item(book,f.stack())==edge ? edge : null;
        if (f.target() instanceof LivingEntity living)
            return edge.data().hasUUID(BODY) && living.getUUID().equals(edge.data().getUUID(BODY)) ? edge : null;
        return f.block() && portable(edge) && f.pos().equals(BlockSurfaces.orbPosition(f.level(),edge.id())) ? edge : null;
    }
    static boolean bind(Focus f,RelationBook book,Edge edge) {
        if (f.self()) return true; // Return to vanilla pickup range and targeting.
        if (f.target() instanceof LivingEntity living) {
            inherit(book,edge,living);
            return true;
        }
        var tag=new CompoundTag();
        tag.putUUID(STAMP,edge.id());
        if (f.block()) {
            var state=f.level().getBlockState(f.pos());
            if (state.isAir() || state.is(Blocks.MOVING_PISTON) || serving(f.level(),f.pos())!=null) return false;
            BlockSurfaces.orb(f.level(),f.pos(),edge.id(),tag);
        } else if (f.item() && f.stack().getCount()==1 && !ConceptRules.special(f.stack()) && item(book,f.stack())==null) {
            ConceptRules.write(f.stack()).put(MARK,tag);
        } else return false;
        edge.data().putBoolean("Live",true);
        book.setDirty();
        return true;
    }
    static void detach(Focus f,Edge edge) {
        if (f.item()) {
            ConceptRules.clear(f.stack(),MARK);
            return;
        }
        if (!portable(edge)) return;
        // X works across dimensions and without loading the block's chunk.
        for (var level:f.level().getServer().getAllLevels()) {
            var at=BlockSurfaces.orbPosition(level,edge.id());
            if (at!=null) BlockSurfaces.orb(level,at,edge.id(),null);
        }
    }
    private static void inherit(RelationBook book,Edge edge,LivingEntity living) {
        if (book.current(edge.owner(),MAGNET)!=edge) return;
        edge.data().putUUID(BODY,living.getUUID());
        edge.data().putBoolean("Live",true);
        book.setDirty();
    }
    static Edge serving(ServerLevel level,BlockPos pos) {
        var units=BlockSurfaces.orbUnits(level,pos);
        if (units==null) return null;
        for (var unit:units) {
            if (!unit.contains(MARK)) continue;
            var edge=ticket(RelationBook.get(level),unit);
            if (edge!=null) return edge;
        }
        return null;
    }
    static void bite(ServerLevel level,BlockPos pos,Edge edge,Player eater) {
        if (edge==null || !portable(edge)) return;
        BlockSurfaces.orb(level,pos,edge.id(),null);
        inherit(RelationBook.get(level),edge,eater);
    }

    public static ItemStack finish(ItemStack food,LivingEntity eater,Supplier<ItemStack> meal) {
        if (!(eater.level() instanceof ServerLevel level) || stamp(ConceptRules.data(food))==null) return meal.get();
        var book=RelationBook.get(level);
        var edge=item(book,food);
        if (edge==null || !DeathMeal.canEat(food)) return meal.get();
        int before=food.getCount();
        var result=meal.get();
        if (food.getCount()<before || result!=food || eater instanceof Player p && p.getAbilities().instabuild) {
            inherit(book,edge,eater);
            clear(food,edge);
            if (result!=food) clear(result,edge);
        }
        return result;
    }
    private static void clear(ItemStack stack,Edge edge) {
        if (!stack.isEmpty() && edge.id().equals(stamp(ConceptRules.data(stack)))) ConceptRules.clear(stack,MARK);
    }
    static InteractionResult feed(Animal target,ItemStack food,Supplier<InteractionResult> meal) {
        if (!(target.level() instanceof ServerLevel level) || stamp(ConceptRules.data(food))==null
                || !target.isFood(food)) return meal.get();
        var book=RelationBook.get(level);
        var edge=item(book,food);
        if (edge==null) return meal.get();
        int before=food.getCount(), age=target.getAge();
        boolean love=target.isInLove();
        float hp=target.getHealth();
        var result=meal.get();
        if (result.consumesAction() && (food.getCount()<before || !love && target.isInLove()
                || age<0 && target.getAge()>age || target.getHealth()>hp)) {
            inherit(book,edge,target);
            clear(food,edge);
        }
        return result;
    }

    // Keep the old immediate held/drop impulse. A short-lived override must not
    // suppress vanilla targeting once this particular owner has recalled it.
    static void attract(Entity center,ItemStack stack) {
        if (!(center.level() instanceof ServerLevel level) || stack.isEmpty()) return;
        var unit=ConceptRules.data(stack);
        if (unit==null || !unit.contains(MARK) || stack.getCount()!=1) return;
        var edge=ticket(RelationBook.get(level),unit);
        if (edge==null || DirectionRules.sign(edge.data())==0) return;
        var point=point(center);
        for (var orb:level.getEntitiesOfClass(ExperienceOrb.class,center.getBoundingBox().inflate(12),Entity::isAlive)) {
            if (point.distanceToSqr(orb.position())>144) continue;
            var hold=new CompoundTag();
            hold.putUUID(STAMP,edge.id());
            hold.putLong("Until",level.getGameTime()+2);
            orb.getPersistentData().put(PULLED,hold);
            pull(orb,point,edge);
        }
    }
    private static Vec3 point(Entity center) {
        return center.position().add(0,center.getBbHeight()*.45,0);
    }
    private static void pull(ExperienceOrb orb,Vec3 point,Edge edge) {
        Vec3 delta=point.subtract(orb.position());
        orb.setDeltaMovement(delta.normalize().scale(DirectionRules.sign(edge.data())*Math.min(.52,delta.length())));
    }
    private static Vec3 center(ServerLevel level,Edge edge) {
        if (edge.data().hasUUID(BODY)) {
            var entity=level.getEntity(edge.data().getUUID(BODY));
            return entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator() ? point(entity) : null;
        }
        var pos=BlockSurfaces.orbPosition(level,edge.id());
        return pos!=null && level.hasChunkAt(pos) ? Vec3.atCenterOf(pos) : null;
    }
    static Player choose(ExperienceOrb orb,Player current) {
        if (!(orb.level() instanceof ServerLevel level)) return current;
        var book=RelationBook.get(level);
        var magnets=book.forKind(MAGNET);
        if (magnets.isEmpty()) return current;
        var data=orb.getPersistentData();
        if (data.contains(PULLED)) {
            var hold=data.getCompound(PULLED);
            var carried=book.stamped(hold);
            if (hold.getLong("Until")>level.getGameTime() && portable(carried)
                    && DirectionRules.sign(carried.data())!=0) return null;
            data.remove(PULLED);
        }
        // Only severed XP relations participate. Never scan world blocks or
        // loaded mobs. Equal distances have a stable winner, independent of tick order.
        Edge nearest=null;
        Vec3 dest=null;
        double best=144;
        for (var edge:magnets.values()) {
            if (!edge.live() || DirectionRules.sign(edge.data())==0) continue;
            var point=center(level,edge);
            if (point==null) continue;
            double distance=point.distanceToSqr(orb.position());
            if (distance>best || distance==best && nearest!=null && nearest.id().compareTo(edge.id())<0) continue;
            nearest=edge;
            dest=point;
            best=distance;
        }
        if (nearest!=null) {
            pull(orb,dest,nearest);
            return null;
        }
        if (current==null || !magnets.containsKey(current.getUUID())) return current;
        return level.getNearestPlayer(orb.getX(),orb.getY(),orb.getZ(),8,
                player->player!=null && player.isAlive() && !player.isSpectator() && !magnets.containsKey(player.getUUID()));
    }
}
