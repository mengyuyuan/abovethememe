package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import com.abovethememe.photo.Photos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static com.abovethememe.core.authorbrush.InkSentence.error;

/** A sentence is tied to the original bell, not a replacement at the same coordinates.
 * The deferred arrow is the saved entity, including its original UUID and custom data. */
public final class InkFuture {
    private InkFuture() {}
    private static final String SEAL="abovethememe:ink_seal", CHANGED="abovethememe:ink_course";
    private static final String ARROW="来箭敲钟", REPAIR="爆炸修墙", STREET="爆炸修街", SNEEZE="苦力怕打喷嚏";
    private static final List<String> RULES=List.of(ARROW,REPAIR,SNEEZE,STREET);
    private static final int RADIUS=16;
    static final String BLOOM="每天清晨开一朵花", END="让花期结束";
    private static long sunrise(ServerLevel sl) {
        return (Math.floorDiv(sl.getDayTime(),24000L)+1)*24000L;
    }
    private static boolean soil(ServerLevel sl, BlockPos pos) {
        return SceneWriting.editable(sl,pos) && SceneWriting.editable(sl,pos.below())
                && sl.getBlockState(pos).isAir()
                && net.minecraft.world.level.block.Blocks.POPPY.defaultBlockState().canSurvive(sl,pos);
    }
    static BlockPos garden(ServerLevel level,RealityLogEntry e) {
        var at=e.originPos();
        if (e.meta().contains("blossom")) return BlockPos.of(e.meta().getLong("blossom"));
        return BlockPos.betweenClosedStream(at.offset(-3,-2,-3),at.offset(3,2,3))
                .filter(p->soil(level,p)).map(BlockPos::immutable)
                .min(Comparator.comparingDouble((BlockPos p)->at.distSqr(p)).thenComparingLong(BlockPos::asLong))
                .orElseThrow(()->error("倒下的地方附近还没有能开花的空地"));
    }
    static String memorial(ServerLevel level,RealityLogEntry e,boolean end) {
        var m=e.meta();
        if (end) {
            if (!m.contains("blossom")) throw error("这一页没有留下朝花");
            m.remove("blossom");
            m.remove("nextFlower");
            return "不再续写明天，今天开的花仍在";
        }
        if (m.contains("blossom")) throw error("这一页已经写下了花期");
        var spot=garden(level,e);
        m.putLong("blossom",spot.asLong());
        m.putLong("nextFlower",sunrise(level));
        return "从明天起，清晨会在这里开一朵花";
    }
    /** A page only wakes on a dawn or a later visit. Skipping a week does not create a
     * week's worth of loot. The flower is a real block and never replaces a later build. */
    static void bloom(MinecraftServer server,RealityLogEntry e) {
        var m=e.meta();
        if (!m.contains("blossom")) return;
        if (e.redacted() || m.getBoolean("redeemed")) {
            m.remove("blossom");
            m.remove("nextFlower");
            InkArchive.changed(e);
            return;
        }
        var sl=RealityLogRewriter.resolveDim(server,e.dimensionId());
        if (sl==null || !sl.dimension().location().toString().equals(e.dimensionId())
                || sl.getDayTime()<m.getLong("nextFlower")) return;
        var pos=BlockPos.of(m.getLong("blossom"));
        if (!sl.hasChunkAt(pos) || sl.dimension()==Photos.STUDIO && !m.getString("inkPrint").equals(Photos.pageAt(pos))) return;
        m.putLong("nextFlower",sunrise(sl));
        if (soil(sl,pos) && sl.setBlock(pos,net.minecraft.world.level.block.Blocks.POPPY.defaultBlockState(),3))
            AuthorInk.show(sl,null,AuthorInk.Path.RISE,List.of(pos));
        InkArchive.changed(e);
    }

