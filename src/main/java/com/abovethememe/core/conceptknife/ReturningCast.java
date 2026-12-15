package com.abovethememe.core.conceptknife;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Returning casts implemented as plain entities, with a player UUID on the
 * server and a synchronized numeric owner, state and display on the client. */
final class ReturningCast {
    private ReturningCast() {}

    private record Shape(EntityDataAccessor<Integer> owner,EntityDataAccessor<Integer> state,
                         EntityDataAccessor<ItemStack> stack,int back,Field damage,EntityDataAccessor<Boolean> heavy,
                         EntityDataAccessor<Float> x,EntityDataAccessor<Float> y,EntityDataAccessor<Float> z) {}

    @SuppressWarnings("unchecked")
    private static <T> EntityDataAccessor<T> slot(Class<?> type,String name,Class<T> value) throws ReflectiveOperationException {
        Field field;
        try { field=type.getDeclaredField(name); }
        catch (NoSuchFieldException absent) { return null; }
        if (!Modifier.isStatic(field.getModifiers()) || field.getType()!=EntityDataAccessor.class
                || !(field.getGenericType() instanceof ParameterizedType generic)
                || generic.getActualTypeArguments()[0]!=value || !field.trySetAccessible())
            throw new IllegalAccessException(name);
        return (EntityDataAccessor<T>)field.get(null);
    }

