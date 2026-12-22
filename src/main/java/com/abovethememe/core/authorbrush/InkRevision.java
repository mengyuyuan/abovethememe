package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static com.abovethememe.core.authorbrush.InkSentence.*;
import static com.abovethememe.core.authorbrush.RealityLogEntry.Category.*;

/** Revisions operate on concrete effects. The action key is only used to join certified
 * consequences, never to select an unrelated event at the same position. */
final class InkRevision {
    private InkRevision() {}
    private static final String RESCUE="只救回遇难者", BOTH="修墙并救人", UNDO="取回这一笔", VILLAGE="村民都活了下来";
    private static final String AREA="同日附近村民都活了下来", GUARD="铁傀儡及时赶到";
    static final String KEEP="留底", RELEASE="松开留底";
    private static boolean eligible(RealityLogEntry e) {
        return !e.locked() && !e.redacted() && !e.meta().getBoolean("superseded") && !e.meta().getBoolean("redeemed");
    }
    private static boolean still(RealityLogEntry e) {
        return e.category()==DAMAGE && !e.meta().contains("lifeEnded") && !e.meta().contains("fatal");
    }
    private static final String WATER="井底多了一格水";
    private static boolean missedWater(ServerLevel level,RealityLogEntry e) {
        var p=e.originPos();
        return still(e) && remaining(e)>0 && "fall".equals(e.meta().getString("originalCause"))
                && !e.meta().contains("inkWater") && !e.meta().hasUUID("priorVictim")
                && SceneWriting.editable(level,p) && level.getBlockState(p).isAir()
                && SceneWriting.editable(level,p.below()) && !level.getBlockState(p.below()).getCollisionShape(level,p.below()).isEmpty();
    }
    private static boolean bell(String line) {
        return line.equals("敲响钟") || line.equals("擦过,敲响了钟") || line.startsWith("敲钟=");
    }
    private static boolean owner(ServerPlayer actor,RealityLogEntry e) {
        return actor!=null && e.meta().hasUUID("inkWriter") && actor.getUUID().equals(e.meta().getUUID("inkWriter"));
    }
    private static List<RealityLogEntry> victims(ServerLevel level,RealityLogEntry root,boolean village) {
        var list=village?InkArchive.atScene(level,root.originPos(),16,DEATH):InkArchive.related(root);
        return list.stream().filter(e->e.category()==DEATH && eligible(e) && !e.meta().getBoolean("isPlayer")
                && root.meta().getString("inkPrint").equals(e.meta().getString("inkPrint"))
                && e.meta().contains("body") && !e.meta().getCompound("body").isEmpty()
                && (!village || "minecraft:villager".equals(e.meta().getString("entityType"))
                && Math.floorDiv(e.meta().getLong("storyDay"),24000)==Math.floorDiv(root.meta().getLong("storyDay"),24000)))
                .toList();
    }
    private static List<RealityLogEntry> sameIncident(ServerLevel sl,RealityLogEntry e) {
        return victims(sl,e,false).stream().filter(v->"minecraft:villager".equals(v.meta().getString("entityType"))).toList();
    }
    private static boolean groupOfVillagers(String line) {
        return VILLAGE.equals(line) || AREA.equals(line) || GUARD.equals(line) || line.startsWith(GUARD+"=")
                || line.startsWith("合救村民=");
    }
    private static List<RealityLogEntry> people(ServerLevel sl,RealityLogEntry e,String line) {
        if (e.category()!=DEATH || !"minecraft:villager".equals(e.meta().getString("entityType")) || !eligible(e))
            throw error("请在村民倒下的那一行落笔");
        boolean local=line.equals(AREA) || line.startsWith("合救村民=");
        var group=local?victims(sl,e,true):sameIncident(sl,e);
        if (line.contains("=")) {
            int n=integer(line.substring(line.indexOf('=')+1),1,Integer.MAX_VALUE);
            if (group.size()!=n) throw error("这一页只能找到 "+group.size()+" 位可以救回的村民，请按实际人数落笔");
        }
        if (!group.contains(e)) throw error("这位村民的原身已经不在这里");
        return group;
    }
    private static boolean grouped(String line) {
        return groupOfVillagers(line) || RESCUE.equals(line) || BOTH.equals(line) || "它只打了个喷嚏".equals(line);
    }
    // Only a group edit depends on the rest of the story. A friend rescuing the
    // smith should never invalidate another writer's independent repair of the wall.
    static String groupKey(RealityLogEntry e) {
        boolean village=e.category()==DEATH && "minecraft:villager".equals(e.meta().getString("entityType"));
        if (!village && e.category()!=EXPLOSION || InkArchive.server()==null) return "";
        var level=RealityLogRewriter.resolveDim(InkArchive.server(),e.dimensionId());
        if (level==null) return "";
        long key=1;
        for (var v:victims(level,e,village)) key=key*1000003+v.id();
        if (village) {
            var guard=InkVillage.guard(level,e);
            if (guard!=null) key=key*1000003+guard.getUUID().hashCode();
        }
        if (e.meta().contains("creeper")) for (var injury:InkArchive.related(e))
            if (still(injury) && eligible(injury)) key=key*1000003+injury.id()+injury.meta().getInt("revision");
        return Long.toUnsignedString(key,36);
    }
    static void verify(RealityLogEntry e,String expected,String line) {
        var now=SceneHistory.base(e);
        int div=expected.lastIndexOf('|');
        if (div<0 || !now.equals(expected.substring(0,div))
                || grouped(line) && !groupKey(e).equals(expected.substring(div+1)))
            throw error("这一句有了新变化，原稿还在，请再读一次");
    }
    static List<String> choices(ServerPlayer actor,ServerLevel level,RealityLogEntry e) {
        var m=e.meta();
        var words=new ArrayList<String>();
        if (missedWater(level,e)) words.add(WATER);
        if (m.getBoolean("trade")) words.addAll(InkVillage.choices(level,e));
        if (InkGrudge.memory(e) && InkGrudge.forgive(level,e,false)>0) words.add(InkGrudge.MERCY);
        if (still(e)) {
            if (m.getBoolean("projectile") && !m.getBoolean("rang") && !InkBells.nearby(actor).isEmpty()) words.add("擦过，敲响了钟");
            if (remaining(e)!=0) {
                if (remaining(e)>0) words.add("擦过");
                words.add("减半");
            }
            if (owner(actor,e) && m.contains("beforeDamage")) words.add(UNDO);
        }
        if (m.getBoolean("landing") && !m.getBoolean("rang")) words.add("敲响钟");
        if (e.category()==EXPLOSION) {
            if (BlastHistory.remaining(e)>0) words.add("只补缺口");
            if (!victims(level,e,false).isEmpty()) {
                words.add(RESCUE);
                if (BlastHistory.remaining(e)>0) words.add(BOTH);
            }
            if (m.contains("creeper") && !m.getBoolean("sneezed")) words.add("它只打了个喷嚏");
            if (BlastHistory.own(actor,e)) words.add(UNDO);
        }
        if (e.category()==DEATH && eligible(e)) {
            if (m.getBoolean("isPlayer") && !e.entityUuids().isEmpty()) {
                var p=level.getServer().getPlayerList().getPlayer(e.entityUuids().get(0));
                if (p!=null) words.add(p.isAlive()?"回到现场":"躲过了");
            } else {
                words.add("躲过了");
                if ("minecraft:villager".equals(m.getString("entityType"))) {
                    words.add(InkVillage.RESCUE);
                    var incident=sameIncident(level,e);
                    if (incident.size()>1) words.add(VILLAGE);
                    if (InkVillage.guard(level,e)!=null) words.add(GUARD);
                    if (victims(level,e,true).size()>incident.size()) words.add(AREA);
                }
            }
            if (!m.contains("tree")) words.add("原地长出一棵树");
            if (!m.contains("blossom")) words.add(InkFuture.BLOOM);
        }
        if (m.contains("blossom")) words.add(InkFuture.END);
        if (m.getBoolean("projectile") && actor.level()==level) words.addAll(List.of("下次来箭敲钟","以后来箭敲钟"));
        if (e.category()==EXPLOSION && actor.level()==level) words.addAll(List.of("下次爆炸修墙","以后爆炸修墙","下次爆炸修街","以后爆炸修街"));
        if (InkArchive.find(e.id())!=null && !e.meta().contains("inkPrint")) words.add(m.getBoolean("kept")?RELEASE:KEEP);
        return words;
    }
    static String preview(ServerPlayer author,ServerLevel sl,RealityLogEntry e,String line,List<BlockPos> positions) {
        if (line.equals(WATER)) {
            if (!missedWater(sl,e)) throw error("这里没有能接住这次摔落的空地");
            positions.add(e.originPos());
            return "在落点补一格水，"+SceneHistory.plan(sl,author,e,Map.of("伤害","0")).describe(positions);
        }
        if (line.equals(InkGrudge.MERCY)) {
            int part=InkGrudge.forgive(sl,e,false);
            if (part==0) throw error("这份怨气已经散去，或当事村民不在这里");
            return "只消去这一次留下的 " +part+" 点怨气，伤势和其他印象保留";
        }
        if (line.equals(InkVillage.CREDIT)) return "这位村民会向同伴说起当时那位客人的好意";
        if (line.equals(InkVillage.STOCK)) return "只返还一次可交易次数，双方保留当时的物品";
        if (line.equals(InkVillage.RESCUE)) return "救回这位村民，他会记下你的名字";
        if (KEEP.equals(line) || RELEASE.equals(line)) return InkArchive.footprint(e);
        if (InkFuture.law(line)) return InkFuture.preview(author,line,positions);
        if (bell(line)) {
            BlockPos p=InkBells.target(author,line.startsWith("敲钟=")?line.substring(3):"");
            positions.add(e.originPos()); positions.add(p);
            if (!e.meta().getBoolean("projectile") || e.meta().getBoolean("rang") || !(still(e) || e.meta().getBoolean("landing")))
                throw error("这次经过没有能送去钟边的箭");
            if (!still(e)) return "钟会在此刻响一次";
            return SceneHistory.plan(sl,author,e,Map.of("伤害","0")).describe(positions)+"，钟会响一次";
        }
        if (grouped(line)) {
            var bodies=groupOfVillagers(line)?people(sl,e,line):victims(sl,e,false);
            var labels=new ArrayList<String>();
            for (var dead:bodies) {
                positions.add(dead.originPos());
                String name=dead.meta().getString("inkObject");
                if ("entity.minecraft.villager".equals(name)) name="村民";
                if (labels.size()<3) labels.add(name.startsWith("entity.")?"生灵":name);
            }
            String wall="";
            if (e.category()==EXPLOSION && !line.equals(RESCUE)) {
                var blocks=BlastHistory.selected(sl,e,0,false);
                positions.addAll(blocks.keySet());
                wall="补 "+blocks.size()+" 格，";
            }
            if (line.startsWith(GUARD)) {
                var arrival=InkVillage.arrive(sl,e,bodies);
                positions.add(arrival.guardian().blockPosition());
                positions.add(BlockPos.containing(arrival.point()));
                wall="铁傀儡赶来，只在这场爆炸中";
            } else if (line.equals(AREA) || line.startsWith("合救村民=")) wall="同日 16 格内，";
            return wall+"救回 "+bodies.size()+" 位  "+String.join("、",labels);
        }
        if (e.category()==EXPLOSION) {
            if (!line.equals("只补缺口") && !line.startsWith("保留=") && !line.startsWith("填成=")
                    && !line.equals(UNDO) && !line.equals("复原") && !line.equals("恢复")) return "";
            boolean undo=UNDO.equals(line);
            int keep=line.startsWith("保留=")?integer(line.substring(3).replace("格",""),0,65536):0;
            var blocks=BlastHistory.selected(sl,e,keep,undo);
            positions.addAll(blocks.keySet());
            if (undo) return "取回 "+blocks.size()+" 格，后来改过的地方不动";
            int present=BlastHistory.remaining(e);
            int unknown=e.meta().getInt("beyondRecord");
            return (unknown>0?"另有 "+unknown+" 处未记全 · ":"")+"现有 "+present+" 处缺口，补 "+blocks.size()+" 格，余 "+(present-blocks.size())+" 格";
        }
        if (still(e)) {
            if (line.startsWith("伤害=") || line.startsWith("治疗=") || line.startsWith("转给=")
                    || line.equals("擦过") || line.equals("减半")) {
                var fields=line.equals("擦过")?Map.of("伤害","0")
                        :line.equals("减半")?Map.of(remaining(e)<0?"治疗":"伤害",decimal(Math.abs(remaining(e)/2))):read(line,"伤害");
                return SceneHistory.plan(sl,author,e,fields).describe(positions);
            }
            if (line.equals(UNDO)) return SceneHistory.plan(sl,author,e,undoFields(author,e)).describe(positions);
        }
        if (line.equals("回到现场")) return "将已重生的本人带回此处，恢复生命";
        if (e.category()==DEATH && (line.equals(InkFuture.BLOOM) || line.equals(InkFuture.END))) {
            positions.add(InkFuture.garden(sl,e));
            return line.equals(InkFuture.BLOOM)?"保留这次死亡与原稿，明早起，每天在空地开一朵花":"已经开的花仍在，从明天起不再长出";
        }
        if (line.equals("原地长出一棵树")) return "死亡保留，在原地生出一棵橡树";
        return "";
    }
    private static Map<String,String> undoFields(ServerPlayer author,RealityLogEntry e) {
        var m=e.meta();
        if (!owner(author,e) || !m.contains("beforeDamage")) throw error("已经没有能取回的伤势改稿");
        float value=m.getFloat("beforeDamage");
        var fields=new LinkedHashMap<String,String>();
        fields.put(value<0?"治疗":"伤害",decimal(Math.abs(value)));
        if (m.hasUUID("priorVictim")) fields.put("转给","对象#"+m.getUUID("priorVictim"));
        return fields;
    }
    private static float remaining(RealityLogEntry e) { return e.meta().getFloat("damageAmount")-e.meta().getFloat("inkHealed"); }
    static void stamp(ServerPlayer actor,RealityLogEntry e,RealityLogEntry.ClientView old,String line) {
        var m=e.meta();
        m.putInt("revision",m.getInt("revision")+1);
        m.putLong("editedAt",actor.serverLevel().getGameTime());
        m.putUUID("inkWriter",actor.getUUID());
        m.putString("lastBefore",old.text());
        m.putString("priorSubject",old.subject());
        m.putString("priorObject",old.object());
        m.putString("priorDetail",old.detail());
        m.putInt("priorCount",old.count());
        m.putString("lastDraft",line);
        e.setTimestamp(RealityLogLedger.nowTimestamp());
        InkArchive.changed(e);
        ExternalRealityLogWatcher.markDirty();
    }
    static String write(ServerPlayer actor,ServerLevel level,RealityLogEntry e,String line) {
        var m=e.meta();
        var old=e.toClientView();
        String note;
        int cost=0;
        if (KEEP.equals(line) || RELEASE.equals(line)) {
            if (m.contains("inkPrint")) throw error("相片里的这一页随相片复原");
            InkArchive.keep(e,KEEP.equals(line));
            return KEEP.equals(line)?"这一页已留底":"已松开留底";
        } else if (line.equals(WATER)) {
            if (!missedWater(level,e)) throw error("落点已经改变，水没有落下");
            var p=e.originPos();
            var plan=SceneHistory.plan(level,actor,e,Map.of("伤害","0"));
            if (!level.setBlock(p,Blocks.WATER.defaultBlockState(),3) || !level.getBlockState(p).is(Blocks.WATER))
                throw error("水没有留在这里");
            try {
                SceneHistory.apply(level,actor,e,plan);
            } catch (RuntimeException failure) {
                if (level.getBlockState(p).is(Blocks.WATER)) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);
                throw failure;
            }
            m.putBoolean("inkWater",true);
            m.remove("beforeDamage");
            m.putString("inkDetail","ink_water");
            note="水接住了这一次摔落";
            e.setText(note);
            cost=15;
        } else if (InkGrudge.memory(e) && line.equals(InkGrudge.MERCY)) {
            if (InkGrudge.forgive(level,e,true)==0) throw error("这份怨气已经散去，或当事村民不在这里");
            note="这位村民原谅了这一次，其余的事还记得";
            cost=5;
        } else if (m.getBoolean("trade") && !line.equals("涂掉")) {
            note=InkVillage.write(level,e,line);
            cost=5;
        } else if (e.category()==DEATH && InkVillage.RESCUE.equals(line) && "minecraft:villager".equals(m.getString("entityType"))) {
            if (!SceneHistory.revive(level,actor,e,Map.of("复活","原身","记恩","是"))) throw error("这一条生命已经有人接回了");
            note="他记住了救命恩人的名字";
        } else if (InkFuture.law(line)) {
            if (actor.level()!=level) throw error("请回到原处再续写");
            note=InkFuture.set(actor,null,line);
            cost=5;
        } else if (bell(line)) {
            if (m.getBoolean("rang") || !m.getBoolean("projectile") || actor.level()!=level
                    || !(still(e) || m.getBoolean("landing"))) throw error("这一箭已经有了结局");
            var p=InkBells.target(actor,line.startsWith("敲钟=")?line.substring(3):"");
            var cancellation=still(e)?SceneHistory.plan(level,actor,e,Map.of("伤害","0")):null;
            var victim=cancellation==null?null:cancellation.before();
            if (!InkBells.ring(actor,level,p)) throw error("钟没有回应，这一笔没有落下");
            m.putBoolean("rang",true);
            if (cancellation!=null) SceneHistory.apply(level,actor,e,cancellation);
            note=victim==null?"这一箭敲响了钟。":"这一箭擦过"+victim.getName().getString()+"，敲响了钟。";
            m.putString("inkDetail","ink_bell");
            m.putLong("bell",p.asLong());
            e.setText(note);
            cost=15;
            AuthorInk.mark(actor,AuthorInk.Kind.EDIT,-1,e.id(),e.originPos());
            AuthorInk.show(level,actor,AuthorInk.Path.BELL,List.of(e.originPos(),p));
        } else if (still(e) && (line.equals("擦过") || line.equals("减半") || line.equals(UNDO))) {
            boolean undo=UNDO.equals(line);
            float before=remaining(e);
            float after=undo?m.getFloat("beforeDamage"):line.equals("减半")?before/2:0;
            var fields=undo?undoFields(actor,e):Map.of(after<0?"治疗":"伤害",decimal(Math.abs(after)));
            if (before==after && !fields.containsKey("转给")) throw error("这一次的伤已经平复了");
            SceneHistory.damage(level,actor,e,fields);
            if (undo) { m.remove("beforeDamage"); m.remove("priorVictim"); }
            m.putString("inkDetail",after==0?"graze":m.getString("originalCause"));
            cost=15;
            note=undo?"已取回上次的伤势改写"+(m.getBoolean("rang")?"，钟声留在原处":""):"只改变了这一击";
        } else if (e.category()==DEATH && (line.equals(InkFuture.BLOOM) || line.equals(InkFuture.END))) {
            note=InkFuture.memorial(level,e,line.equals(InkFuture.END));
            cost=5;
        } else if (e.category()==DEATH && line.equals("原地长出一棵树")) {
            if (m.contains("tree")) throw error("当时已经长出一棵树了");
            tree(level,e);
            note="这里长出了一棵橡树";
            cost=5;
        } else if (e.category()==DEATH && (line.equals("回到现场") || line.equals("躲过了"))) {
            var edit=line.equals("回到现场")?Map.of("回到现场","是"):Map.of("复活","原身");
            if (!SceneHistory.revive(level,actor,e,edit)) throw error("已经醒来，或原来的生命已离开");
            note=line.equals("回到现场")?"本人回到了现场":"这一回活了下来";
        } else if (groupOfVillagers(line)) {
            var selected=people(level,e,line);
            var guard=line.startsWith(GUARD)?InkVillage.arrive(level,e,selected):null;
            int saved=restore(level,actor,selected,null,Set.of());
            if (guard!=null) guard.arrive(level,actor);
            if (saved==0) throw error("没有其他能救回的村民了");
            note=saved+" 位村民重新站了起来";
            cost=24;
        } else if (e.category()==EXPLOSION && (line.equals(RESCUE) || line.equals(BOTH) || line.equals("它只打了个喷嚏"))) {
            boolean sneeze=line.contains("喷嚏");
            if (sneeze && (!m.contains("creeper") || m.getBoolean("sneezed"))) throw error("找不到引爆自己的那只苦力怕");
            var victims=victims(level,e,false);
            Set<BlockPos> repairs=line.equals(RESCUE)?Set.of():BlastHistory.selected(level,e,0,false).keySet();
            int saved=restore(level,actor,victims,sneeze?e:null,repairs);
            int fixed=line.equals(RESCUE)?0:BlastHistory.repair(level,actor,e,0,null);
            int healed=sneeze?relieve(level,actor,e):0;
            if (!sneeze && saved+fixed==0) throw error("已经没有可改变的结果了");
            note=(sneeze?"苦力怕打了个喷嚏，收回 "+healed+" 处伤势。":"")+"救回 "+saved+" 位，补回 "+fixed+" 格。";
            e.setText(note);
            cost=(saved>0?24:0)+(fixed>0 || sneeze?20:0);
        } else if (e.category()==EXPLOSION && UNDO.equals(line)) {
            int n=BlastHistory.undo(level,actor,e);
            if (n==0) throw error("没有仍保持原样的砖可以取回");
            note="取回了 "+n+" 格，后来改过的地方保留。";
            e.setText(note);
            cost=12;
        } else return null;
        stamp(actor,e,old,line);
        if (cost>0) RealityLogRewriter.consumeTension(actor,cost);
        if (!bell(line)) AuthorInk.mark(actor,AuthorInk.Kind.EDIT,-1,e.id(),e.originPos());
        return note;
    }

    private static int relieve(ServerLevel sl,ServerPlayer actor,RealityLogEntry root) {
        int n=0;
        for (var e:InkArchive.related(root)) if (still(e) && eligible(e) && remaining(e)>0 && !e.entityUuids().isEmpty()
                && sl.getEntity(e.entityUuids().get(0)) instanceof LivingEntity body && body.isAlive()) {
            var old=e.toClientView();
            SceneHistory.damage(sl,actor,e,Map.of("伤害","0"));
            stamp(actor,e,old,"冲击散去");
            n++;
        }
        return n;
    }
    private static int restore(ServerLevel level,ServerPlayer actor,List<RealityLogEntry> dead,RealityLogEntry source,Set<BlockPos> repairs) {
        var fresh=new ArrayList<LivingEntity>();
        for (var e:dead) {
            if (!SceneWriting.editable(level,e.originPos())) throw error("还没看见所有人倒下的地方，走近再写");
            var type=SceneBody.species(e.meta().getString("entityType"));
            var at=Vec3.atBottomCenterOf(e.originPos());
            var living=SceneBody.fresh(level,type,at,0,0);
            var nbt=e.meta().getCompound("body").copy();
            living.load(nbt);
            living.refreshDimensions();
            at=LifeHistory.stand(level,living,at,repairs);
            living.moveTo(at.x,at.y,at.z,living.getYRot(),living.getXRot());
            living.setHealth(living.getMaxHealth());
            living.clearFire();
            living.deathTime=0;
            living.hurtTime=0;
            fresh.add(living);
        }
        Creeper creeper=null;
        if (source!=null) {
            if (!SceneWriting.editable(level,source.originPos())) throw error("爆炸现场尚未加载");
            var at=Vec3.atBottomCenterOf(source.originPos());
            creeper=(Creeper)SceneBody.fresh(level,net.minecraft.world.entity.EntityType.CREEPER,at,0,0);
            var nbt=source.meta().getCompound("creeper").copy();
            if (!nbt.isEmpty()) creeper.load(nbt);
            at=LifeHistory.stand(level,creeper,at,repairs);
            creeper.moveTo(at.x,at.y,at.z,0,0);
            creeper.setHealth(creeper.getMaxHealth());
            ((SuspendedInk.Fuse)creeper).above$extinguish();
            fresh.add(creeper);
        }
        SceneBody.introduce(level,fresh);
        AuthorInk.show(level,actor,AuthorInk.Path.RISE,fresh.stream().map(LivingEntity::blockPosition).toList());
        for (int i=0;i<dead.size();i++) {
            InkVillage.back(dead.get(i),fresh.get(i),null);
            LifeHistory.claim(level.getServer(),dead.get(i));
        }
        if (creeper!=null) { source.meta().putBoolean("sneezed",true); LiveScene.sneeze(level,creeper); }
        return dead.size();
    }

    private static void tree(ServerLevel sl,RealityLogEntry e) {
        BlockPos base=e.originPos();
        for (int y=0;y<4 && SceneWriting.editable(sl,base.below()) && sl.getBlockState(base.below()).isAir();y++) base=base.below();
        if (!SceneWriting.editable(sl,base.below()) || !sl.getBlockState(base.below()).isSolidRender(sl,base.below()))
            throw error("这里没有能扎根的地方");
        var cells=new LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        for (int i=0;i<5;i++) cells.put(base.above(i),Blocks.OAK_LOG.defaultBlockState());
        for (int y=3;y<=5;y++) {
            int r=y==5?1:2;
            for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) if (Math.abs(x)+Math.abs(z)<=r+1)
                cells.putIfAbsent(base.offset(x,y,z),Blocks.OAK_LEAVES.defaultBlockState());
        }
        for (var p:cells.keySet()) if (!SceneWriting.editable(sl,p) || !sl.getBlockState(p).isAir()) throw error("这里放不下一棵树");
        cells.forEach((p,s)->sl.setBlock(p,s,3));
        e.meta().putLong("tree",base.asLong());
    }
}
