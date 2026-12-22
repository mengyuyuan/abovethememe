package com.abovethememe.core.authorbrush;

import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.item.KindnessSwordItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.abovethememe.core.authorbrush.InkSentence.*;

/** A historical line is a reference to the objects that were there. Never act on a nearby substitute. */
public final class SceneHistory {
    private SceneHistory() {}
    public static String stamp(RealityLogEntry.ClientView view) {
        return view.categoryName()+"/"+view.timestamp()+"/"+view.count()+"/"+view.saved()+"/"+
                com.abovethememe.network.PacketWireUtil.clampUtf(view.text(),512).hashCode();
    }
    static String current(RealityLogEntry entry) {
        return base(entry)+"|"+InkRevision.groupKey(entry);
    }
    static String base(RealityLogEntry entry) {
        var m=entry.meta();
        return stamp(entry.toClientView())+"#"+entry.id()+"."+m.getInt("revision")+"."+m.getInt("touchedVersion")
                +"."+m.getInt("lastRun")+"."+(m.getBoolean("kept")?1:0);
    }
    private static RealityLogEntry entry(int id) {
        var e=RealityLogLedger.findById(id);
        if (e==null || e.redacted()) throw error("经过已被抹去或淡出了实录");
        if (e.locked()) throw error("这行经过目前已封定");
        return e;
    }
    private static LivingEntity body(ServerLevel level,RealityLogEntry entry,int index) {
        if (index>=entry.entityUuids().size() || !(level.getEntity(entry.entityUuids().get(index)) instanceof LivingEntity living)
                || !living.isAlive()) throw error("当时的对象已经离开，可以改写它的其他经过");
        return living;
    }
    static List<String> words(ServerPlayer writer,int id) {
        var e=entry(id);
        var level=RealityLogRewriter.resolveDim(writer.serverLevel().getServer(),e.dimensionId());
        var meta=e.meta();
        return switch(e.category()) {
            case ENTITY -> SceneBody.words(body(level,e,0));
            case TERRAIN -> List.of("复原","方块=玻璃","方块=泥土","方块=空气","方块=钻石块","方块=水");
            case SPAWN -> List.of("物种="+meta.getString("entityType"),"数量="+Math.max(1,e.entityUuids().size()),
                    "生命=满","位置=~ ~2 ~","物种=羊","数量=3");
            case DAMAGE -> {
                List<String> out=new ArrayList<>(List.of("伤害="+decimal(meta.getFloat("damageAmount")),"治疗=4","伤害=0",
                        "转给=最近的牛","转给=我"));
                if (e.entityUuids().size()>1) out.add("转给=攻击者");
                yield out;
            }
            case DEATH -> meta.getBoolean("isPlayer")?List.of("复活=原身"):
                    List.of("复活=原身","生命=满","复活成=牛","复活成=狼","复活成=村民","生命=1");
            case TARGET -> List.of("追逐=无","追逐=我","追逐=最近的羊","追逐=最近的玩家","身份=友军","身份=旁观");
            case EXPLOSION -> {
                int n=e.toClientView().saved();
                yield List.of("保留=0","保留="+Math.max(0,n/2),"填成=玻璃","填成=水","填成=钻石块","填成=泥土");
            }
            case ITEM -> SceneMatter.itemWords(RealityLogRewriter.loggedSample(e));
            case ANOMALY -> AnomalyLog.isFlattening(e)?List.of("恢复三维"):List.of("进度=0%","进度=25%","进度=50%","进度=75%","进度=100%");
            case ENV, WORLD_LAW, LAW_OVERRIDE -> SceneLaws.words(level);
            case STORY -> List.of("续写=时间=黄昏","续写=天气=雷暴","续写=天气=晴");
        };
    }
    static String write(ServerPlayer writer,int id,String expected,String line) {
        var e=entry(id);
        if (!InkArchive.visible(writer,e)) throw error("这一页只留在当时的世界里");
        var server=writer.serverLevel().getServer();
        var level=RealityLogRewriter.resolveDim(server,e.dimensionId());
        if (!level.dimension().location().toString().equals(e.dimensionId())) throw error("原来的维度尚未加载");
        String raw=meaning(e.category().name(),line,e.meta().getString("inkObject"));
        InkRevision.verify(e,expected,raw);
        var oldLine=e.toClientView();
        String special=InkRevision.write(writer,level,e,raw);
        if (special!=null) return special;
        if (raw.equals("只补缺口")) raw="保留=0";
        if (raw.matches("只塌[0-9]+格")) raw="保留="+raw.substring(2,raw.length()-1);
        boolean erase="涂掉".equals(raw) || "抹去".equals(raw);
        int cost=0;
        if (erase) {
            if (!RealityLogRewriter.applyRedact(server,writer,id)) throw error("这段经过已无法按原样撤回");
        } else switch (e.category()) {
            case TERRAIN -> {
                if (!TerrainTrace.apply(level,writer,e,raw)) throw error("这次施工的位置没有改变");
            }
            case ENTITY -> {
                var living=body(level,e,0);
                var after=SceneBody.revise(writer,living,read(raw,"名字"));
                InkArchive.retarget(e,0,after.getUUID());
                String key=BuiltInRegistries.ENTITY_TYPE.getKey(after.getType()).toString();
                e.meta().putString("entityType",key);
                BrushTraces.describe(e.meta(),after,null,"revised");
                e.setText(RealityLogLedger.describeEntity(after,writer,key));
                cost=25;
            }
            case SPAWN -> {
                spawn(level,writer,e,read(raw,"物种"));
                cost=20;
            }
            case TARGET -> {
                if (!(body(level,e,0) instanceof Mob mob)) throw error("追逐者已经离开");
                var fields=read(raw,"追逐");
                if (fields.size()!=1) throw error("请写「追逐=对象」或「身份=友军」");
                if (fields.containsKey("身份")) {
                    SceneBody.write(writer,mob,fields);
                    String role=AuthorEntityProfileManager.readProfile(mob).role();
                    e.meta().putString("inkDetail","ALLY".equals(role)?"allied":"clear");
                } else {
                    String target=fields.getOrDefault("追逐",fields.get("目标"));
                    if (target==null) throw error("追逐可写「追逐=我」或「追逐=无」");
                    LivingEntity who=SceneBody.find(writer,mob,target);
                    if (who!=null && AuthorEntityProfileManager.hasProfile(mob)) {
                        String role=AuthorEntityProfileManager.readProfile(mob).role();
                        if ("BACKGROUND".equals(role) || "ALLY".equals(role) && who instanceof Player)
                            SceneBody.write(writer,mob,Map.of("身份","原样"));
                    }
                    mob.setTarget(who);
                    if (who!=null) {
                        if (mob.getTarget()!=who) throw error("这个目标没有被追逐者接纳");
                        if (!mob.isNoAi()) mob.getNavigation().moveTo(who,1.1);
                        BrushTraces.describe(e.meta(),mob,who,"");
                        InkArchive.retarget(e,1,who.getUUID());
                    } else {
                        mob.setLastHurtByMob(null);
                        mob.getNavigation().stop();
                        e.meta().putString("inkDetail","clear");
                    }
                }
                e.setText(mob.getName().getString()+" · "+raw);
                cost=8;
            }
            case DAMAGE -> {
                damage(level,writer,e,read(raw,"伤害"));
                e.meta().putString("inkDetail",e.meta().getString("originalCause"));
                cost=15;
            }
            case DEATH -> {
                var fields=read(raw,"复活");
                if (!revive(level,writer,e,fields)) throw error("无法把这一段死亡改回去");
            }
            case ITEM -> {
                ItemStack old=RealityLogRewriter.loggedSample(e);
                ItemStack next=SceneMatter.item(writer,old,read(raw,"物品"));
                if (AnomalyDepth.isMetaItem(next) || next.getItem() instanceof KindnessSwordItem
                        || !RealityLogRewriter.giveRevision(server,writer,e,next))
                    throw error("原物已移动、消耗或改变，无法把这次获得改成它");
            }
            case EXPLOSION -> {
                if (raw.equals("复原") || raw.equals("恢复") || raw.equals("撤销")) raw="保留=0";
                var fields=read(raw,"保留");
                if (fields.size()!=1) throw error("请写保留多少格，或将缺口填成什么");
                String material=fields.getOrDefault("填充",fields.get("填成"));
                if (material!=null) {
                    BlockState state=SceneMatter.block(material).defaultBlockState();
                    if (state.isAir()) throw error("材料不能是空气");
                    int changed=BlastHistory.repair(level,writer,e,0,state);
                    if (changed==0) throw error("这里没有能填补的空缺");
                    e.setText("爆炸留下的 "+changed+" 格缺口被填成了"+material);
                    cost=20;
                } else {
                    String n=fields.get("保留");
                    if (n==null) throw error("爆炸可写「保留=3」或「填成=玻璃」");
                    int count=integer(n.replaceFirst("格$",""),0,Math.max(0,e.toClientView().saved()-1));
                    if (!RealityLogRewriter.applyEdit(server,writer,id,"保留"+count)) throw error("这次爆炸没有可复原的缺口");
                }
            }
            case ANOMALY -> {
                String value=raw;
                if (!raw.equals("恢复三维")) {
                    var fields=read(raw,"进度");
                    if (fields.size()!=1 || !fields.containsKey("进度")) throw error("请写「进度=0%」到「进度=100%」");
                    value=integer(fields.get("进度").replace("%","").replace("％",""),0,100)+"%";
                }
                if (!RealityLogRewriter.applyEdit(server,writer,id,value)) throw error("这次异化已经改变或消失了");
            }
            case ENV, WORLD_LAW, LAW_OVERRIDE, STORY -> {
                String change=raw.replaceFirst("^续写\\s*[=：]","");
                SceneLaws.write(writer,read(change,"时间"));
                e.setText(change);
                cost=5;
            }
        }
        if (cost>0) RealityLogRewriter.consumeTension(writer,cost);
        InkRevision.stamp(writer,e,oldLine,raw);
        AuthorInk.mark(writer,erase?AuthorInk.Kind.REDACT:AuthorInk.Kind.EDIT,-1,e.id(),e.originPos());
        return erase?"这一行已涂掉":"经过已改写";
    }

