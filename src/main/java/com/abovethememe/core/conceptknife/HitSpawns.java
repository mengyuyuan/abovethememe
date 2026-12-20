package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.mixin.HitBoltAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Direct attack entities of one synchronous item hit. Only successful spawns
 * are learned. The detached sheet refers to a server-side attack description,
 * never a serialized entity or the previous wielder's identity. */
public final class HitSpawns {
    private final LivingEntity user,target;
    private final Vec3 site;
    private final CompoundTag holes;
    private final boolean learn;
    private CompoundTag groups;

    static final int MAX_FORMATION_BYTES=65536;
    // Delays below are local to one cast. A world tick or an entity's age
    // must not follow it into a later encounter.
    static boolean timing(String name) {
        return switch (name.replace("_","").toLowerCase(java.util.Locale.ROOT)) {
            case "warmup", "warmupticks", "warmupdelay", "warmupdelayticks", "delay", "delayticks",
                 "waittime", "waitticks", "activationdelay", "lifespan", "lifetime", "maxticks" -> true;
            default -> false;
        };
    }

    static final String MEAL="abovethememe:meal_cloud";

    CompoundTag groups() { return groups; }
    private boolean inside;
    private final boolean cast;
    private final FlightImpact.Launch launch;
    private final String hold;
    private final ItemStack hand;
    private java.util.Set<UUID> blocked;

    public static boolean independent(ServerLevel level,Entity e,BooleanSupplier original) {
        return ReturningCast.independent(level,e,original);
    }

    void finishBlocked(ServerLevel level) {
        if (blocked==null) return;
        if (hold.equals(UseEmissions.Gesture.THROW.suffix)) {
            // A standalone packet writes its marker after our spawn hook returns.
            var server=level.getServer();
            server.tell(new net.minecraft.server.TickTask(server.getTickCount(),()->ReturningCast.clear(hand,blocked)));
        } else ReturningCast.clear(hand,blocked);
    }
    private java.util.List<Entity> launched;

