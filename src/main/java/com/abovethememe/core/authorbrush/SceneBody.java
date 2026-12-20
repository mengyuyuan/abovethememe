package com.abovethememe.core.authorbrush;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.abovethememe.core.authorbrush.InkSentence.*;
import static com.abovethememe.core.authorbrush.SceneWriting.*;

final class SceneBody {
    private SceneBody() {}
    private record Stat(Attribute kind,AttributeInstance instance) {}

    /** Only attributes actually present on this subject. Keep mod namespaces unambiguous. */
    private static Map<String,Stat> stats(LivingEntity entity) {
        Map<String,Stat> out=new LinkedHashMap<>();
        for (var type:BuiltInRegistries.ATTRIBUTE) {
            var key=BuiltInRegistries.ATTRIBUTE.getKey(type);
            if (key==null) continue;
            var instance=QuillPort.attribute(entity,type);
            if (instance==null) continue;
            String label=key.getNamespace().equals("minecraft")?switch(key.getPath().replaceFirst("^(generic|player|zombie|horse)\\.","")) {
                case "max_health" -> "生命上限"; case "movement_speed" -> "速度";
                case "attack_damage" -> "攻击力"; case "attack_speed" -> "攻速";
                case "armor" -> "护甲"; case "armor_toughness" -> "护甲韧性";
                case "knockback_resistance" -> "击退抗性"; case "attack_knockback" -> "击退";
                case "follow_range" -> "追踪距离"; case "jump_strength" -> "跳跃力";
                case "luck" -> "幸运"; case "flying_speed" -> "飞行速度";
                case "scale" -> "体型"; case "gravity" -> "重力系数";
                case "block_interaction_range" -> "方块交互距离"; case "entity_interaction_range" -> "实体交互距离";
                case "step_height" -> "跨步高度"; case "safe_fall_distance" -> "安全落差";
                default -> key.toString();
            }:key.toString();
            if (key.getNamespace().equals("forge") || key.getNamespace().equals("abovethememe")) {
                label=switch (key.getPath()) {
                    case "scale" -> "体型";
                    case "jump_strength" -> "跳跃力";
                    case "block_reach" -> "方块交互距离";
                    case "entity_reach" -> "实体交互距离";
                    default -> label;
                };
            }
            out.put(label,new Stat(type,instance));
        }
        return out;
    }

    private static final Map<String,EquipmentSlot> GEAR=Map.of(
            "主手",EquipmentSlot.MAINHAND,"副手",EquipmentSlot.OFFHAND,"头盔",EquipmentSlot.HEAD,
            "胸甲",EquipmentSlot.CHEST,"护腿",EquipmentSlot.LEGS,"靴子",EquipmentSlot.FEET);