    record Hit(LivingEntity before,LivingEntity after,InkWound wound) {
        private static String hearts(float hp) { return decimal(Math.round(hp*100.0)/100.0); }
        private static String change(LivingEntity who,float hp) {
            return who.getName().getString()+" "+hearts(who.getHealth())+" → "+hearts(hp);
        }
        String describe(List<BlockPos> positions) {
            if (before!=after) {
                positions.add(after.blockPosition());
                return change(before,wound.restored())+"  ·  "+change(after,wound.next());
            }
            float gain=wound.next()-after.getHealth();
            return (gain==0?"生命不变":(gain>0?"收回 ":"失去 ")+hearts(Math.abs(gain))+" 点生命")
                    +"  ·  "+change(after,wound.next());
        }
    }
    static Hit plan(ServerLevel level,ServerPlayer writer,RealityLogEntry e,Map<String,String> input) {
        LifeHistory.requireSameLife(e);
        LivingEntity before=body(level,e,0);
        var fields=new LinkedHashMap<>(input);
        String who=fields.remove("转给");
        if (who==null) who=fields.remove("对象");
        LivingEntity after=who==null?before:("攻击者".equals(who) || "凶手".equals(who))?body(level,e,1):SceneBody.find(writer,before,who);
        if (after==null) throw error("取消伤害请写「伤害=0」");
        float previous=e.meta().getFloat("damageAmount")-e.meta().getFloat("inkHealed");
        float value=previous;
        if (fields.containsKey("治疗")) value=-(float)number(fields.remove("治疗"),0,10000);
        else if (fields.containsKey("伤害")) value=(float)number(fields.remove("伤害"),0,10000);
        if (!fields.isEmpty()) throw error("伤害可写伤害、治疗和转给，请检查「"+fields.keySet().iterator().next()+"」");
        return new Hit(before,after,InkWound.plan(before.getHealth(),before.getMaxHealth(),previous,before!=after,
                after.getHealth(),after.getMaxHealth(),value));
    }
    static void damage(ServerLevel level,ServerPlayer writer,RealityLogEntry e,Map<String,String> input) {
        apply(level,writer,e,plan(level,writer,e,input));
    }
    static void apply(ServerLevel level,ServerPlayer writer,RealityLogEntry e,Hit hit) {
        LivingEntity before=hit.before,after=hit.after;
        var wound=hit.wound;
        if (before!=after && before.getHealth()!=wound.restored())
            RealityLogRewriter.forceSetHealthOrKill(level,before,writer,wound.restored());
        if (after.getHealth()!=wound.next())
            RealityLogRewriter.forceSetHealthOrKill(level,after,writer,wound.next());
        e.meta().putFloat("beforeDamage",wound.undo());
        if (before!=after) {
            e.meta().putUUID("priorVictim",before.getUUID());
            InkArchive.retarget(e,0,after.getUUID());
        } else e.meta().remove("priorVictim");
        if (after.isDeadOrDying()) e.meta().putInt("lifeEnded",e.id());
        float actual=-wound.balance(after.getHealth());
        e.meta().putFloat("damageAmount",Math.max(0,-actual));
        e.meta().putFloat("inkHealed",Math.max(0,actual));
        if (actual>0) e.meta().putString("inkResult","healed");
        else e.meta().remove("inkResult");
        e.meta().putString("inkObject",BrushTraces.name(after));
        e.setText(after.getName().getString()+(actual>0?"恢复了 ":"失去了 ")+Hit.hearts(Math.abs(actual))+" 点生命。");
    }