    // Inspect once, never invoke a mod's throw, tick or pickup method to identify it.
    private static final ClassValue<Optional<Shape>> SHAPES=new ClassValue<>() {
        @Override protected Optional<Shape> computeValue(Class<?> type) {
            try {
                for (Class<?> c=type;c!=null && c!=Entity.class;c=c.getSuperclass()) {
                    try {
                        if (c.getDeclaredMethod("getDisplayStack").getReturnType()!=ItemStack.class
                                || c.getDeclaredMethod("getOwner").getReturnType()!=Player.class) continue;
                        Field back;
                        try { back=c.getDeclaredField("RETURN"); }
                        catch (NoSuchFieldException absent) { back=c.getDeclaredField("RETURNING"); }
                        if (back.getType()!=int.class || !Modifier.isStatic(back.getModifiers())
                                || !Modifier.isFinal(back.getModifiers()) || !back.trySetAccessible()) continue;
                        String method=back.getName().equals("RETURN") ? "tickReturn" : "tickReturning";
                        if (c.getDeclaredMethod(method).getReturnType()!=void.class) continue;
                        var owner=slot(c,"OWNER",Integer.class);
                        var state=slot(c,"STATE",Integer.class);
                        var stack=slot(c,"STACK",ItemStack.class);
                        if (owner==null || state==null || stack==null) continue;
                        Field damage=null;
                        try {
                            damage=c.getDeclaredField("damage");
                            if (damage.getType()!=float.class || Modifier.isStatic(damage.getModifiers())
                                    || Modifier.isFinal(damage.getModifiers()) || !damage.trySetAccessible()) continue;
                        } catch (NoSuchFieldException absent) { /* fixed or synchronized damage */ }
                        var x=slot(c,"DIR_X",Float.class);
                        var y=slot(c,"DIR_Y",Float.class);
                        var z=slot(c,"DIR_Z",Float.class);
                        if ((x==null)!=(y==null) || (x==null)!=(z==null)) continue;
                        return Optional.of(new Shape(owner,state,stack,back.getInt(null),damage,
                                slot(c,"HEAVY",Boolean.class),x,y,z));
                    } catch (NoSuchFieldException | NoSuchMethodException absent) { /* try the base class */ }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                // Unknown layouts stay with the source item.
            }
            return Optional.empty();
        }
    };

    static boolean supported(Class<?> type) { return SHAPES.get(type).isPresent(); }

    static boolean matches(Entity e,LivingEntity user,ItemStack hand) {
        var shape=SHAPES.get(e.getClass()).orElse(null);
        if (shape==null) return true;
        var data=e.getEntityData();
        return !hand.isEmpty() && data.get(shape.owner)==user.getId()
                && data.get(shape.stack).is(hand.getItem()) && data.get(shape.state)!=shape.back;
    }

    // Some tools send a separate air-throw packet outside every item callback.
    // Require both owner channels and the actual main-hand display item.
    static boolean independent(ServerLevel level,Entity e,BooleanSupplier original) {
        if (e.level()!=level || !ShotOwner.plain(e) || !supported(e.getClass()) || KnifeCombatMemory.isReplay(e)
                || !(ShotOwner.owner(e) instanceof ServerPlayer player)
                || !matches(e,player,player.getMainHandItem())) return original.getAsBoolean();
        return UseEmissions.gesture(player.getMainHandItem(),player,UseEmissions.Gesture.THROW,null,null,()->{
            var scope=UseEmissions.spawns();
            return scope==null ? original.getAsBoolean() : scope.emit(level,e,original);
        });
    }

    // An item may mark a launch even after addFreshEntity returns false.
    // Clear only links to the exact entities suppressed in this call.
    static void clear(ItemStack hand,Set<UUID> blocked) {
        var tag=ConceptRules.data(hand);
        if (tag==null) return;
        for (String name:Set.copyOf(tag.getAllKeys()))
            if (tag.hasUUID(name) && blocked.contains(tag.getUUID(name))) ConceptRules.clear(hand,name);
    }

    record Aim(Vec3 point,Vec3 velocity) {}

    private static Vec3 aim(LivingEntity user,LivingEntity target,boolean aimed) {
        if (aimed && target!=null && user!=target) {
            var line=target.getBoundingBox().getCenter().subtract(user.getEyePosition());
            if (line.lengthSqr()>1e-8) return line.normalize();
        }
        return user.getLookAngle().normalize();
    }

    // Separate vertical launch bias from forward motion. At the poles
    // only the component on the firing axis is observable.
    private static void vector(CompoundTag tag,String key,Vec3 v,Vec3 dir) {
        double forward=dir.horizontalDistanceSqr()<1e-8 ? v.dot(dir)
                : (dir.x*v.x+dir.z*v.z)/dir.horizontalDistanceSqr();
        tag.putDouble(key,forward);
        tag.putDouble(key+"Lift",v.y-dir.y*forward);
    }

    private static Vec3 vector(CompoundTag tag,String key,Vec3 dir) {
        return dir.scale(tag.getDouble(key)).add(0,tag.getDouble(key+"Lift"),0);
    }

    static boolean capture(Entity e,LivingEntity user,LivingEntity target,CompoundTag row) {
        var shape=SHAPES.get(e.getClass()).orElse(null);
        if (shape==null) return false;
        var data=e.getEntityData();
        var display=data.get(shape.stack);
        if (display.isEmpty() || data.get(shape.owner)!=user.getId() || data.get(shape.state)==shape.back) return false;
        var recipe=new CompoundTag();
        recipe.putString("display",BuiltInRegistries.ITEM.getKey(display.getItem()).toString());
        if (shape.heavy!=null) recipe.putBoolean("heavy",data.get(shape.heavy));
        if (shape.damage!=null) try {
            float value=shape.damage.getFloat(e);
            if (!Float.isFinite(value)) return false;
            recipe.putFloat("damage",value);
        } catch (IllegalAccessException unavailable) { return false; }
        var velocity=e.getDeltaMovement();
        boolean aimed=target!=null && user!=target && velocity.normalize().dot(aim(user,target,true))>.999999;
        var dir=aim(user,target,aimed);
        recipe.putBoolean("aimed",aimed);
        vector(recipe,"offset",e.position().subtract(user.getEyePosition()),dir);
        vector(recipe,"speed",velocity,dir);
        row.put("returning",recipe);
        return true;
    }

    static Aim restore(Entity e,LivingEntity user,LivingEntity target,CompoundTag recipe) {
        var shape=SHAPES.get(e.getClass()).orElse(null);
        var id=ResourceLocation.tryParse(recipe.getString("display"));
        if (shape==null || id==null) return null;
        var item=BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item==null) return null;
        var dir=aim(user,target,recipe.getBoolean("aimed"));
        var data=e.getEntityData();
        data.set(shape.owner,user.getId());
        data.set(shape.stack,new ItemStack(item));
        if (shape.heavy!=null) data.set(shape.heavy,recipe.getBoolean("heavy"));
        if (shape.damage!=null) try { shape.damage.setFloat(e,recipe.getFloat("damage")); }
        catch (IllegalAccessException unavailable) { return null; }
        if (shape.x!=null) {
            data.set(shape.x,(float)dir.x);
            data.set(shape.y,(float)dir.y);
            data.set(shape.z,(float)dir.z);
        }
        if (!(user instanceof Player)) {
            var point=user.getEyePosition().add(0,-.4,0);
            var anchor=new CompoundTag();
            anchor.putDouble("x",point.x);
            anchor.putDouble("y",point.y);
            anchor.putDouble("z",point.z);
            e.getPersistentData().put(ANCHOR,anchor);
        }
        return new Aim(user.getEyePosition().add(vector(recipe,"offset",dir)),vector(recipe,"speed",dir));
    }

    static final String ANCHOR="abovethememe:return_anchor";

    // The native return path expects a Player. Keep its outbound flight and
    // impact intact. Only guide the final leg for mobs and block emitters.
    static boolean returning(Entity e) {
        if (!(e.getPersistentData().get(ANCHOR) instanceof CompoundTag anchor)) return false;
        var shape=SHAPES.get(e.getClass()).orElse(null);
        if (shape==null || e.getEntityData().get(shape.state)!=shape.back) return false;
        var owner=ShotOwner.owner(e);
        var point=owner!=null ? owner.getEyePosition().add(0,-.4,0)
                : new Vec3(anchor.getDouble("x"),anchor.getDouble("y"),anchor.getDouble("z"));
        var delta=point.subtract(e.position());
        double step=Math.min(3,Math.max(.7,e.getDeltaMovement().length()+.15));
        if (delta.lengthSqr()<=step*step) {
            e.setPos(point);
            e.discard();
        } else {
            var motion=delta.normalize().scale(step);
            e.setDeltaMovement(motion);
            e.setPos(e.position().add(motion));
            e.hasImpulse=true;
        }
        return true;
    }
}