    static boolean law(String text) {
        String key=text.split("=",2)[0];
        return key.equals("撤回钟律") || RULES.stream().anyMatch(r->key.equals("下次"+r) || key.equals("以后"+r));
    }
    static String preview(ServerPlayer writer,String line,List<BlockPos> points) {
        var bell=InkBells.target(writer,line.contains("=")?line.substring(line.indexOf('=')+1):"");
        points.add(bell);
        String summary="钟周围 "+RADIUS+" 格 · "+(line.startsWith("下次")?"触发一次":"直到撤回或拆钟");
        if (line.contains(STREET)) summary+=" · 目前可补 "+BlastHistory.street(writer.serverLevel(),bell,RADIUS,false,points)+" 格";
        return summary;
    }
    static List<String> words(ServerLevel level,BlockPos p) {
        if (!level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.BELL)) return List.of();
        var out=new ArrayList<String>();
        if (InkArchive.server()!=null) {
            var list=InkArchive.plans();
            for (int i=0;i<list.size();i++) {
                var t=list.getCompound(i);
                if (isHere(level,p,t)) out.add("撤回钟律="+t.getString("rule"));
            }
        }
        for (var r:RULES) { out.add("下次"+r); out.add("以后"+r); }
        return out;
    }
    static String set(ServerPlayer author,BlockPos pos,String line) {
        var sl=author.serverLevel();
        if (pos!=null && !line.startsWith("撤回钟律=") && line.contains("=")) throw error("直接在钟上写下要留下的那一句");
        var bell=InkBells.target(author,pos==null?line.contains("=")?line.substring(line.indexOf('=')+1):"":InkBells.format(pos));
        if (!(sl.getBlockEntity(bell) instanceof BellBlockEntity be)) throw error("原来的钟在哪里");
        String name=line.split("=",2)[0];
        boolean remove="撤回钟律".equals(name);
        String rule=remove?line.contains("=")?line.substring(line.indexOf('=')+1):"":name.substring(2);
        if (!RULES.contains(rule)) throw error("这句钟律还未写成");
        var plans=InkArchive.plans();
        boolean found=false;
        for (int i=plans.size()-1;i>=0;i--) {
            var t=plans.getCompound(i);
            if (isHere(sl,bell,t) && rule.equals(t.getString("rule"))) { plans.remove(i); found=true; }
        }
        if (remove) {
            if (!found) throw error("这口钟上已经没有这一句");
            InkArchive.mark();
            return "已收回「"+rule+"」";
        }
        var data=be.getPersistentData();
        if (!data.hasUUID(SEAL)) { data.putUUID(SEAL,UUID.randomUUID()); be.setChanged(); }
        var t=new CompoundTag();
        t.putUUID("seal",data.getUUID(SEAL));
        t.putUUID("author",author.getUUID());
        t.putString("dim",sl.dimension().location().toString());
        if (sl.dimension()==Photos.STUDIO) t.putString("inkPrint",Photos.pageOf(author));
        t.putString("rule",rule);
        t.putLong("at",bell.asLong());
        t.putBoolean("once",line.startsWith("下次"));
        plans.add(t);
        InkArchive.mark();
        return "以这口钟为心，十六格内，"+name;
    }
    private static boolean isHere(ServerLevel sl,BlockPos p,CompoundTag t) {
        if (!t.contains("at") || t.getLong("at")!=p.asLong() || !sl.dimension().location().toString().equals(t.getString("dim"))
                || !sl.hasChunkAt(p) || !(sl.getBlockEntity(p) instanceof BellBlockEntity be)) return false;
        if (sl.dimension()==Photos.STUDIO && !t.getString("inkPrint").equals(Photos.pageAt(p))) return false;
        var data=be.getPersistentData();
        return data.hasUUID(SEAL) && t.hasUUID("seal") && t.getUUID("seal").equals(data.getUUID(SEAL));
    }

    private static CompoundTag find(ServerLevel sl,BlockPos at,String kind) {
        if (InkArchive.server()!=sl.getServer()) return null;
        var list=InkArchive.plans();
        CompoundTag closest=null;
        double distance=RADIUS*RADIUS;
        for (int i=0;i<list.size();i++) {
            var t=list.getCompound(i);
            if (!kind.equals(t.getString("rule"))) continue;
            var bell=BlockPos.of(t.getLong("at"));
            double d=bell.distSqr(at);
            if (d<=distance && isHere(sl,bell,t) && InkBells.valid(sl,bell)) {
                closest=t;
                distance=d;
            }
        }
        return closest;
    }
    private static void consume(CompoundTag t) {
        if (t.getBoolean("once")) { InkArchive.plans().remove(t); InkArchive.mark(); }
    }

    public static void inFlight(ServerLevel sl,Projectile p) {
        if (!(p instanceof AbstractArrow) || InkArchive.server()!=sl.getServer() || InkArchive.plans().isEmpty()
                || !LiveScene.pausable(p) || SuspendedInk.held(p) || p.getPersistentData().contains(CHANGED)) return;
        var t=find(sl,p.blockPosition(),ARROW);
        if (t==null) return;
        var bell=BlockPos.of(t.getLong("at"));
        if (p.position().distanceToSqr(InkBells.aimPoint(bell))<.0001) return;
        LiveScene.redirect(p,InkBells.aimPoint(bell));
        InkBells.aim(p,bell);
        p.getPersistentData().putBoolean(CHANGED,true);
        consume(t);
    }

    public static boolean sneeze(Creeper c) {
        if (!(c.level() instanceof ServerLevel sl) || SuspendedInk.held(c)) return false;
        var t=find(sl,c.blockPosition(),SNEEZE);
        if (t==null) return false;
        ((SuspendedInk.Fuse)c).above$extinguish();
        LiveScene.sneeze(sl,c);
        consume(t);
        return true;
    }

    /** A single wall and a whole street are two separate promises. Never broaden one
     * into the other, and never infer deaths or injuries from the repair radius. */
    static void mend(ServerLevel sl,RealityLogEntry event) {
        var t=find(sl,event.originPos(),REPAIR);
        BlockPos rung=null;
        if (t!=null) {
            var bell=BlockPos.of(t.getLong("at"));
            int fixed=BlastHistory.repair(sl,null,event,0,null);
            if (fixed>0) {
                event.setText("钟声中，这一次炸开的 "+fixed+" 处缺口重新合拢。");
                event.meta().putBoolean("mended",BlastHistory.remaining(event)==0);
                InkBells.ring(null,sl,bell);
                rung=bell;
                consume(t);
            }
        }
        var street=find(sl,event.originPos(),STREET);
        if (street!=null) {
            var bell=BlockPos.of(street.getLong("at"));
            int fixed=BlastHistory.street(sl,bell,RADIUS,true,List.of());
            if (fixed>0) {
                event.setText("钟声中，这条街的 "+fixed+" 处新旧缺口一同合拢。");
                event.meta().putInt("street",fixed);
                if (!bell.equals(rung)) InkBells.ring(null,sl,bell);
                consume(street);
            }
        }
    }

    static String mail(ServerPlayer author,Projectile p,String name) {
        if (!(p instanceof AbstractArrow) || p.isPassenger() || p.isVehicle()) throw error("要送的原箭没有留下");
        var sl=author.serverLevel();
        Entity target="我".equals(name)?author:sl.getEntity(LiveScene.uuid(name));
        if (!(target instanceof ServerPlayer to) || !to.isAlive() || author.distanceToSqr(to)>32*32)
            throw error("把笔尖引向一位收件人");
        var arrow=new CompoundTag();
        p.saveWithoutId(arrow);
        var row=new CompoundTag();
        row.putString("rule","日出");
        row.putUUID("to",to.getUUID());
        row.putUUID("arrow",p.getUUID());
        row.put("data",arrow);
        row.putString("type",BuiltInRegistries.ENTITY_TYPE.getKey(p.getType()).toString());
        row.putLong("dawn",sunrise(sl));
        row.putString("dim",sl.dimension().location().toString());
        if (sl.dimension()==Photos.STUDIO) row.putString("inkPrint",Photos.pageOf(author));
        InkArchive.plans().add(row);
        InkArchive.mark();
        p.discard();
        return "日出时把这一箭送到"+to.getName().getString()+"脚边";
    }
    private static Vec3 doorstep(ServerLevel sl,ServerPlayer player) {
        // An arrow dropped at the center of a player can be collected before the next
        // frame. Prefer the open ground in front of the recipient, then their sides.
        double yaw=Math.toRadians(player.getYRot());
        for (int turn:new int[]{0,1,-1,2,-2,3,-3,4}) {
            double angle=yaw+turn*Math.PI/4;
            Vec3 point=player.position().add(-1.86*Math.sin(angle),.12,1.86*Math.cos(angle));
            BlockPos block=BlockPos.containing(point);
            if (!SceneWriting.editable(sl,block) || !SceneWriting.editable(sl,block.below())
                    || !sl.getBlockState(block).isAir()
                    || sl.getBlockState(block.below()).getCollisionShape(sl,block.below()).isEmpty()) continue;
            var box=new net.minecraft.world.phys.AABB(point,point).inflate(.32,.11,.32);
            if (sl.noCollision(box) && sl.getEntities(player,box,Entity::isAlive).isEmpty()) return point;
        }
        return player.position().add(0,.12,0);
    }
    static void tick(MinecraftServer server,ListTag list) {
        if (list.isEmpty() || server.overworld().getGameTime()%10!=0) return;
        for (int i=list.size()-1;i>=0;i--) {
            var t=list.getCompound(i);
            var sl=RealityLogRewriter.resolveDim(server,t.getString("dim"));
            if (!t.getString("dim").equals(sl.dimension().location().toString())) continue;
            if (t.contains("at")) {
                var p=BlockPos.of(t.getLong("at"));
                if (sl.hasChunkAt(p) && !isHere(sl,p,t)) { list.remove(i); InkArchive.mark(); }
                continue;
            }
            if (!"日出".equals(t.getString("rule")) || !t.hasUUID("to") || !t.hasUUID("arrow")) continue;
            if (!t.getBoolean("due")) {
                if (sl.getDayTime()<t.getLong("dawn")) continue;
                t.putBoolean("due",true);
                InkArchive.mark();
            }
            var to=server.getPlayerList().getPlayer(t.getUUID("to"));
            if (to==null || !to.isAlive() || to.isSpectator() || to.level()!=sl) continue;
            if (sl.dimension()==Photos.STUDIO && !Photos.pageOf(to).equals(t.getString("inkPrint"))) continue;
            if (sl.getEntity(t.getUUID("arrow"))!=null) { list.remove(i); InkArchive.mark(); continue; }
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(net.minecraft.resources.ResourceLocation.tryParse(t.getString("type")));
            if (type.isEmpty()) continue;
            Vec3 feet=doorstep(sl,to);
            var entity=QuillPort.create(type.get(),sl,feet,0,90);
            if (!(entity instanceof AbstractArrow arrow)) continue;
            var nbt=t.getCompound("data").copy();
            arrow.load(nbt);
            arrow.setUUID(t.getUUID("arrow"));
            arrow.moveTo(feet.x,feet.y,feet.z,0,90);
            arrow.getPersistentData().putBoolean(CHANGED,true);
            InkBells.cancel(arrow);
            arrow.setDeltaMovement(0,-.08,0);
            arrow.setBaseDamage(0);
            arrow.clearFire();
            if (sl.addFreshEntity(arrow)) { list.remove(i); InkArchive.mark(); }
        }
    }
}
