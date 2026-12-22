package com.abovethememe.core.authorbrush;

import com.abovethememe.core.authorbrush.FutureBook.Event;
import com.abovethememe.core.authorbrush.FutureBook.Promise;
import com.abovethememe.core.authorbrush.FutureLine.Change;
import com.abovethememe.core.authorbrush.FutureLine.Condition;
import com.abovethememe.core.authorbrush.FutureLine.When;
import com.abovethememe.photo.Photos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

import static com.abovethememe.core.authorbrush.FutureLine.*;
import static com.abovethememe.core.authorbrush.InkSentence.error;
import static com.abovethememe.core.authorbrush.InkSentence.number;

/** Selectors refer to the person being written about, not whoever is holding a
 * particular item when the event happens. The result verbs reuse the field editor. */
final class FutureOutcomes {
    private FutureOutcomes() {}
    private static void pin(String value,Promise p,ServerPlayer writer,ServerPlayer subject,Promise previous) {
        if (!named(value)) return;
        UUID id=previous==null?null:previous.names.get(value);
        if (id==null) {
            String name=value.substring(1);
            if (name.equalsIgnoreCase(p.name)) id=p.actor;
            else if (name.equalsIgnoreCase(subject.getName().getString())) id=subject.getUUID();
            else if (name.equalsIgnoreCase(writer.getName().getString())) id=writer.getUUID();
            else {
                var player=writer.serverLevel().getServer().getPlayerList().getPlayerByName(name);
                if (player==null || !p.page(player)) throw error("落笔时找不到玩家「"+name+"」");
                id=player.getUUID();
            }
        }
        p.names.put(value,id);
    }
    static void validate(Promise p,ServerPlayer writer,ServerPlayer subject,Promise previous) {
        When when=p.rule.when();
        for (var test:p.rule.conditions()) {
            String value=test.value();
            switch (test.key()) {
                case "对方" -> {
                    if (!when.hasOther()) throw error("这次行动没有对方");
                    if (named(value)) pin(value,p,writer,subject,previous);
                    else if (!List.of("玩家","生物","我","他","执笔人","怪物").contains(value)) SceneBody.species(value);
                }
                case "投射物" -> {
                    if (when!=When.SHOOT && when!=When.CAST) throw error("投射物条件写在射箭或投掷时");
                    SceneBody.species(value);
                }
                case "伤害类型" -> {
                    if (!when.combat() && when!=When.KILL && when!=When.DEATH) throw error("伤害类型要写在战斗或死亡时");
                }
                case "手持","副手","物品" -> {
                    if (test.key().equals("物品") && !switch(when) {
                        case BREAK,PLACE,USE,EAT,THROW,PICK,CRAFT,TRADE -> true;
                        default -> false;
                    }) throw error("这次行动没有物品，可以改用「手持」");
                    if (!value.equals("空手") && !value.equals("无")) item(value);
                }
                case "天气" -> SceneLaws.weather(value,false);
                case "方块","脚下" -> {
                    if (test.key().equals("方块") && when!=When.BREAK && when!=When.PLACE)
                        throw error("方块条件写在挖掘或放置时，也可以改用「脚下」");
                    block(value);
                }
                case "伤害" -> {if (!when.combat()) throw error("伤害条件写在攻击或受伤时");}
                case "距离" -> {if (!when.hasOther()) throw error("这次行动没有可比较距离的对方");}
            }
        }
        for (Change action:p.rule.changes()) {
            String value=action.value();
            pin(action.who(),p,writer,subject,previous);
            switch(action.key()) {
                case "转身","交换双手","取消","同等伤害","寿尽","敲钟","烟花","石像","替身","开花","雷击","交换位置","回到此处" -> {
                    if (!value.isEmpty()) throw error("「"+action.key()+"」不需要填值");
                }
                case "替死" -> {if (action.who().equals(SELF)) throw error("要找另一位生灵替死");}
                case "改射" -> {
                    var level=subject.serverLevel();
                    if (!(QuillPort.create(SceneBody.species(value),level,subject.position(),0,0) instanceof Projectile))
                        throw error("「"+value+"」不能作为投射物");
                }
                case "改成" -> block(value);
                case "转移伤害" -> {}
                case "看向" -> {
                    pin(value,p,writer,subject,previous);
                    if (value.equals(action.who())) throw error("写一个不同的注视对象");
                }
                case "伤害倍率","治疗","伤害" -> number(value,0,Float.MAX_VALUE);
                case "填箱","获得","掉落" -> contents(subject.serverLevel(),subject,value);
                case "召唤" -> {
                    var type=SceneBody.species(value);
                    if (type==EntityType.PLAYER || type.getCategory()==MobCategory.MISC) throw error("请写能出现的生物");
                }
                case "天气","时间" -> {
                    if (!p.print.isEmpty()) throw error("相片里的时空由快门决定");
                    if (action.key().equals("天气")) SceneLaws.weather(value,false);
                    else InkSentence.time(value);
                }
                default -> {
                    // Build a dry edit. Unknown fields and item/effect ids fail on pen-down,
                    // before replacing any previous sentence.
                    if (value.isBlank()) throw error("不认识「"+action.key()+"」，可写「体型=2」或「效果=速度 2 10」");
                    if (action.key().equals("追逐") || action.key().startsWith("数据."))
                        throw error("这种修改需要对准实际生灵落笔");
                    LivingEntity sample=subject;
                    if ((action.who().equals(MOB) || action.who().equals(OTHER)) &&
                            Set.of("AI","羊毛","毛色","剪毛","年龄","身份","物种","投射物").contains(action.key())) {
                        // Validate mob-only expressions without writing anything to the player.
                        sample=SceneBody.fresh(subject.serverLevel(),EntityType.SHEEP,subject.position(),0,0);
                    }
                    SceneBody.prepare(writer,sample,Map.of(action.key(),value));
                }
            }
        }
    }
    private static BlockState block(String value) {
        var key=ResourceLocation.tryParse(StoryDictionary.exactId("方块",value));
        if (key==null || !BuiltInRegistries.BLOCK.containsKey(key)) throw error("找不到方块「"+value+"」");
        return BuiltInRegistries.BLOCK.getOptional(key).orElseThrow().defaultBlockState();
    }
    private static ItemStack contents(ServerLevel level,LivingEntity at,String value) {
        // A creature in a slot uses the same portable body as the concept knife.
        // It has no UUID and never joins the level while we are writing the line.
        if (value.equals("鸡") || value.startsWith("生物:") || value.startsWith("生物：")) {
            String name=value.equals("鸡")?value:value.substring(3);
            var creature=SceneBody.fresh(level,SceneBody.species(name),at.position(),0,0);
            return com.abovethememe.item.MinedEntityBlockItem.createFromEntity(creature,"minecraft:stone");
        }
        return item(value);
    }
    private static ItemStack item(String text) {
        var stack=InkSentence.amount(text,1,Integer.MAX_VALUE);
        var key=ResourceLocation.tryParse(StoryDictionary.exactId("物品",stack.name()));
        var type=key==null?null:BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        if (type==null || type==Items.AIR) throw error("找不到物品「"+text+"」，也可以写物品 ID");
        var result=type.getDefaultInstance();
        if (stack.count()>result.getMaxStackSize()) throw error("单份最多 "+result.getMaxStackSize()+" 个");
        result.setCount(stack.count());
        return result;
    }
    private static boolean holds(ItemStack stack,String value) {
        if (value.equals("空手") || value.equals("无")) return stack.isEmpty();
        return stack.is(item(value).getItem());
    }
    private static boolean other(Promise p,LivingEntity b,String value) {
        if (b==null) return false;
        return switch(value) {
            case AUTHOR,"执笔人" -> p.writer.equals(b.getUUID());
            case SELF -> p.actor.equals(b.getUUID());
            case "玩家" -> b instanceof ServerPlayer;
            case "生物" -> !(b instanceof Player);
            case "怪物" -> b.getType().getCategory()==MobCategory.MONSTER;
            default -> named(value)?b.getUUID().equals(p.names.get(value)):b.getType()==SceneBody.species(value);
        };
    }
    static boolean matches(Promise p,Event e) {
        for (var test:p.rule.conditions()) if (!test(p,e,test)) return false;
        return true;
    }
    private static boolean test(Promise p,Event e,Condition condition) {
        var player=e.player;
        var sl=player.serverLevel();
        String key=condition.key(),op=condition.op(),value=condition.value();
        boolean night=Math.floorMod(sl.getDayTime(),24000L)>=13000;
        boolean yes=switch(key) {
            case "夜晚","夜间","晚上","黑夜" -> night;
            case "白天" -> !night;
            case "雨天","下雨" -> sl.isRaining();
            case "晴天" -> !sl.isRaining();
            case "雷暴" -> sl.isThundering();
            case "水中" -> player.isInWater();
            case "潜行" -> player.isShiftKeyDown();
            case "疾跑" -> player.isSprinting();
            case "着火" -> player.isOnFire();
            case "空手" -> player.getMainHandItem().isEmpty();
            case "满血" -> player.getHealth()>=player.getMaxHealth();
            case "手持" -> holds(player.getMainHandItem(),value);
            case "副手" -> holds(player.getOffhandItem(),value);
            case "物品" -> holds(e.item,value);
            case "投射物" -> e.shot!=null && e.shot.getType()==SceneBody.species(value);
            case "对方" -> other(p,e.other,value);
            case "伤害类型" -> e.cause.equals(value);
            case "维度" -> sl.dimension().location().toString().equals(switch(value) {
                case "下界","地狱" -> "minecraft:the_nether"; case "末地" -> "minecraft:the_end";
                case "主世界" -> "minecraft:overworld"; default -> value;
            });
            case "方块","脚下" -> {
                var block=key.equals("脚下")?sl.getBlockState(player.blockPosition().below()):e.block;
                yield block!=null && BuiltInRegistries.BLOCK.getKey(block.getBlock()).equals(
                        ResourceLocation.tryParse(StoryDictionary.exactId("方块",value)));
            }
            case "天气" -> SceneLaws.weather(value,false).equals(sl.isThundering()?"THUNDER":sl.isRaining()?"RAIN":"CLEAR");
            default -> {
                double n=switch(key) {
                    case "生命" -> player.getHealth(); case "伤害" -> e.amount;
                    case "等级" -> player.experienceLevel; case "高度" -> player.getY();
                    case "饥饿" -> player.getFoodData().getFoodLevel();
                    case "距离" -> e.other==null?Double.NaN:player.distanceTo(e.other);
                    default -> throw error("无法核对这个条件");
                };
                yield Double.isFinite(n) && compare(n,op.equals("!=")?"=":op,Double.parseDouble(value));
            }
        };
        return yes!=op.equals("!=");
    }

