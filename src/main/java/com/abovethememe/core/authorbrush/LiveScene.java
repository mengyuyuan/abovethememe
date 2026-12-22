package com.abovethememe.core.authorbrush;

import com.abovethememe.network.AuthorFeatureActionPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static com.abovethememe.core.authorbrush.InkSentence.*;

/** The live page follows the original carrier through its last collision. Holding or
 * aiming it never creates a substitute missile. A hit is handed to the same historical page. */
public final class LiveScene {
    public static final String NOW="此刻", HOLD="悬笔", RESUME="放笔", PULSE="续悬";
    private static final String VERSION="abovethememe:ink_version";
    private static final Map<Projectile,Flight> FLIGHTS=new WeakHashMap<>();
    private static final Map<UUID,End> ENDED=new LinkedHashMap<>();
    private static final Map<UUID,Impact> IMPACTS=new LinkedHashMap<>();
    private static final Map<LivingEntity,Long> SOFT=new WeakHashMap<>();
    private static final Map<Wolf,ItemEntity> BONES=new WeakHashMap<>();
    private static final Map<ServerPlayer,String> HUNTS=new WeakHashMap<>();
    public static final String CHASING="ink.chase";
    // Vanilla clients do not generally know the server AI's target. Send only visible
    // pairs to the observer with a brush and keep the world simulation server-side.
    static void tellChases(ServerPlayer observer,boolean enabled) {
        String old=HUNTS.get(observer);
        if (old==null && !enabled) return;
        var lines=new StringBuilder();
        if (enabled) {
            var box=observer.getBoundingBox().inflate(SceneWriting.REACH);
            for (var mob:observer.serverLevel().getEntitiesOfClass(Mob.class,box,m->m.isAlive() && m.getTarget()!=null)) {
                var hunted=mob.getTarget();
                if (hunted==null || !hunted.isAlive() || hunted.isInvisibleTo(observer) || mob.isInvisibleTo(observer)
                        || !observer.hasLineOfSight(mob) || hunted!=observer && !observer.hasLineOfSight(hunted)) continue;
                lines.append(mob.getId()).append(' ').append(hunted.getId()).append('\n');
                if (lines.length()>768) break;
            }
        }
        String value=lines.toString();
        if (value.isEmpty()) HUNTS.remove(observer); else HUNTS.put(observer,value);
        if (!(value.isEmpty() && old==null) && !value.equals(old))
            com.abovethememe.network.ModNetwork.sendToPlayer(observer,new InkReply(0,true,CHASING,value));
    }
    private record End(String action,long until) {}
    private record Impact(Projectile shot,BlockPos pos,boolean block,UUID struck) {}
    private record Flight(BlockPos launch,UUID archer,String who) {}

    private LiveScene() {}
    static void launch(Projectile p) {
        var actor=p.getOwner();
        FLIGHTS.put(p,new Flight(p.blockPosition(),actor==null?null:actor.getUUID(),BrushTraces.name(actor)));
    }
    static void describe(Projectile p,CompoundTag meta) {
        var f=FLIGHTS.get(p);
        meta.putBoolean("projectile",true);
        meta.putString("missile",BrushTraces.name(p));
        if (f==null) return;
        meta.putLong("launch",f.launch.asLong());
        if (f.archer!=null) meta.putUUID("archer",f.archer);
        meta.putString("archerName",f.who);
    }
    static void remember(Entity e,String action) {
        ENDED.put(e.getUUID(),new End(action,e.level().getGameTime()+100));
    }
    static void collision(ServerLevel sl,Projectile shot,HitResult hit) {
        if (hit==null || hit.getType()==HitResult.Type.MISS) return;
        var owner=shot.getOwner();
        if (!(owner instanceof ServerPlayer) && sl.players().stream().noneMatch(p->BrushTraces.held(p) && p.distanceToSqr(shot)<48*48)) return;
        var pos=hit instanceof BlockHitResult block?block.getBlockPos():BlockPos.containing(hit.getLocation());
        IMPACTS.put(shot.getUUID(),new Impact(shot,pos,hit instanceof BlockHitResult,
                hit instanceof EntityHitResult h?h.getEntity().getUUID():null));
    }
    private static void landed(Impact hit) {
        var p=hit.shot;
        if (!(p.level() instanceof ServerLevel sl)) return;
        var action=p.getUUID().toString();
        String dim=sl.dimension().location().toString();
        if (InkArchive.action(dim,action).stream().anyMatch(e->e.meta().getLong("storyTick")==sl.getServer().overworld().getGameTime()
                && (hit.struck==null || e.entityUuids().contains(hit.struck)))) return;
        var meta=new CompoundTag();
        describe(p,meta);
        meta.putString("inkAction",action);
        meta.putUUID("carrier",p.getUUID());
        meta.putBoolean("landing",true);
        String key="abovethememe:ink_strike";
        boolean rang=p.getPersistentData().contains(key) && p.getPersistentData().getLong(key)==sl.getGameTime();
        if (rang) meta.putBoolean("rang",true);
        BrushTraces.describe(meta,p.getOwner(),p,rang?"ink_bell":hit.block?"landed":"deflected");
        RealityLogLedger.appendEntry(RealityLogEntry.Category.TARGET,hit.block?"飞行物撞上了方块":"飞行物没能伤到目标",
                false,dim,hit.pos,List.of(p.getUUID()),meta);
    }