    // A staff may call shoot a second time after addFreshEntity. Read the
    // finished trajectory before control returns to the caller.
    CompoundTag finishCast() {
        if (launched!=null) for (var shot:launched) {
            try {
                if (!shot.isRemoved() && owned(shot))
                    record(shot,BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()));
            } catch (RuntimeException | LinkageError ex) {
                AboveTheMemeMod.LOGGER.debug("Cannot record launched projectile {}",shot.getType(),ex);
            }
        }
        return groups;
    }

    HitSpawns(LivingEntity user,LivingEntity target,ItemStack item,boolean learn) {
        this(user,target,item,learn,Part.SPAWN,"");
    }

    HitSpawns(LivingEntity user,LivingEntity target,ItemStack item,boolean learn,Part part,String hold) {
        this(user,target,item,learn,part,hold,null);
    }

    HitSpawns(LivingEntity user,LivingEntity target,ItemStack item,boolean learn,Part part,String hold,Vec3 site) {
        this.site=site;
        this.hold=hold;
        this.hand=item;
        this.user=user;
        this.target=target;
        this.learn=learn;
        cast=part.activeUse() && !part.meal();
        launch=cast && (learn || FlightImpact.altered(item) || LandingGrants.active(MiningGrants.on(item))) ? new FlightImpact.Launch(item,part,learn,hold) : null;
        holes=part.missing(item) ? ConceptRules.data(item).getCompound(part.field) : null;
    }

    private boolean owned(Entity e) {
        if (e instanceof LightningBolt bolt) {
            if (bolt.getCause()!=null && bolt.getCause()!=user) return false;
            boolean tagged=false;
            for (String tag:e.getTags()) {
                if (!uuid(tag)) continue;
                if (!user.getStringUUID().equals(tag)) return false;
                tagged=true;
            }
            return tagged || bolt.getCause()==user
                    || !cast && (e.distanceToSqr(target)<1e-6 || e.distanceToSqr(user)<1e-6);
        }
        if (e instanceof EvokerFangs fangs) return fangs.getOwner()==user;
        if (e instanceof AreaEffectCloud cloud) return cloud.getOwner()==user && !VanillaAndForgeCloud.isReplay(cloud);
        if (e instanceof Projectile shot) return shot.getOwner()==user && !KnifeCombatMemory.isReplay(shot);
        return cast && !KnifeCombatMemory.isReplay(e) && ShotOwner.castBy(e,user) && ReturningCast.matches(e,user,hand);
    }

    private static boolean uuid(String tag) {
        if (tag.length()!=36) return false;
        try { UUID.fromString(tag); return true; }
        catch (IllegalArgumentException invalid) { return false; }
    }

    public boolean emit(ServerLevel level,Entity e,BooleanSupplier original) {
        if (inside || level!=user.level() || e.level()!=level) return original.getAsBoolean();
        inside=true;
        try {
            ResourceLocation id=null;
            try {
                if (owned(e)) id=BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
            } catch (RuntimeException | LinkageError ex) {
                AboveTheMemeMod.LOGGER.debug("Cannot identify hit entity {}",e.getType(),ex);
            }
            if (id!=null && ReleaseSamples.removed(holes,id.toString(),hold)) {
                if (cast && ReturningCast.supported(e.getClass())) {
                    if (blocked==null) blocked=new java.util.HashSet<>();
                    blocked.add(e.getUUID());
                }
                return false;
            }
            boolean added=original.getAsBoolean();
            if (added && id!=null && launch!=null && !e.isRemoved())
                launch.stamp(e,id,user);
            if (added && id!=null && learn && !e.isRemoved()) {
                if (cast) {
                    if (launched==null) launched=new java.util.ArrayList<>();
                    launched.add(e);
                } else try { record(e,id); }
                catch (RuntimeException | LinkageError ex) {
                    AboveTheMemeMod.LOGGER.debug("Cannot record hit entity {}",id,ex);
                }
            }
            return added;
        } finally {
            inside=false;
        }
    }

    private void record(Entity e,ResourceLocation id) {
        var row=new CompoundTag();
        if (e instanceof LightningBolt bolt) {
            if (cast) row.putBoolean("effect",true);
            row.putBoolean("visual",((HitBoltAccess)bolt).above$visualOnly());
            row.putFloat("damage",bolt.getDamage());
            row.putBoolean("cause",bolt.getCause()!=null);
            var tags=new ListTag();
            for (String tag:bolt.getTags()) {
                if (tag.equals(user.getStringUUID())) row.putBoolean("tagUser",true);
                else if (!uuid(tag)) tags.add(StringTag.valueOf(tag));
            }
            row.put("tags",tags);
        } else if (e instanceof EvokerFangs) {
            row.putInt("warmup",e.saveWithoutId(new CompoundTag()).getInt("Warmup"));
        } else if (e instanceof AreaEffectCloud cloud) {
            var recipe=VanillaAndForgeCloud.capture(cloud,id);
            if (recipe==null) return;
            row.put("cloud",recipe);
        } else if (e instanceof Projectile shot) {
            var settings=ShotSignature.read(user,shot,id).row();
            if (shot instanceof ThrownPotion potion && !ShotSignature.recordDose(potion,settings)) return;
            row.put("shot",settings);
        } else if (cast && ShotOwner.plain(e)) {
            if (ReturningCast.supported(e.getClass()) && !ReturningCast.capture(e,user,target,row)) return;
            row.putBoolean("plain",true);
            if (ShotOwner.effect(e)) row.putBoolean("effect",true);
            row.put("shot",ProjectileInheritance.capture(e));
        } else return;

        // Anchor to the new target or wielder. A muzzle at eye height stays
        // at eye height when a short creature inherits a tall creature's shot.
        var at=e.position();
        // Some following effects start at an uninitialized X/Z and snap to
        // the caster on tick one. Do not encode the old world's origin as a
        // huge launch offset or spawn the transferred effect outside tick range.
        if (row.getBoolean("effect") && at.x==0 && at.z==0 && e.getDeltaMovement().lengthSqr()==0)
            at=user.getEyePosition();
        boolean self=site==null ? at.distanceToSqr(user.position())<at.distanceToSqr(target.position())
                : Math.min(at.distanceToSqr(user.position()),at.distanceToSqr(user.getEyePosition()))<at.distanceToSqr(site);
        if (row.contains("returning")) self=true;
        var anchor=self ? user : target;
        boolean eye=(site==null || self) && at.distanceToSqr(anchor.getEyePosition())<at.distanceToSqr(anchor.position());
        var origin=eye ? anchor.getEyePosition() : site!=null && !self ? site : anchor.position();
        float turn=(float)Math.toRadians(user.getYRot());
        var offset=at.subtract(origin).yRot(turn);
        var motion=e.getDeltaMovement().yRot(turn);
        if (cast) row.putBoolean("cast",true);
        // Storms and ground waves turn with the new caster but should not
        // tip their whole formation into the floor when the caster looks down.
        boolean aim=cast && !row.getBoolean("effect");
        if (aim) {
            float pitch=(float)Math.toRadians(user.getXRot());
            motion=motion.xRot(pitch);
            offset=offset.xRot(pitch);
        }
        if (!Double.isFinite(offset.lengthSqr()) || !Double.isFinite(motion.lengthSqr())) return;
        row.putString("type",id.toString());
        row.putBoolean("self",self);
        row.putBoolean("eye",eye);
        row.putDouble("x",offset.x);
        row.putDouble("y",offset.y);
        row.putDouble("z",offset.z);
        row.putDouble("vx",motion.x);
        row.putDouble("vy",motion.y);
        row.putDouble("vz",motion.z);
        row.putFloat("yaw",e.getYRot()-user.getYRot());
        row.putFloat("pitch",e.getXRot()-(aim ? user.getXRot() : 0));
        if (groups==null) groups=new CompoundTag();
        var rows=groups.getList(id.toString(),Tag.TAG_COMPOUND);
        rows.add(row);
        groups.put(id.toString(),rows);
    }

    static String slot(ListTag rows) { return rows.isEmpty() ? "" : rows.getCompound(0).getString("type"); }

    static double launchSpeed(CompoundTag first) {
        if (first.contains("key")) return first.getDouble("launchSpeed");
        return new Vec3(first.getDouble("vx"),first.getDouble("vy"),first.getDouble("vz")).length();
    }

    static String title(String slot) {
        return "召唤 · "+name(slot);
    }

    static String name(String slot) {
        return switch (slot) {
            case "minecraft:lightning_bolt" -> "落雷";
            case "minecraft:evoker_fangs" -> "唤魔者尖牙";
            case "minecraft:area_effect_cloud" -> "区域效果云";
            default -> {
                var id=ResourceLocation.tryParse(slot);
                if (id==null) yield slot;
                var type=BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
                String text=type==null ? "" : type.getDescription().getString();
                yield text.isBlank() || text.startsWith("entity.") ? id.getPath() : text;
            }
        };
    }

    static String describe(ListTag rows) {
        var first=rows.getCompound(0);
        int count=first.contains("key") ? first.getInt("count") : rows.size();
        return "生成 "+count+" 个 "+slot(rows)+"，位置跟随新使用者或目标。实体自身的表现与效果随之转移。";
    }

    static boolean valid(ListTag rows) {
        String id=slot(rows);
        if (id.isEmpty() || ResourceLocation.tryParse(id)==null) return false;
        var first=rows.getCompound(0);
        if (first.contains("key")) return rows.size()==1 && first.getInt("count")>0
                && ProjectileInheritance.validId(first.getString("key"));
        for (int i=0;i<rows.size();i++) if (!id.equals(rows.getCompound(i).getString("type"))) return false;
        return true;
    }

    // One immutable formation per sheet, using the same save as observed volleys.
    static ListTag freeze(ServerLevel level,ListTag rows) {
        String id=slot(rows);
        var pattern=new CompoundTag();
        pattern.put("rows",rows);
        var settings=new ListTag();
        settings.add(pattern);
        var sample=new CompoundTag();
        sample.put("settings",settings);
        String key=ProjectileInheritance.retain(level,"hit_spawn/"+id,sample);
        var ref=new CompoundTag();
        ref.putString("key",key);
        ref.putString("type",id);
        ref.putInt("count",rows.size());
        var first=rows.getCompound(0);
        if (first.getBoolean("cast")) ref.putDouble("launchSpeed",launchSpeed(first));
        var result=new ListTag();
        result.add(ref);
        return result;
    }

    static ListTag stored(ServerLevel level,ListTag ref) {
        String id=slot(ref);
        var first=ref.getCompound(0);
        var record=ProjectileInheritance.resolve(level,"hit_spawn/"+id,first.getString("key"),1);
        if (record==null || record.isEmpty()) return null;
        var rows=record.getCompound(0).getList("rows",Tag.TAG_COMPOUND);
        return rows.size()==first.getInt("count") && id.equals(slot(rows)) ? rows : null;
    }

    static boolean apply(ListTag ref,LivingEntity user,LivingEntity target,Vec3 site) {
        return apply(ref,user,target,site,null,false);
    }

    static boolean apply(ListTag ref,LivingEntity user,LivingEntity target,Vec3 site,CompoundTag grants,boolean directed) {
        var level=(ServerLevel)user.level();
        var rows=stored(level,ref);
        if (rows==null) return false;
        String id=slot(ref);
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.tryParse(id)).orElse(null);
        if (type==null) return false;
        boolean added=false;
        for (int i=0;i<rows.size();i++) {
            try {
                var e=type.create(level);
                if (e==null || e.getType()!=type) break;
                if (prepare(e,rows.getCompound(i),user,target,site,directed)) {
                    FlightLinks.replay(level,e,ref);
                    if (grants!=null) {
                        LandingGrants.stamp(e,grants);
                        LandingGrants.stamp(e,MiningGrants.body(user));
                    }
                    if (level.addFreshEntity(e)) {
                        added=true;
                        continue;
                    }
                }
                e.discard();
            } catch (RuntimeException | LinkageError ex) {
                AboveTheMemeMod.LOGGER.debug("Cannot recreate hit entity {}",id,ex);
                break;
            }
        }
        return added;
    }

    private static boolean prepare(Entity e,CompoundTag row,LivingEntity user,LivingEntity target,Vec3 site,boolean directed) {
        float turn=(float)Math.toRadians(-user.getYRot());
        var anchor=!directed && row.getBoolean("self") ? user : target;
        var origin=!directed && site!=null && !row.getBoolean("self") ? site
                : row.getBoolean("eye") ? anchor.getEyePosition() : anchor.position();
        float pitch=row.getBoolean("cast") && !row.getBoolean("effect") ? user.getXRot() : 0;
        float vertical=(float)Math.toRadians(-pitch);
        var at=origin.add(new Vec3(row.getDouble("x"),row.getDouble("y"),row.getDouble("z")).xRot(vertical).yRot(turn));
        var speed=new Vec3(row.getDouble("vx"),row.getDouble("vy"),row.getDouble("vz")).xRot(vertical).yRot(turn);
        if (e instanceof LightningBolt bolt) {
            bolt.setVisualOnly(row.getBoolean("visual"));
            bolt.setDamage(row.getFloat("damage"));
            if (row.getBoolean("cause") && user instanceof ServerPlayer p) bolt.setCause(p);
            // Some donors tag the wielder specifically to spare them from
            // their own lightning. Eating the effect targets that very actor.
            if (user!=target && row.getBoolean("tagUser")) bolt.addTag(user.getStringUUID());
            for (var tag:row.getList("tags",Tag.TAG_STRING)) bolt.addTag(tag.getAsString());
        } else if (e instanceof EvokerFangs fangs) {
            var data=fangs.saveWithoutId(new CompoundTag());
            data.putInt("Warmup",row.getInt("warmup"));
            fangs.load(data);
            // Fangs never bite their owner. A self-targeted meal has no attacker.
            if (user!=target || row.getBoolean("cast")) fangs.setOwner(user);
        } else if (e instanceof AreaEffectCloud cloud) {
            cloud.setOwner(user);
            if (user==target && !row.getBoolean("cast")) cloud.getPersistentData().putUUID(MEAL,target.getUUID());
            if (!VanillaAndForgeCloud.configure(cloud,row.getCompound("cloud"))) return false;
        } else if (e instanceof Projectile shot) {
            var settings=row.getCompound("shot");
            if (shot instanceof ThrownPotion potion && !ShotSignature.applyDose(potion,settings)) return false;
            ProjectileInheritance.apply(shot,settings,speed.lengthSqr()<1e-12 ? user.getLookAngle() : speed.normalize());
            KnifeCombatMemory.markReplay(shot);
            shot.setOwner(user);
            if (shot instanceof AbstractArrow arrow) arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
            shot.hurtMarked=true;
        } else if (row.getBoolean("plain") && row.getBoolean("cast") && ShotOwner.plain(e)) {
            ProjectileInheritance.apply(e,row.getCompound("shot"),speed.normalize());
            if (!ShotOwner.bind(e,user)) return false;
            if (row.contains("returning")) {
                var aim=ReturningCast.restore(e,user,target,row.getCompound("returning"));
                if (aim==null) return false;
                at=aim.point();
                speed=aim.velocity();
            } else if (ReturningCast.supported(e.getClass())) return false;
            KnifeCombatMemory.markReplay(e);
            e.hurtMarked=true;
        } else return false;
        float yaw=user.getYRot()+row.getFloat("yaw");
        float tilt=pitch+row.getFloat("pitch");
        // Arrow rotations have the opposite sign to the shooter's look angles.
        // Align frame zero with the actual (possibly spread) trajectory.
        if (row.getBoolean("cast") && (e instanceof AbstractArrow || row.getBoolean("plain") && !row.getBoolean("effect")) && speed.lengthSqr()>1e-12) {
            yaw=(float)Math.toDegrees(Math.atan2(speed.x,speed.z));
            tilt=(float)Math.toDegrees(Math.atan2(speed.y,speed.horizontalDistance()));
        }
        e.moveTo(at.x,at.y,at.z,yaw,tilt);
        e.setDeltaMovement(speed);
        return true;
    }
}