    static List<String> words(LivingEntity entity) {
        List<String> words=new ArrayList<>();
        var stats=stats(entity);
        List<String> dormant=new ArrayList<>();
        for (var kind:AnomalyLog.values()) {
            var state=kind.state(entity);
            if (state==null) continue;
            String label=switch(kind) {
                case KINDNESS -> "善良模因"; case BADGE -> "马騳骉"; case BITTER -> "苦闷马铃薯"; case MIMIC -> "伪人";
            };
            int percent=state.isFullyTransformed()?100:Math.round(state.getAlienationProgress());
            (percent>0?words:dormant).add(label+"="+percent+"%");
        }
        words.add("生命="+decimal(entity.getHealth()));
        var specific=new ArrayList<String>();
        var attached=new ArrayList<String>();
        SceneCompat.entityWords(entity,specific);
        for (String field:specific) {
            boolean shared=field.startsWith("数据.ForgeCaps.") || field.startsWith("数据.ForgeData.");
            (shared?attached:words).add(field);
        }
        for (String key:List.of("生命上限","体型","跳跃力","方块交互距离","实体交互距离","速度","攻击力","护甲"))
            if (stats.containsKey(key)) words.add(key+"="+decimal(stats.remove(key).instance().getBaseValue()));
        var profile=AuthorEntityProfileManager.readProfile(entity);
        if (entity instanceof Player) words.add("称号="+(profile.customTitle().isEmpty()?"无":profile.customTitle()));
        else words.add("名字="+(entity.hasCustomName()?entity.getName().getString():"无"));
        if (entity instanceof Mob mob) {
            words.add("AI="+on(!mob.isNoAi()));
            words.add("追逐="+(mob.getTarget()==null?"无":mob.getTarget().getName().getString()));
            words.add("身份="+switch(profile.role()){ case "ALLY" -> "友军";case "BACKGROUND" -> "旁观"; default -> "原样"; });
        }
        if (entity instanceof Sheep sheep) {
            words.add("羊毛="+COLORS.get(sheep.getColor().ordinal()));
            words.add("剪毛="+on(sheep.isSheared()));
        }
        SceneObjects.physicalWords(words,entity);
        for (var active:entity.getActiveEffects()) {
            String key=QuillPort.effectKey(active);
            if (!key.isEmpty()) words.add("效果="+key+" "+(active.getAmplifier()+1)+" "+
                    (active.isInfiniteDuration()?"永久":Math.max(1,(active.getDuration()+19L)/20)));
        }
        if (entity.getActiveEffects().isEmpty()) words.add("效果=速度 2 60");
        SeveredCapabilityProvider.get(entity).ifPresent(cap->words.add("定身="+on(cap.getTimeFreezeTicks()>0)));
        words.addAll(dormant);
        if (entity instanceof AgeableMob ageable) words.add("年龄="+ageable.getAge());
        if (entity instanceof Player p) {
            words.add("饥饿="+p.getFoodData().getFoodLevel());
            words.add("经验等级="+p.experienceLevel);
        } else words.add("物种="+BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        words.add("空气="+entity.getAirSupply());
        words.add("效果=清除");
        if (entity instanceof Mob) {
            words.add("掉落="+(profile.customDrops().isEmpty()?"无":profile.customDrops()));
            words.add("投射物="+(profile.projectileOverride().isEmpty()?"无":profile.projectileOverride()));
        }
        if (entity instanceof Mob || entity instanceof Player || entity instanceof net.minecraft.world.entity.decoration.ArmorStand) {
            for (String slot:List.of("主手","副手","头盔","胸甲","护腿","靴子")) {
                var stack=entity.getItemBySlot(GEAR.get(slot));
                if (stack.getItem() instanceof com.abovethememe.item.AuthorBrushItem) continue;
                words.add(slot+"="+(stack.isEmpty()?"无":BuiltInRegistries.ITEM.getKey(stack.getItem())+
                        (stack.getCount()>1?" ×"+stack.getCount():"")));
                SceneMatter.nestedWords(words,slot,stack);
            }
        }
        stats.forEach((key,stat)->words.add(key+"="+decimal(stat.instance().getBaseValue())));
        words.addAll(attached);
        return words;
    }

    private static final List<String> COLORS=List.of("白","橙","品红","淡蓝","黄","黄绿","粉","灰","淡灰","青","紫","蓝","棕","绿","红","黑");
    private static DyeColor color(String raw) {
        var name=raw.replaceFirst("色$","");
        int id=COLORS.indexOf(name);
        if (id>=0) return DyeColor.values()[id];
        for (var dye:DyeColor.values()) if (name.equalsIgnoreCase(dye.getName())) return dye;
        throw error("羊毛可写红、橙、黄、绿、青、蓝、紫、粉等颜色");
    }

    static EntityType<?> species(String raw) {
        var id=ResourceLocation.tryParse(StoryDictionary.exactId("生灵",raw));
        var type=id==null?null:BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type==null) throw error("找不到生物「"+raw+"」，可写模组ID");
        return type;
    }
    static LivingEntity fresh(ServerLevel level,EntityType<?> type,Vec3 pos,float yaw,float pitch) {
        var made=QuillPort.create(type,level,pos,yaw,pitch);
        if (!(made instanceof LivingEntity living) || living instanceof Player) throw error("这种实体不能作为新生物出现");
        return living;
    }
    static void introduce(ServerLevel level,List<? extends LivingEntity> made) {
        var accepted=new ArrayList<LivingEntity>();
        AuthorWorldLawManager.withAuthorSpawning(()->RealityLogLedger.withSuppressedRecording(()->{
            for (var living:made) {
                if (!level.addFreshEntity(living) || living.isRemoved()) {
                    accepted.forEach(LivingEntity::discard);
                    throw error("这个世界未能接纳新生物，保留原来的对象");
                }
                accepted.add(living);
            }
        }));
    }

    static Vec3 position(ServerLevel level,Vec3 original,String raw) {
        String[] axes=coords(raw);
        Vec3 pos=new Vec3(offset(axes[0],original.x),offset(axes[1],original.y),offset(axes[2],original.z));
        BlockPos block=BlockPos.containing(pos);
        if (level.isOutsideBuildHeight(block) || !level.getWorldBorder().isWithinBounds(block)) throw error("坐标越出了这个世界");
        return pos;
    }