    private static final Pattern LEGACY_POS=Pattern.compile("pos=\\((-?\\d+),\\s*(-?\\d+),\\s*(-?\\d+)\\)");
    private static final Pattern LEGACY_COUNT=Pattern.compile("\\bx(\\d+)\\b");
    private static final Pattern LEGACY_HP=Pattern.compile("\\bhp=(\\d+(?:\\.\\d+)?)");
    static boolean legacySpawn(ServerLevel level,ServerPlayer actor,RealityLogEntry e,String clean) {
        try {
            if (!RealityLogRewriter.canSpendTension(actor)) return false;
            var fields=new LinkedHashMap<String,String>();
            var pos=LEGACY_POS.matcher(clean);
            var n=LEGACY_COUNT.matcher(clean);
            var hp=LEGACY_HP.matcher(clean);
            if (pos.find()) fields.put("位置",(Integer.parseInt(pos.group(1))+.5)+" "+pos.group(2)+" "+(Integer.parseInt(pos.group(3))+.5));
            if (n.find()) fields.put("数量",n.group(1));
            if (hp.find()) fields.put("生命",hp.group(1));
            String left=LEGACY_COUNT.matcher(LEGACY_HP.matcher(LEGACY_POS.matcher(clean).replaceAll("")).replaceAll("")).replaceAll("").strip();
            if (!left.isEmpty()) fields.put("物种",left.split("\\s+")[0]);
            if (fields.isEmpty()) return false;
            spawn(level,actor,e,fields);
            return RealityLogRewriter.consumeTension(actor,20);
        } catch (IllegalArgumentException error) { return false; }
    }