    private static LivingEntity recipient(Promise p,Event event,String who) {
        var player=event.player;
        var sl=player.serverLevel();
        LivingEntity target=switch(who) {
            case SELF -> player;
            case OTHER -> event.other;
            case AUTHOR -> p.writer.equals(player.getUUID())?player:
                    event.other!=null && p.writer.equals(event.other.getUUID())?event.other:sl.getServer().getPlayerList().getPlayer(p.writer);
            case MOB,PLAYER -> sl.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(16),
                    b->b!=player && b.isAlive() && !b.isSpectator() && !(b instanceof net.minecraft.world.entity.decoration.ArmorStand)
                            && !(b instanceof com.abovethememe.entity.InkFigure)
                            && (b instanceof Player)==PLAYER.equals(who) && b.distanceToSqr(player)<=256)
                    .stream().min(Comparator.<LivingEntity>comparingDouble(b->b.distanceToSqr(player))
                            .thenComparing(Entity::getUUID)).orElse(null);
            default -> {
                UUID id=p.names.get(who);
                yield id==null?null:id.equals(player.getUUID())?player:
                        event.other!=null && id.equals(event.other.getUUID())?event.other:sl.getServer().getPlayerList().getPlayer(id);
            }
        };
        if (target==null || target.isRemoved() || target instanceof ServerPlayer online && !p.page(online)
                || target.level().dimension()==Photos.STUDIO && !p.print.equals(Photos.pageAt(target.blockPosition())))
            throw error("没有找到「"+who+"」");
        return target;
    }
    private static void wound(ServerLevel sl,LivingEntity body,ServerPlayer author,float amount) {
        if (amount>0) RealityLogRewriter.forceSetHealthOrKill(sl,body,author,body.getHealth()-amount);
    }
    static void apply(Promise p,Event e) {
        var changes=new ArrayList<Runnable>();
        var people=new HashMap<String,LivingEntity>();
        for (Change action:p.rule.changes()) {
            var body=people.computeIfAbsent(action.who(),who->recipient(p,e,who));
            changes.add(prepare(p,e,body,action));
        }
        for (var change:changes) change.run();
    }
    private static Runnable prepare(Promise p,Event e,LivingEntity body,Change action) {
        ServerPlayer player=e.player;
        ServerLevel sl=(ServerLevel)body.level();
        var author=sl.getServer().getPlayerList().getPlayer(p.writer);
        String value=action.value();
        BlockPos pos=body.blockPosition();
        return switch(action.key()) {
            case "取消" -> ()->e.cancel=true;
            case "交换双手" -> ()->{
                var primary=body.getMainHandItem();
                var spare=body.getOffhandItem();
                body.setItemSlot(EquipmentSlot.MAINHAND,spare);
                body.setItemSlot(EquipmentSlot.OFFHAND,primary);
                if (body instanceof ServerPlayer online) {
                    online.getInventory().setChanged();
                    online.containerMenu.broadcastChanges();
                }
            };
            case "转身","看向" -> {
                LivingEntity look=action.key().equals("看向")?recipient(p,e,value):null;
                if (look!=null && (look==body || look.level()!=sl)) throw error("望不见这一位");
                yield ()->{
                    float yaw=body.getYRot()+180, pitch=body.getXRot();
                    if (look!=null) {
                        var d=look.getEyePosition().subtract(body.getEyePosition());
                        yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
                        pitch=(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance()));
                    }
                    if (body instanceof ServerPlayer online)
                        online.connection.teleport(body.getX(),body.getY(),body.getZ(),yaw,pitch);
                    else {body.setYRot(yaw);body.setXRot(pitch);}
                    body.setYBodyRot(yaw);
                    body.setYHeadRot(yaw);
                };
            }
            case "改射" -> {
                var shot=e.shot;
                if (shot==null || shot.level()!=sl || !(QuillPort.create(SceneBody.species(value),sl,shot.position(),
                        shot.getYRot(),shot.getXRot()) instanceof Projectile next)) throw error("这一发没有改成投射物");
                next.setOwner(player);
                next.setDeltaMovement(shot.getDeltaMovement());
                yield ()->{
                    if (!sl.addFreshEntity(next)) throw error("这一发没有射出去");
                    e.cancel=true;
                };
            }
            case "改成" -> {
                if (e.at==null || player.level()!=sl || !sl.getBlockState(e.at).is(e.block.getBlock())
                        || !SceneWriting.editable(sl,e.at)) throw error("方块已经改变");
                var state=block(value);
                yield ()->{
                    if (!sl.getBlockState(e.at).equals(state) && !sl.setBlockAndUpdate(e.at,state)) throw error("没有改成这个方块");
                    // Stop the pending break. Allow a placement to commit its inventory change.
                    if (e.when==When.BREAK) e.cancel=true;
                };
            }
            case "伤害倍率" -> {
                double ratio=number(value,0,Float.MAX_VALUE);
                yield ()->e.amount=(float)Math.min(Float.MAX_VALUE,e.amount*ratio);
            }
            case "同等伤害" -> {
                if (!body.isAlive()) throw error("承伤者不在场");
                float damage=e.amount;
                yield ()->wound(sl,body,author,damage);
            }
            case "转移伤害" -> {
                if (!body.isAlive() || body==(e.when==When.HURT?player:e.other)) throw error("需要另一个承伤者");
                yield ()->{ wound(sl,body,author,e.amount); e.cancel=true; };
            }
            case "替死" -> {
                if (body==player || !body.isAlive()) throw error("没有可替死的生灵");
                yield ()->{
                    RealityLogRewriter.forceSetHealthOrKill(sl,body,author,0);
                    if (!body.isAlive()) e.cancel=true;
                    else throw error("替身仍然活着");
                };
            }
            case "治疗" -> {
                float hp=(float)number(value,0,Float.MAX_VALUE);
                yield ()->body.heal(hp);
            }
            case "伤害","寿尽" -> {
                float hp=action.key().equals("寿尽")?Float.MAX_VALUE:(float)number(value,0,Float.MAX_VALUE);
                yield ()->wound(sl,body,author,hp);
            }
            case "烟花" -> ()->{
                sl.sendParticles(ParticleTypes.FIREWORK,body.getX(),body.getY()+3,body.getZ(),88,.12,.12,.12,.32);
                sl.playSound(null,pos.above(3),SoundEvents.FIREWORK_ROCKET_BLAST,SoundSource.PLAYERS,1,.95f);
            };
            case "敲钟" -> {
                if (!(body instanceof ServerPlayer at)) throw error("需要在玩家附近找一口钟");
                var bells=InkBells.nearby(at);
                if (bells.isEmpty()) throw error("附近还没有钟");
                yield ()->InkBells.ring(at,sl,bells.get(0));
            }
            case "开花" -> {
                var at=BlockPos.betweenClosedStream(pos.offset(-2,-1,-2),pos.offset(2,1,2))
                        .filter(b->SceneWriting.editable(sl,b) && sl.getBlockState(b).isAir() && Blocks.POPPY.defaultBlockState().canSurvive(sl,b))
                        .map(BlockPos::immutable).min(Comparator.comparingDouble(pos::distSqr)).orElseThrow(()->error("附近没有能开花的空地"));
                yield ()->sl.setBlockAndUpdate(at,Blocks.POPPY.defaultBlockState());
            }
            case "雷击" -> {
                var bolt=QuillPort.create(EntityType.LIGHTNING_BOLT,sl,body.position(),0,0);
                if (bolt==null) throw error("未能唤来闪电");
                yield ()->sl.addFreshEntity(bolt);
            }
            case "石像","替身" -> {
                if (!(body instanceof ServerPlayer source)) throw error("需要一位玩家来留影");
                yield ()->com.abovethememe.entity.InkFigure.leave(source,action.key().equals("石像"));
            }
            case "获得","掉落" -> {
                var stack=contents(sl,body,value);
                boolean give=action.key().equals("获得");
                if (give && !(body instanceof ServerPlayer)) throw error("要由玩家接收物品");
                yield ()->{
                    if (give) {
                        var to=(ServerPlayer)body;
                        to.getInventory().add(stack);
                        to.containerMenu.broadcastChanges();
                    }
                    if (!stack.isEmpty()) sl.addFreshEntity(new ItemEntity(sl,body.getX(),body.getY()+.25,body.getZ(),stack));
                };
            }
            case "填箱" -> {
                if (!(e.menu instanceof ChestMenu menu)) throw error("不是可装入物品的箱子");
                var box=menu.getContainer();
                var stack=contents(sl,body,value);
                List<Integer> empty=new ArrayList<>();
                for (int i=0;i<box.getContainerSize();i++)
                    if (box.getItem(i).isEmpty() && box.canPlaceItem(i,stack)) empty.add(i);
                if (empty.isEmpty()) throw error("这只箱子没有空格");
                yield ()->{
                    for (int i:empty) if (box.getItem(i).isEmpty()) box.setItem(i,stack.copy());
                    box.setChanged();
                    menu.broadcastChanges();
                };
            }
            case "召唤" -> {
                var creature=SceneBody.fresh(sl,SceneBody.species(value),body.position(),body.getYRot(),0);
                yield ()->SceneBody.introduce(sl,List.of(creature));
            }
            case "天气","时间" -> {
                if (!p.print.isEmpty()) throw error("相片里的时空由快门决定");
                yield ()->SceneLaws.write(player,Map.of(action.key(),value));
            }
            case "交换位置" -> {
                LivingEntity other=body==player?recipient(p,e,AUTHOR):player;
                if (other==body || other.level()!=sl || !other.isAlive() || !body.isAlive()) throw error("需要同一维度里的另一个人");
                var a=other.position();var b=body.position();
                yield ()->{body.teleportTo(a.x,a.y,a.z);other.teleportTo(b.x,b.y,b.z);};
            }
            case "回到此处" -> {
                if (!sl.dimension().location().toString().equals(p.world) || !SceneWriting.editable(sl,p.here)
                        || sl.dimension()==Photos.STUDIO && !p.print.equals(Photos.pageAt(p.here))) throw error("原来那一处还没有加载");
                yield ()->body.teleportTo(p.here.getX()+.5,p.here.getY(),p.here.getZ()+.5);
            }
            default -> {
                var commit=SceneBody.prepare(author!=null?author:player,body,Map.of(action.key(),value));
                yield ()->commit.get();
            }
        };
    }
}