    static LivingEntity find(ServerPlayer writer,Entity source,String text) {
        if (clear(text) || "停下".equals(text)) return null;
        if ("我".equals(text) || "执笔人".equals(text)) {
            if (source.level()!=writer.level()) throw error("执笔人与目标在不同维度");
            if (source==writer) throw error("请选另一个对象");
            return writer;
        }
        String name=text.strip().replaceFirst("^最近的?","");
        var nearby=source.level().getEntitiesOfClass(LivingEntity.class,source.getBoundingBox().inflate(REACH),
                e->e!=source && e.isAlive() && !e.isSpectator());
        nearby.sort(Comparator.comparingDouble(e->e.distanceToSqr(source)));
        for (var e:nearby) if (e.getUUID().toString().equals(name)
                || e.getName().getString().equalsIgnoreCase(name) || e.getScoreboardName().equalsIgnoreCase(name)) return e;
        for (var e:nearby) if ("玩家".equals(name)?e instanceof Player:
                "生物".equals(name) || BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals(StoryDictionary.exactId("生灵",name))) return e;
        throw error("附近找不到「"+name+"」，可写我、玩家名或最近的羊");
    }

    // Only an explicit life edit can enlarge the maximum. Ordinary healing and damage keep their rules.
    static void makeRoom(LivingEntity body, float health) {
        if (!Float.isFinite(health) || health<=body.getMaxHealth()) return;
        var max=body.getAttribute(Attributes.MAX_HEALTH);
        if (max!=null) QuillPort.writeBase(max,health);
    }