    private static void spawn(ServerLevel level,ServerPlayer actor,RealityLogEntry e,Map<String,String> input) {
        var fields=new LinkedHashMap<>(input);
        String name=fields.remove("物种");
        if (name==null) name=fields.remove("生物");
        if (name==null) name=e.meta().getString("entityType");
        List<LivingEntity> old=new ArrayList<>();
        for (var uuid:e.entityUuids()) {
            var found=level.getEntity(uuid);
            if (found instanceof Player) throw error("这条实录并非生物生成记录");
            if (found instanceof LivingEntity living && living.isAlive()) old.add(living);
        }
        var request=amount(name,Math.max(1,old.size()),8);
        var type=SceneBody.species(request.name());
        int n=fields.containsKey("数量")?integer(fields.remove("数量"),1,8):request.count();
        String hp=fields.remove("生命");
        if (hp==null) hp=fields.remove("血量");
        boolean full="满".equals(hp) || "回满".equals(hp);
        float health=hp==null || full?-1:(float)number(hp,Float.MIN_VALUE,Float.MAX_VALUE);
        Vec3 origin=Vec3.atBottomCenterOf(e.originPos());
        Vec3 point=fields.containsKey("位置")?SceneBody.position(level,origin,fields.remove("位置")):null;
        if (point!=null && point.distanceToSqr(origin)>128*128) throw error("生成位置应在原处 128 格内");
        if (!fields.isEmpty()) throw error("生成可写物种、数量、生命和位置，请检查「"+fields.keySet().iterator().next()+"」");
        List<LivingEntity> result=new ArrayList<>(), fresh=new ArrayList<>();
        for (int i=0;i<n;i++) {
            LivingEntity prior=i<old.size()?old.get(i):null;
            if (prior!=null && prior.getType()==type) {
                result.add(prior);
                continue;
            }
            Vec3 at=point!=null?point:prior!=null?prior.position():origin;
            var added=SceneBody.fresh(level,type,at,prior!=null?prior.getYRot():0,0);
            fresh.add(added);
            result.add(added);
        }
        SceneBody.introduce(level,fresh);
        for (var prior:old) if (!result.contains(prior)) prior.discard();
        e.entityUuids().clear();
        for (var living:result) {
            if (point!=null) living.teleportTo(point.x,point.y,point.z);
            if (hp!=null) {
                if (!full) SceneBody.makeRoom(living,health);
                RealityLogRewriter.forceSetHealthOrKill(level,living,actor,full?living.getMaxHealth():health);
            }
            e.entityUuids().add(living.getUUID());
        }
        String reg=BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        e.meta().putString("entityType",reg);
        e.meta().putFloat("hp",result.get(0).getHealth());
        e.setText(reg+" x"+n+" hp="+decimal(result.get(0).getHealth()));
    }