    static void tick(MinecraftServer server) {
        SuspendedInk.tick(server);
        if (!IMPACTS.isEmpty()) {
            var hits=new ArrayList<>(IMPACTS.values());
            IMPACTS.clear();
            hits.forEach(LiveScene::landed);
        }
        long now=server.overworld().getGameTime();
        if (now%20==0) ENDED.values().removeIf(s->s.until<now);
        SOFT.entrySet().removeIf(i->{
            var body=i.getKey();
            if (!body.isAlive() || body.isRemoved() || body.onGround() || body.isInWater() || i.getValue()<now) return true;
            body.fallDistance=0;
            var v=body.getDeltaMovement();
            if (v.y<-.26) {
                body.setDeltaMovement(v.x,-.26,v.z);
                body.hurtMarked=true;
            }
            return false;
        });
        BONES.entrySet().removeIf(i->{
            var wolf=i.getKey();
            var drop=i.getValue();
            if (!wolf.isAlive() || !drop.isAlive() || !drop.getItem().is(Items.BONE) || wolf.level()!=drop.level()
                    || wolf.distanceToSqr(drop)>32*32 || !wolf.getMainHandItem().isEmpty()) return true;
            if (wolf.distanceToSqr(drop)<2.5) {
                var bone=drop.getItem().copy();
                wolf.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,bone.split(1));
                if (bone.isEmpty()) drop.discard(); else drop.setItem(bone);
                wolf.getNavigation().stop();
                return true;
            }
            if (now%5==0) { wolf.setTarget(null); wolf.getNavigation().moveTo(drop,1.35); }
            return false;
        });
    }
    static void clear() {
        FLIGHTS.clear(); ENDED.clear(); IMPACTS.clear(); SOFT.clear(); BONES.clear(); HUNTS.clear(); SuspendedInk.clear();
    }
    public static boolean pausable(Entity e) {
        if (!e.isAlive() || e.isRemoved()) return false;
        if (SuspendedInk.held(e)) return true;
        if (e instanceof Creeper c) return c.getSwellDir()>0 || c.isIgnited();
        if (e instanceof PrimedTnt t) return t.getFuse()>0;
        return e instanceof Projectile && !(e instanceof SuspendedInk.Arrow a && a.above$embedded())
                && e.getDeltaMovement().lengthSqr()>.0001;
    }
    public static boolean happening(Entity e) {
        return pausable(e) || e instanceof LivingEntity && !e.onGround() && e.getDeltaMovement().y<-.37 && !e.isInWater()
                || e instanceof Mob m && m.getTarget()!=null && m.getTarget().isAlive();
    }
    public static String sentence(Entity e) {
        String name=e.getName().getString();
        if (e instanceof PrimedTnt t) return (t.getOwner()==null?"这枚":t.getOwner().getName().getString()+"的")+" TNT 即将炸开，引信还剩 "+t.getFuse()+" 刻……";
        if (e instanceof Creeper && pausable(e)) return name+"鼓起了身体，就要炸开……";
        if (e instanceof Projectile p) {
            var owner=p.getOwner();
            return (owner==null?"":owner.getName().getString()+"射出的")+name+"正向前飞去……";
        }
        if (e instanceof Mob m && m.getTarget()!=null) return name+"正追着"+m.getTarget().getName().getString()+"……";
        return name+"从高处坠下，正要落地……";
    }
    static UUID uuid(String text) {
        try { return UUID.fromString(text); } catch (IllegalArgumentException ex) { throw error("原来的动作已经离开"); }
    }
    static RealityLogEntry result(ServerPlayer writer,String address) {
        var id=uuid(address);
        var ended=ENDED.get(id);
        var list=InkArchive.action(writer.serverLevel().dimension().location().toString(),ended==null?address:ended.action);
        RealityLogEntry found=null;
        for (var e:list) {
            if (e.redacted() || !InkArchive.visible(writer,e) || InkArchive.point(e,writer.blockPosition()).distSqr(writer.blockPosition())>48*48) continue;
            if (e.category()==RealityLogEntry.Category.EXPLOSION) return e;
            if (found==null || e.category()==RealityLogEntry.Category.DEATH || !e.meta().getBoolean("landing")) found=e;
        }
        return found;
    }
    static String version(Entity obj) {
        String identity=obj instanceof Mob mob && mob.getTarget()!=null?"/"+mob.getTarget().getUUID()
                :obj instanceof Projectile p && p.getOwner()!=null?"/"+p.getOwner().getUUID():"";
        return obj.getUUID()+"/"+obj.getPersistentData().getInt(VERSION)+identity;
    }
    static List<String> options(Entity obj) {
        var list=new ArrayList<String>();
        if (obj instanceof Projectile p) {
            list.add("转向钟");
            if (p.getOwner()!=null && p.getOwner().isAlive()) list.add("折返");
            list.add("擦过");
            list.add("转向我");
            list.add("换成鸡蛋");
            list.add("化成花");
            if (!(p instanceof net.minecraft.world.entity.projectile.FishingHook)) {
                list.add("归属=我");list.add("归属=无");
            }
            if (obj instanceof AbstractArrow) list.add("明早送给我");
        } else if (obj instanceof PrimedTnt) {
            list.add("熄灭");
            list.add("绽成焰火");
            list.add("引信=100");
        } else if (obj instanceof Creeper && pausable(obj)) {
            list.add("打了个喷嚏");
            list.add("熄灭");
        }
        if (obj instanceof LivingEntity && !obj.onGround() && obj.getDeltaMovement().y<-.37) list.add("轻轻落下");
        if (obj instanceof Mob mob && mob.getTarget()!=null) {
            if (mob instanceof Wolf) list.add("扑向骨头");
            list.add("追逐=无");
            list.add("追逐=我");
        }
        return list;
    }

    static InkReply handle(ServerPlayer author,AuthorFeatureActionPacket r) {
        var id=uuid(r.strB());
        var sl=author.serverLevel();
        String mode=r.strA(),line=meaning(NOW,r.strE(),"");
        if (RESUME.equals(mode)) {
            SuspendedInk.release(author,id);
            return new InkReply(r.intParam(),true,"已经续行","");
        }
        Entity obj=sl.getEntity(id);
        if (obj==null || !happening(obj)) {
            var old=result(author,r.strB());
            if (old==null) throw error("这一刻已经过去，原处没有可核对的结果");
            if (!line.isEmpty()) throw error("原动作已经结束，先看这一次的落点再落笔");
            return StoryPage.inspect(author,r.intParam(),old);
        }
        if (obj.distanceToSqr(author)>SceneWriting.REACH*SceneWriting.REACH) throw error("这件事离你太远了");
        if (HOLD.equals(mode) || PULSE.equals(mode)) {
            if (!r.strC().isBlank() && !r.strC().equals(version(obj))) throw error("这一句已被改过，重新看一眼");
            if (PULSE.equals(mode) && !SuspendedInk.mine(author,obj)) throw error("原来的一笔已经放开");
            SuspendedInk.start(author,obj);
            return new InkReply(r.intParam(),true,"已悬笔","");
        }
        if (line.isEmpty()) return StoryPage.live(author,r.intParam(),obj);
        SuspendedInk.check(author,obj);
        if (!r.strC().equals(version(obj))) throw error("这一句已被改过，重新看一眼");
        String result=write(author,obj,line);
        obj.getPersistentData().putInt(VERSION,obj.getPersistentData().getInt(VERSION)+1);
        SuspendedInk.release(author,id);
        RealityLogRewriter.consumeTension(author,3);
        AuthorInk.mark(author,AuthorInk.Kind.SUBJECT,obj.getId(),1,obj.blockPosition());
        AuthorInk.show(author.serverLevel(),author,AuthorInk.Path.TURN,List.of(obj.blockPosition()));
        return new InkReply(r.intParam(),true,result,"");
    }

    static String write(ServerPlayer author,Entity obj,String line) {
        var sl=author.serverLevel();
        if (obj instanceof Projectile p) {
            if (line.startsWith("归属=")) {
                if (p instanceof net.minecraft.world.entity.projectile.FishingHook) throw error("这一钩还连着原钓竿");
                var who=line.substring(3);
                Entity next="我".equals(who)?author:"无".equals(who)?null:sl.getEntity(uuid(who));
                if (next==null && !"无".equals(who) || next!=null && (!(next instanceof LivingEntity)
                        || !next.isAlive() || author.distanceToSqr(next)>32*32)) throw error("原来的指向已经离开");
                p.setOwner(next);
                if (p.getOwner()!=next) throw error("这个飞行物保留了原来的归属");
                return next==null?"这一箭不再有主人":"由"+next.getName().getString()+"接过这一箭";
            }
            if (line.startsWith("明早送给")) return InkFuture.mail(author,p,line.substring(4));
            if (line.equals("转向钟") || line.equals("敲响钟") || line.startsWith("敲钟=")) {
                var pos=InkBells.target(author,line.startsWith("敲钟=")?line.substring(3):"");
                redirect(p,InkBells.aimPoint(pos));
                InkBells.aim(p,pos);
                return "原来的轨迹折向了钟";
            }
            if (line.equals("折返") || line.equals("转向我") || line.startsWith("转向=")) {
                var dest=line.equals("折返")?p.getOwner():line.equals("转向我")?author:sl.getEntity(uuid(line.substring(3)));
                if (dest==null || !dest.isAlive() || dest==obj || dest.level()!=sl || author.distanceToSqr(dest)>32*32)
                    throw error("原来的目标已经离开");
                redirect(p,dest.getBoundingBox().getCenter());
                return "飞向"+dest.getName().getString();
            }
            if (line.startsWith("落点=")) {
                var at=InkBells.parse(line.substring(3));
                if (author.blockPosition().distSqr(at)>32*32 || !SceneWriting.editable(sl,at)) throw error("请靠近落点");
                redirect(p,Vec3.atCenterOf(at));
                return "飞向新的落点";
            }
            if (line.equals("擦过")) {
                var v=p.getDeltaMovement();
                var dir=v.cross(new Vec3(0,1,0)).normalize();
                if (dir.lengthSqr()<.1) dir=new Vec3(1,0,0);
                redirect(p,p.position().add(dir.scale(6)).add(0,2,0));
                return "擦身飞过";
            }
            if (line.equals("换成鸡蛋")) {
                var egg=(ThrownEgg)QuillPort.create(net.minecraft.world.entity.EntityType.EGG,sl,p.position(),p.getYRot(),p.getXRot());
                if (egg==null) throw error("这一枚鸡蛋无法落地");
                egg.setOwner(p.getOwner());
                egg.setDeltaMovement(p.getDeltaMovement());
                if (!sl.addFreshEntity(egg)) throw error("没有接住这一枚鸡蛋");
                p.discard();
                return "鸡蛋接过了原来的轨迹";
            }
            if (line.equals("化成花")) {
                drop(sl,p,new ItemStack(Items.POPPY));
                return "飞过来的是一枝花";
            }
        }
        if (obj instanceof PrimedTnt t) {
            if (line.equals("熄灭")) {
                drop(sl,t,new ItemStack(Items.TNT));
                return "引信熄灭了";
            }
            if (line.equals("绽成焰火")) {
                sl.sendParticles(ParticleTypes.FIREWORK,t.getX(),t.getY()+.3,t.getZ(),88,.12,.12,.12,.32);
                sl.playSound(null,t.blockPosition(),SoundEvents.FIREWORK_ROCKET_BLAST,SoundSource.BLOCKS,1,.95f);
                t.discard();
                return "火星开成了花";
            }
            if (line.startsWith("引信=")) {
                t.setFuse(integer(line.substring(3),1,32767));
                return "引信改作 "+t.getFuse()+" 刻";
            }
        }
        if (obj instanceof Creeper c && pausable(c) && (line.equals("熄灭") || line.equals("打了个喷嚏"))) {
            ((SuspendedInk.Fuse)c).above$extinguish();
            if (line.equals("打了个喷嚏")) sneeze(sl,c);
            return "引火的念头散了";
        }
        if (obj instanceof LivingEntity living && line.equals("轻轻落下") && !obj.onGround() && obj.getDeltaMovement().y<0) {
            living.fallDistance=0;
            SOFT.put(living,sl.getServer().overworld().getGameTime()+1200);
            return "这一次轻轻落下";
        }
        if (obj instanceof Mob mob && mob.getTarget()!=null) {
            if (mob instanceof Wolf wolf && (line.equals("扑向骨头") || line.startsWith("扑向骨头="))) {
                var bones=sl.getEntitiesOfClass(ItemEntity.class,wolf.getBoundingBox().inflate(20),item->item.getItem().is(Items.BONE));
                if (line.startsWith("扑向骨头=")) {
                    var chosen=uuid(line.substring(5));
                    bones.removeIf(n->!n.getUUID().equals(chosen) || !n.isAlive());
                }
                var item=bones.stream().min(Comparator.comparingDouble(wolf::distanceToSqr)).orElse(null);
                if (item==null || !wolf.getMainHandItem().isEmpty()) throw error("附近没有能叼走的骨头");
                wolf.setTarget(null);
                wolf.setLastHurtByMob(null);
                wolf.getNavigation().moveTo(item,1.35);
                BONES.put(wolf,item);
                return "狼改去追那根骨头";
            }
            if (line.startsWith("追逐=") || line.startsWith("转向=")) {
                var who=line.startsWith("转向=")?sl.getEntity(uuid(line.substring(3))):SceneBody.find(author,mob,line.substring(3));
                if (who!=null && (!(who instanceof LivingEntity) || who==mob || !who.isAlive() || author.distanceToSqr(who)>32*32))
                    throw error("它追不上这个对象");
                if (who==null && line.startsWith("转向=")) throw error("对象已经离开");
                mob.setTarget((LivingEntity)who);
                if (mob.getTarget()!=who) throw error("追逐者没有接下这个目标");
                if (who==null) { mob.setLastHurtByMob(null); mob.getNavigation().stop(); }
                else mob.getNavigation().moveTo(who,1.2);
                return "追逐的对象改变了";
            }
        }
        throw error("现在已经写不了这一句，请再看一眼");
    }

    static void sneeze(ServerLevel sl,Creeper c) {
        c.setTarget(null);
        c.getNavigation().stop();
        var recoil=c.getLookAngle().multiply(1,0,1).normalize().scale(-.62);
        c.setDeltaMovement(recoil.x,.18,recoil.z);
        c.hurtMarked=true;
        sl.sendParticles(ParticleTypes.CLOUD,c.getX(),c.getEyeY(),c.getZ(),18,.17,.11,.17,.12);
        sl.playSound(null,c.blockPosition(),SoundEvents.PANDA_SNEEZE,SoundSource.HOSTILE,.85f,1.25f);
        for (var item:sl.getEntitiesOfClass(ItemEntity.class,c.getBoundingBox().inflate(4))) {
            var v=item.position().subtract(c.position()).normalize().scale(.65);
            item.setDeltaMovement(v.x,.28,v.z);
            item.hurtMarked=true;
        }
    }
    private static void drop(ServerLevel level,Entity old,ItemStack stack) {
        var item=new ItemEntity(level,old.getX(),old.getY(),old.getZ(),stack);
        item.setDeltaMovement(old.getDeltaMovement());
        if (!level.addFreshEntity(item)) throw error("物品没有落下");
        old.discard();
    }
    static void redirect(Projectile shot,Vec3 destination) {
        Vec3 d=destination.subtract(shot.position());
        if (d.lengthSqr()<.0001) throw error("目标就在笔尖");
        double speed=shot.getDeltaMovement().length();
        if (speed<.001) throw error("这次飞行已经结束了");
        double gravity=shot.isNoGravity()?0:shot instanceof AbstractArrow?.05:.03;
        // Approximate ordinary drag and gravity at the old speed. The projectile still ticks,
        // so intervening entities, blocks, fluid, enchantments and mod guidance keep working.
        Vec3 aim=d;
        for (int i=0;i<4;i++) {
            double ticks=Math.min(50,aim.length()/speed);
            aim=d.add(0,gravity*ticks*Math.max(0,ticks-1)*.5,0);
        }
        InkBells.cancel(shot);
        shot.shoot(aim.x,aim.y,aim.z,(float)speed,0);
        shot.hurtMarked=true;
    }
}