    static String write(ServerPlayer writer,LivingEntity original,Map<String,String> fields) {
        var body=revise(writer,original,fields);
        return body.getName().getString()+" · "+(body.isAlive()?decimal(body.getHealth())+" / "+decimal(body.getMaxHealth()):"寿尽");
    }
    static LivingEntity revise(ServerPlayer writer,LivingEntity original,Map<String,String> fields) {
        var level=(ServerLevel)original.level();
        var input=new LinkedHashMap<String,String>();
        for (var pair:fields.entrySet()) {
            String key=switch(pair.getKey()) {
                case "生命值","血量","血","hp","HP","当前生命","当前生命值","当前血量" -> "生命";
                case "大小","缩放","体型倍率","体型大小" -> "体型";
                case "跳跃","跳跃强度","跳跃力度" -> "跳跃力";
                case "方块距离","方块交互范围","方块触及距离" -> "方块交互距离";
                case "实体距离","实体交互范围","实体触及距离" -> "实体交互距离";
                case "触及距离","交互范围","手长" -> "交互距离";
                case "血量上限","最大生命","最大生命值","生命值上限" -> "生命上限";
                case "移动速度","移速" -> "速度"; case "攻击","伤害" -> "攻击力";
                case "防御","防御力" -> "护甲"; case "名称","称号" -> "名字";
                case "坐标","传送" -> "位置"; case "目标","攻击目标" -> "追逐";
                case "种类","生物","种族" -> "物种"; case "角色" -> "身份";
                case "药水","状态效果" -> "效果"; case "ai","智能" -> "AI";
                case "饱食度" -> "饥饿"; case "着火" -> "燃烧";
                default -> pair.getKey();
            };
            if (input.putIfAbsent(key,pair.getValue())!=null) throw error("「"+key+"」写了两遍");
        }
        String reach=input.remove("交互距离");
        if (reach!=null) {
            input.putIfAbsent("方块交互距离",reach);
            input.putIfAbsent("实体交互距离",reach);
        }
        String hp=input.remove("生命");
        if (hp!=null && hp.contains("/")) {
            int slash=hp.indexOf('/');
            if (input.putIfAbsent("生命上限",hp.substring(slash+1).strip())!=null) throw error("「生命上限」写了两遍");
            hp=hp.substring(0,slash).strip();
        }
        var type=input.containsKey("物种")?species(input.remove("物种")):original.getType();
        if (type!=original.getType() && original instanceof Player)
            throw error("玩家的物种由概念刀改变，笔可以改写玩家的属性和称号");
        LivingEntity body=type==original.getType()?original:fresh(level,type,original.position(),original.getYRot(),original.getXRot());
        List<Runnable> changes=new ArrayList<>();
        var stats=stats(body);
        boolean wasFull=body.getHealth()>=body.getMaxHealth();
        boolean writingMax=false;
        var specific=SceneCompat.entityEdit(body,input);
        for (var gear:GEAR.entrySet()) {
            String key=gear.getKey();
            var slot=gear.getValue();
            var sub=SceneMatter.takeNested(input,key);
            if (sub.isEmpty() && !input.containsKey(key)) continue;
            String replacement=input.remove(key);
            var current=body.getItemBySlot(slot);
            var next=SceneMatter.contents(writer,current,replacement,sub);
            changes.add(()->{
                body.setItemSlot(slot,next);
                if (body instanceof ServerPlayer player) {
                    player.getInventory().setChanged();
                    player.containerMenu.broadcastChanges();
                }
            });
        }
        var profile=AuthorEntityProfileManager.readProfile(body);
        String role=input.remove("身份"),label=input.remove("名字"),drops=input.remove("掉落"),shot=input.remove("投射物");
        if (role!=null || drops!=null || shot!=null || label!=null && (body instanceof Player || !profile.customTitle().isEmpty())) {
            if (!(body instanceof Mob) && (role!=null || drops!=null || shot!=null)) throw error("身份、掉落和投射物需要有对应行为的生物");
            String nextRole=role==null?profile.role():switch(role.toUpperCase(Locale.ROOT)) {
                case "友军","盟友","ALLY" -> "ALLY"; case "旁观","背景","BACKGROUND" -> "BACKGROUND";
                case "默认","原样","无","DEFAULT" -> "DEFAULT";
                default -> throw error("身份可写友军、旁观或原样");
            };
            String title=label==null?profile.customTitle():clear(label)?"":label;
            String loot=drops==null?profile.customDrops():clear(drops)?"":drops;
            String projectile=shot==null?profile.projectileOverride():clear(shot)?"":BuiltInRegistries.ENTITY_TYPE.getKey(species(shot)).toString();
            if (drops!=null && !loot.isEmpty()) for (var token:loot.split("[,、]"))
                if (AuthorEconomyManager.resolveStackFromText(token).isEmpty()) throw error("找不到掉落物「"+token+"」");
            changes.add(()->AuthorEntityProfileManager.applyProfile(body,nextRole,loot,projectile,profile.deathOutcome(),title,writer.getUUID()));
        }
        if (label!=null && !(body instanceof Player)) changes.add(()->{
            body.setCustomName(clear(label)?null:Component.literal(label));
            body.setCustomNameVisible(!clear(label));
        });
        for (var pair:input.entrySet()) {
            String key=pair.getKey(), value=pair.getValue();
            switch (key) {
                case "位置","动量","速度矢量","发光","无敌","静音","隐身","重力","无重力","燃烧" ->
                        changes.add(SceneObjects.physical(writer,body,key,value));
                case "善良模因","善良","马騳骉","苦闷马铃薯","伪人" -> {
                    var kind=switch(key) {
                        case "马騳骉" -> AnomalyLog.BADGE;
                        case "苦闷马铃薯" -> AnomalyLog.BITTER;
                        case "伪人" -> AnomalyLog.MIMIC;
                        default -> AnomalyLog.KINDNESS;
                    };
                    var state=kind.state(body);
                    if (state==null) throw error("这一位没有「"+key+"」的载体");
                    if (state.isFullyTransformed() && !AnomalyLog.canReviseFinalized()) throw error("当前世界关闭了完全异化改写");
                    int pct=clear(value)?0:integer(value.replaceFirst("[%％]$",""),0,100);
                    changes.add(()->{
                        kind.revise(level,body,state,pct);
                        if (pct==0) {
                            for (var row:RealityLogLedger.getEntriesSnapshot()) {
                                if (row.category()==RealityLogEntry.Category.ANOMALY && row.entityUuids().contains(body.getUUID())
                                        && AnomalyLog.kind(row)==kind) {
                                    row.setRedacted(true);
                                    row.setLocked(false);
                                }
                            }
                            ExternalRealityLogWatcher.markDirty();
                        } else RealityLogLedger.recordAnomalyEvent(level,body,kind.nameInLog,state.getStage(),state.getAlienationProgress());
                    });
                }
                case "定身","冻结","frozen" -> {
                    int ticks=value.matches("[0-9]+秒?")?20*integer(value.replace("秒",""),0,Integer.MAX_VALUE/20):flag(value)?120:0;
                    var cap=SeveredCapabilityProvider.get(body).orElse(null);
                    if (cap==null) throw error("这个对象不能定身");
                    changes.add(()->{
                        if (ticks>0) cap.extendTimeFreeze(ticks);
                        else {
                            cap.setTimeFreezeTicks(0);
                            WorldConceptHandler.detonateTimeStopBurst(level,body,cap);
                        }
                    });
                }
                case "AI" -> {
                    if (!(body instanceof Mob mob)) throw error("这一位没有可开关的 AI");
                    boolean enabled=flag(value);
                    changes.add(()->mob.setNoAi(!enabled));
                }
                case "羊毛","毛色","剪毛" -> {
                    if (!(body instanceof Sheep sheep)) throw error("这一位没有羊毛");
                    if ("剪毛".equals(key)) {
                        boolean cut=flag(value);
                        changes.add(()->sheep.setSheared(cut));
                    } else {
                        var color=color(value);
                        changes.add(()->sheep.setColor(color));
                    }
                }
                case "年龄" -> {
                    if (!(body instanceof AgeableMob ageable)) throw error("这种生物没有成长年龄");
                    int age=switch(value) {case "幼年","幼崽" -> -24000;case "成年" -> 0;default -> integer(value,-2147483647,2147483647);};
                    changes.add(()->ageable.setAge(age));
                }
                case "空气" -> {
                    int n=integer(value,0,Integer.MAX_VALUE);
                    changes.add(()->body.setAirSupply(n));
                }
                case "饥饿","经验等级" -> {
                    if (!(body instanceof Player player)) throw error("「"+key+"」只适用于玩家");
                    if (key.equals("饥饿")) {
                        int n=integer(value,0,20);
                        changes.add(()->player.getFoodData().setFoodLevel(n));
                    } else {
                        int n=integer(value,0,Integer.MAX_VALUE);
                        changes.add(()->player.giveExperienceLevels(n-player.experienceLevel));
                    }
                }
                case "追逐" -> {
                    if (!(body instanceof Mob mob)) throw error("需要能追逐目标的生物");
                    LivingEntity target=find(writer,original,value);
                    changes.add(()->{
                        mob.setTarget(target);
                        if (target==null) { mob.setLastHurtByMob(null); mob.getNavigation().stop(); }
                        else if (!mob.isNoAi()) mob.getNavigation().moveTo(target,1.1);
                    });
                }
                case "效果" -> {
                    if (clear(value)) changes.add(body::removeAllEffects);
                    else {
                        for (String token:value.split("[+、]")) {
                            String[] parts=token.strip().split("[,\\s]+");
                            if (parts.length<1 || parts.length>3) throw error("效果写成「速度 2 60」，依次为名称、等级和秒数");
                            int strength=parts.length>=2?integer(parts[1].replaceFirst("级$",""),0,256):1;
                            int ticks=parts.length<3?1200:parts[2].equals("永久")?-1:integer(parts[2].replaceFirst("秒$",""),1,Integer.MAX_VALUE/20)*20;
                            var effect=QuillPort.effect(parts[0],ticks,Math.max(0,strength-1));
                            if (strength==0) {
                                changes.add(()->body.removeEffect(effect.getEffect()));
                                continue;
                            }
                            if (!body.canBeAffected(effect)) throw error("这一位免疫「"+parts[0]+"」");
                            changes.add(()->body.forceAddEffect(effect,writer));
                        }
                    }
                }
                default -> {
                    Stat stat=stats.get(key);
                    if (stat==null) for (var entry:stats.values())
                        if (BuiltInRegistries.ATTRIBUTE.getKey(entry.kind()).toString().equals(key)) {stat=entry;break;}
                    if (stat==null) throw error("这一位没有「"+key+"」，滚轮可翻阅实际属性");
                    var attr=stat.instance();
                    if (attr==body.getAttribute(Attributes.MAX_HEALTH)) writingMax=true;
                    double lower=stat.kind() instanceof RangedAttribute r?r.getMinValue():-Double.MAX_VALUE;
                    double next=number(value,lower,Float.MAX_VALUE);
                    changes.add(()->QuillPort.writeBase(attr,next));
                }
            }
        }
        boolean full="满".equals(hp) || "回满".equals(hp);
        float health=hp==null || full?0:(float)number(hp,0,Float.MAX_VALUE);
        specific.run();
        if (body!=original) introduce(level,List.of(body));
        changes.forEach(Runnable::run);
        if (body!=original) original.discard();
        if (hp!=null) {
            if (!writingMax && !full) makeRoom(body,health);
            RealityLogRewriter.forceSetHealthOrKill(level,body,writer,full?body.getMaxHealth():health);
        } else if ((writingMax && wasFull) || body.getHealth()>body.getMaxHealth()) {
            body.setHealth(body.getMaxHealth());
        }
        return body;
    }
}