    static boolean revive(ServerLevel level,ServerPlayer actor,RealityLogEntry e,Map<String,String> input) {
        if (e.redacted() || e.meta().getBoolean("redeemed") || e.meta().getBoolean("superseded")
                || !RealityLogRewriter.canSpendTension(actor)) return false;
        var fields=new LinkedHashMap<>(input);
        fields.remove("回到现场");
        boolean remember="是".equals(fields.remove("记恩"));
        String who=fields.remove("复活成");
        if (who==null) who=fields.remove("复活");
        if (who==null || List.of("是","开","原身","原样","幸存","survived").contains(who)) who=e.meta().getString("entityType");
        String hp=fields.remove("生命");
        if (!fields.isEmpty()) throw error("死亡可写「复活=原身」或「复活成=狼；生命=5」");
        boolean full=hp==null || hp.equals("满") || hp.equals("回满");
        float health=full?0:(float)number(hp,Float.MIN_VALUE,Float.MAX_VALUE);
        AuthorRollbackManager.EntityDeathRecord snap=null;
        for (var rec:AuthorRollbackManager.getRecentDeathsSnapshot()) {
            if (rec.formerId!=null && e.entityUuids().contains(rec.formerId) && rec.dimId.equals(e.dimensionId())
                    && rec.gameTime==e.meta().getLong("deathTick")) { snap=rec; break; }
        }
        if (snap!=null && snap.redacted) return false;
        if (e.meta().getBoolean("isPlayer")) {
            if (!"minecraft:player".equals(who) || e.entityUuids().isEmpty()) return false;
            var player=level.getServer().getPlayerList().getPlayer(e.entityUuids().get(0));
            if (player==null) return false;
            if (player.isDeadOrDying()) {
                if (input.containsKey("回到现场")) throw error("本人还没醒来，请写「躲过了」");
                if (!RealityLogRewriter.tryRewritePlayerDeathAndRevive(actor,player)) return false;
            } else {
                if (!input.containsKey("回到现场")) throw error("本人已经醒来，写「回到现场」才会移动本人");
                if (actor==null || VoidPrisonManager.isImprisoned(player.getUUID()) || player.isSpectator()
                        || !SceneWriting.editable(level,e.originPos())) return false;
                var site=LifeHistory.stand(level,player,Vec3.atBottomCenterOf(e.originPos()),java.util.Set.of());
                com.abovethememe.network.ModNetwork.safeTeleport(player,level,site.x,site.y,site.z,player.getYRot(),player.getXRot());
                player.setDeltaMovement(Vec3.ZERO);
                player.fallDistance=0;
                player.setHealth(player.getMaxHealth());
                RealityLogRewriter.consumeTension(actor,20);
            }
            if (hp!=null) {
                // Respawning replaces the ServerPlayer. The record's UUID now points at the live body.
                var revived=level.getServer().getPlayerList().getPlayer(player.getUUID());
                if (revived==null || !revived.isAlive()) return false;
                if (!full) SceneBody.makeRoom(revived,health);
                RealityLogRewriter.forceSetHealthOrKill((ServerLevel)revived.level(),revived,actor,
                        full?revived.getMaxHealth():health);
            }
        } else {
            var type=SceneBody.species(who);
            Vec3 at=snap!=null?snap.pos:Vec3.atBottomCenterOf(e.originPos());
            var living=SceneBody.fresh(level,type,at,0,0);
            if (who.equals(e.meta().getString("entityType")) && (e.meta().contains("body") || snap!=null && snap.entityTag!=null)) {
                var nbt=e.meta().contains("body")?e.meta().getCompound("body").copy():snap.entityTag.copy();
                if (nbt.isEmpty()) throw error("原身没有留下可用的记录");
                CalligraphyDeathLedger.sanitizeResurrectNbt(nbt);
                living.load(nbt);
                living.moveTo(at.x,at.y+.1,at.z,living.getYRot(),living.getXRot());
                living.deathTime=0;
                living.hurtTime=0;
                living.refreshDimensions();
            }
            var site=LifeHistory.stand(level,living,at,java.util.Set.of());
            living.moveTo(site.x,site.y,site.z,living.getYRot(),living.getXRot());
            if (!full) SceneBody.makeRoom(living,health);
            living.setHealth(full?living.getMaxHealth():health);
            living.clearFire();
            SceneBody.introduce(level,List.of(living));
            InkVillage.back(e,living,remember?actor:null);
            AuthorInk.show(level,actor,AuthorInk.Path.RISE,List.of(living.blockPosition()));
            RealityLogRewriter.consumeTension(actor,24);
        }
        LifeHistory.claim(level.getServer(),e);
        if (snap!=null) snap.redacted=true;
        e.setRedacted(true);
        e.setText("survived");
        return true;
    }
}
