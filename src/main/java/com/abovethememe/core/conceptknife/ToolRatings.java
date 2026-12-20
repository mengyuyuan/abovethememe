package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Keep one detachable ticket for each native tool or equipment rule. The original
 * speed and drops keys are also used by existing saves and papers. */
public final class ToolRatings implements RuleLayer {
    static final String PREFIX="tool_rating:";
    // Each cut marker travels inside the existing item_power snapshot.
    enum Part {
        SPEED("speed","above$speedCut","挖掘速度","按目标方块计算挖掘速度。保留原件采集资格、耐久和其他能力。"),
        DROPS("drops","above$harvestCut","采集资格","判断工具能否采出需要合适工具的方块。速度、时运和精准采集留在原件。"),
        STRIP("axe_strip","原木去皮","右键可去皮的木材，保留纹理方向。"),
        SCRAPE("axe_scrape","铜块除锈","右键氧化的铜，每次去掉一层氧化。"),
        WAX("axe_wax_off","铜块去蜡","右键涂蜡的铜，保留原有氧化程度。"),
        PATH("shovel_flatten","铲出土径","右键可铺路的地面，上方需要留空。"),
        TILL("till","锄地","右键可耕地面，按目标方块的规则翻土。"),
        SNOW("snow_walk","踏行细雪","在细雪表面行走，仍可能受冻。"),
        WARMTH("warmth","防冻","免于冻结，仍可能陷进细雪。"),
        PIGLINS("piglin_neutral","猪灵中立","猪灵将穿戴者视作穿着金甲，主动挑衅仍会激怒它们。"),
        MASK("ender_mask","末影人面具","直视末影人时按原面具的条件遮挡视线。"),
        HIT_BLINK("hit_blink","命中传送","单独切走命中时攻击者或受击者的传送。"),
        USE_BLINK("use_blink","右键传送","只切本次操作的传送，其他消耗和效果留在原物。"),
        HOLD_BLINK("hold_blink","持续传送","按发生传送的时刻分波。"),
        RELEASE_BLINK("release_blink","松手传送","只取松手时的传送，保留原有蓄力。"),
        FINISH_BLINK("finish_blink","食用传送","只取食用者的传送，保留食物的营养和冷却。"),
        SHOT_BLINK("shot_blink","弹体传送","只取离手后发生的传送。已飞出的弹体保持原状。"),
        HIT_WEAR("hit_wear","命中磨损","只取命中时工具自身的耐久消耗。"),
        USE_WEAR("use_wear","右键磨损","只取本次操作的耐久消耗，保留原动作。"),
        HOLD_WEAR("hold_wear","持续磨损","按发生磨损的时刻分波。"),
        RELEASE_WEAR("release_wear","松手磨损","只取松开时的磨损，保留蓄力和弹药消耗。"),
        FINISH_WEAR("finish_wear","食用磨损","只取吃完时发生的耐久消耗。"),
        HIT_COOLDOWN("hit_cooldown","命中冷却","仅拆下命中时原物品给自己施加的冷却。"),
        USE_COOLDOWN("use_cooldown","右键冷却","只切走这次操作施加的同类物品冷却。"),
        HOLD_COOLDOWN("hold_cooldown","持续冷却","按实际施加冷却的时刻分波。"),
        RELEASE_COOLDOWN("release_cooldown","松手冷却","拆掉松开时的冷却，保留蓄力和原物消耗。"),
        FINISH_COOLDOWN("finish_cooldown","食用冷却","只取吃完后的冷却，保留食物的其他效果。"),
        SHOT_COOLDOWN("shot_cooldown","弹体冷却","弹体在飞行或回收时施加的物品冷却。"),
        FINISH_DAMAGE("finish_damage","食用伤害","只拆吃完后直接造成的伤害，营养和药效另算。"),
        FINISH_HEAL("finish_heal","食用治疗","吃完后直接恢复生命，食物的营养和状态另算。"),
        FINISH_FIRE("finish_fire","食用点燃","吃完后点燃食用者，保留其他食用效果。"),
        FINISH_STATUS("finish_status","食用状态","只取走吃完时实际获得的这一种状态。"),
        FINISH_SPAWN("finish_spawn","食用召唤","只取走吃完时出现的这一种实体。"),
        FINISH_SOUND("finish_sound","食用音效","只取走吃完时播放的这一种声音。"),
        FINISH_PARTICLE("finish_particle","食用粒子","只取走吃完时产生的这一种粒子。"),
        SHOT_SOUND("shot_sound","弹体音效","只取这一种音效，保留原来的伤害和粒子。"),
        SHOT_PARTICLE("shot_particle","弹体粒子","只取这一种粒子，保留原来的伤害和音效。"),
        SHOT_HEAL("shot_heal","弹体治疗","只取弹体命中、药水溅射或持续区域直接恢复的生命。"),
        SHOT_DAMAGE("shot_damage","弹体伤害","只取这种弹体命中时造成的这一类伤害。"),
        SHOT_STATUS("shot_status","弹体状态","只取这种弹体命中时实际施加的这一种状态。"),
        SHOT_FIRE("shot_fire","弹体点燃","只取这种弹体命中时的点燃。"),
        SHOT_PUSH("shot_push","弹体击退","只取这种弹体命中后单独施加的击退。"),
        USE_HEAL("use_heal","右键治疗","只取按下时直接恢复的生命。"),
        HOLD_HEAL("hold_heal","持续治疗","按住时分波治疗，可取整段或单独一波。"),
        RELEASE_HEAL("release_heal","松手治疗","只取指定蓄力时长的直接治疗。"),
        USE_DAMAGE("use_damage","右键伤害","只取按下时直接造成的这一类伤害。"),
        HOLD_DAMAGE("hold_damage","持续伤害","只取按住期间直接造成的这一类伤害。"),
        RELEASE_DAMAGE("release_damage","松手伤害","只取松手时直接造成的这一类伤害。"),
        USE_FIRE("use_fire","右键点燃","只取按下时的点燃。"),
        HOLD_FIRE("hold_fire","持续点燃","只取按住期间的点燃。"),
        RELEASE_FIRE("release_fire","松手点燃","只取松手时的点燃。"),
        USE_PUSH("use_push","右键击退","只取按下时单独施加的击退。"),
        HOLD_PUSH("hold_push","持续击退","只取按住期间单独施加的击退。"),
        RELEASE_PUSH("release_push","松手击退","只取松手时单独施加的击退。"),
        USE_STATUS("use_status","右键状态","只取按下时施加的这一种状态。"),
        HOLD_STATUS("hold_status","持续状态","只取按住期间施加的这一种状态。"),
        RELEASE_STATUS("release_status","松手状态","只取松手时施加的这一种状态。"),
        HOLD_MOTION("hold_motion","持续位移","只取按住时使用者的这一段运动。"),
        HOLD_SHOT("hold_shot","持续发射","只取按住时发射的这一种弹体。"),
        HOLD_SOUND("hold_sound","持续音效","只取按住时的这一种声音。"),
        HOLD_PARTICLE("hold_particle","持续粒子","只取按住时的这一种粒子。"),
        USE_MOTION("use_motion","右键位移","只取按下时实测到的这一段运动。"),
        RELEASE_MOTION("release_motion","松手位移","只取松手时实测到的这一段运动。"),
        USE_SHOT("use_shot","右键发射","只发射这一种投射物。"),
        USE_SOUND("use_sound","右键音效","只播放这一种施法声。"),
        USE_PARTICLE("use_particle","右键粒子","只显示这一种施法粒子。"),
        RELEASE_SHOT("release_shot","松手发射","只发射蓄力结束时的这一种投射物。"),
        RELEASE_SOUND("release_sound","松手音效","只播放松手时的这一种声音。"),
        RELEASE_PARTICLE("release_particle","松手粒子","只显示松手时的这一种粒子。"),
        HIT("on_hit","命中效果","取走剩余命中效果和随之发生的损耗。用原件实际命中后，能逐项取走声音、粒子、状态、点燃、击退、治疗、位移和召唤。"),
        SPAWN("hit_spawn","命中召唤","取走一种命中时生成的攻击实体，保留其他召唤和普通攻击。"),
        MOTION("hit_motion","命中位移","按命中时的实测速度分开取走竖直或水平方向的运动。"),
        SOUND("hit_sound","命中音效","仅转移这一种命中音效，原件保留其他声音和实效。"),
        PARTICLE("hit_particle","命中粒子","按当前命中位置与方向重放这一种粒子，不附带伤害。"),
        STATUS("hit_status","命中状态","只转移这一种状态，其他状态和击退留在原处。"),
        SWEEP_PUSH("sweep_push","范围击退","只取命中后施加给周围目标的推力。"),
        HIT_DAMAGE("hit_damage","命中追加伤害","只拆物品在近战命中后额外造成的这一类伤害，保留普通攻击。"),
        HEAL("hit_heal","命中治疗","按近战命中时的实测值，保留受击者和攻击者的区别。"),
        IGNITE("hit_fire","命中点燃","按实测时长点燃目标，保留目标自身的防火判定。"),
        KNOCKBACK("hit_push","命中击退","保留原力度和相对方向，按当前使用者和目标重新计算。");

        final String name, prefix, field, title, description;
        Part(String name,String title,String description) {
            this(name,"above$cut_"+name,title,description);
        }
        Part(String name,String field,String title,String description) {
            this.name=name;
            prefix=name+"/";
            this.field=field;
            this.title=title;
            this.description=description;
        }
        boolean media() { return this==SOUND || this==PARTICLE; }
        Part channel() {
            return switch (this) {
                case USE_MOTION, HOLD_MOTION, RELEASE_MOTION -> MOTION;
                case FINISH_FIRE -> IGNITE;
                case HIT_BLINK, HOLD_BLINK, RELEASE_BLINK, FINISH_BLINK, SHOT_BLINK -> USE_BLINK;
                case HIT_WEAR, HOLD_WEAR, RELEASE_WEAR, FINISH_WEAR -> USE_WEAR;
                case HIT_COOLDOWN, HOLD_COOLDOWN, RELEASE_COOLDOWN, FINISH_COOLDOWN, SHOT_COOLDOWN -> USE_COOLDOWN;
                case FINISH_HEAL, USE_HEAL, HOLD_HEAL, RELEASE_HEAL, SHOT_HEAL -> HEAL;
                // Use-phase impacts are grouped by participant. Old melee
                // and meal sheets keep their ungrouped payload and UUID.
                case HIT_DAMAGE, FINISH_DAMAGE, HOLD_DAMAGE, RELEASE_DAMAGE, SHOT_DAMAGE -> USE_DAMAGE;
                case HOLD_FIRE, RELEASE_FIRE, SHOT_FIRE -> USE_FIRE;
                case SWEEP_PUSH, HOLD_PUSH, RELEASE_PUSH, SHOT_PUSH -> USE_PUSH;
                case FINISH_STATUS, USE_STATUS, HOLD_STATUS, RELEASE_STATUS, SHOT_STATUS -> STATUS;
                case FINISH_SPAWN, USE_SHOT, HOLD_SHOT, RELEASE_SHOT -> SPAWN;
                case FINISH_SOUND, USE_SOUND, HOLD_SOUND, RELEASE_SOUND, SHOT_SOUND -> SOUND;
                case FINISH_PARTICLE, USE_PARTICLE, HOLD_PARTICLE, RELEASE_PARTICLE, SHOT_PARTICLE -> PARTICLE;
                default -> this;
            };
        }
        boolean impact() {
            return switch (channel()) {
                case USE_DAMAGE, USE_FIRE, USE_PUSH, HEAL -> true;
                default -> false;
            };
        }
        boolean launch() { return this==USE_SHOT || this==HOLD_SHOT || this==RELEASE_SHOT; }
        boolean flight() { return name.startsWith("shot_"); }
        boolean flightMedia() { return this==SHOT_SOUND || this==SHOT_PARTICLE; }
        boolean aimed() { return impact() || this==USE_STATUS || this==HOLD_STATUS || this==RELEASE_STATUS || this==SHOT_STATUS; }
        boolean activeUse() {
            return this!=HIT_BLINK && this!=HIT_WEAR && this!=HIT_COOLDOWN && this!=HIT_DAMAGE && this!=SWEEP_PUSH && (channel()!=this || this==USE_BLINK || this==USE_WEAR || this==USE_COOLDOWN
                    || this==USE_DAMAGE || this==USE_PUSH || this==USE_FIRE);
        }
        boolean meal() { return name.startsWith("finish_"); }
        boolean continuous() { return name.startsWith("hold_"); }
        boolean contact() { return activeUse() && (channel()==USE_BLINK || channel()==USE_WEAR || channel()==USE_COOLDOWN || aimed() || meal() || flightMedia() || channel()==MOTION); }
        boolean press() { return name.startsWith("use_"); }
        boolean release() { return name.startsWith("release_"); }
        boolean grouped() {
            var kind=channel();
            return kind==USE_BLINK || kind==USE_WEAR || kind==USE_COOLDOWN || kind==STATUS || kind==SPAWN || kind==MOTION || kind.media() || impact();
        }
        boolean sampled() { return activeUse() || this==IGNITE || this==KNOCKBACK || grouped(); }
        boolean hitPart() { return !activeUse() && sampled(); }
        String slot(CompoundTag source) {
            if (!grouped()) return "";
            var rows=HitEffects.read(source);
            if (activeUse() || impact() || this==HIT_BLINK || this==HIT_WEAR || this==HIT_COOLDOWN) {
                String id=switch (channel()) {
                    case USE_BLINK -> BlinkTransfer.slot(rows);
                    case USE_WEAR -> WearTransfer.slot(rows);
                    case USE_COOLDOWN -> CooldownTransfer.slot(rows);
                    case SPAWN -> HitSpawns.slot(rows);
                    case MOTION -> HitMotion.slot(rows);
                    case STATUS -> HitStatuses.slot(rows);
                    case USE_DAMAGE, USE_FIRE, USE_PUSH, HEAL -> UseImpact.slot(channel(),rows);
                    default -> HitMedia.slot(rows);
                };
                return press() || release() || continuous() || flight() ? id+ReleaseSamples.selected(rows) : id;
            }
            if (this==SPAWN) return HitSpawns.slot(rows);
            if (this==MOTION) return HitMotion.slot(rows);
            return media() ? HitMedia.slot(rows) : HitStatuses.slot(rows);
        }
        String label(String slot) {
            if (press() && UseEmissions.click(ReleaseSamples.suffix(slot))) {
                String action=label(ReleaseSamples.id(slot)).replaceFirst("^右键( · )?","");
                return UseEmissions.stage(ReleaseSamples.suffix(slot))+" · "+action;
            }
            if (this==SWEEP_PUSH) return title+" · 周围目标";
            if (this==FINISH_DAMAGE) return title+" · 食用者 · "+slot.substring(slot.indexOf('/')+1);
            if (this==HIT_DAMAGE) return title+" · "+(slot.startsWith("user/") ? "攻击者"
                    : slot.startsWith("nearby/") ? "周围目标" : "受击者")+" · "+slot.substring(slot.indexOf('/')+1);
            if (this==FINISH_HEAL) return title;
            if (this==HEAL) return title+(slot.startsWith("user/") ? " · 攻击者" : " · 受击者");
            if (channel()==USE_BLINK) {
                String stage=flight() ? FlightImpact.title(title,slot) : title;
                if (release()) stage+=" · "+ReleaseSamples.title(slot);
                if (continuous() && HeldWaves.tick(slot)>=0) stage="第 "+HeldWaves.tick(slot)+" 刻 · "+stage;
                return stage+" · "+BlinkTransfer.title(ReleaseSamples.id(slot));
            }
            if (channel()==USE_WEAR) {
                if (release()) return title+" · "+ReleaseSamples.title(slot);
                if (continuous() && HeldWaves.tick(slot)>=0) return "第 "+HeldWaves.tick(slot)+" 刻 · "+title;
                return title;
            }
            if (this==SHOT_COOLDOWN) return FlightImpact.title(title,slot);
            if (flightMedia()) return FlightImpact.title(title,slot)+" · "+ReleaseSamples.id(slot);
            if (aimed()) {
                String stage=flight() ? FlightImpact.title(title,slot) : title;
                if (release()) stage+=" · "+ReleaseSamples.title(slot);
                if (continuous() && HeldWaves.tick(slot)>=0) stage="第 "+HeldWaves.tick(slot)+" 刻 · "+title;
                String participant=ReleaseSamples.id(slot);
                return stage+" · "+(impact() ? UseImpact.title(channel(),participant) : HitStatuses.title(participant));
            }
            if (channel()==SPAWN && activeUse() && this!=FINISH_SPAWN) {
                String stage=release() ? title+" · "+ReleaseSamples.title(slot) : title;
                if (continuous() && HeldWaves.tick(slot)>=0) stage="第 "+HeldWaves.tick(slot)+" 刻 · "+stage;
                return stage+" · "+HitSpawns.name(ReleaseSamples.id(slot));
            }
            if (continuous() && HeldWaves.tick(slot)>=0) {
                var id=ReleaseSamples.id(slot);
                var action=channel()==MOTION ? HitMotion.actionTitle(id) : title+" · "+id.substring(id.indexOf(':')+1);
                return "第 "+HeldWaves.tick(slot)+" 刻 · "+action;
            }
            if (activeUse() && channel()==MOTION)
                return (release() ? "松手 · "+ReleaseSamples.title(slot) : continuous() ? "按住" : "右键")+" · "
                        +HitMotion.actionTitle(ReleaseSamples.id(slot));
            if (this==FINISH_FIRE) return title;
            if (this==FINISH_STATUS) return title+" · ["+slot.substring(slot.indexOf('/')+1)+"]";
            if (this==FINISH_SPAWN) return "食用"+HitSpawns.title(slot);
            if (release()) return title+" · "+ReleaseSamples.title(slot)+" · "+ReleaseSamples.id(slot).substring(slot.indexOf(':')+1);
            if (activeUse()) return title+" · "+ReleaseSamples.id(slot).substring(slot.indexOf(':')+1);
            if (this==SPAWN) return HitSpawns.title(slot);
            if (this==MOTION) return HitMotion.title(slot);
            if (this==STATUS) return HitStatuses.title(slot);
            if (media()) return (this==SOUND ? "音效" : "粒子")+" · "+slot.substring(slot.indexOf(':')+1);
            return title;
        }
        boolean wearable() {
            return this==SNOW || this==WARMTH || this==PIGLINS || this==MASK;
        }
        boolean action() {
            return switch (this) {
                case STRIP, SCRAPE, WAX, PATH, TILL -> true;
                default -> false;
            };
        }
        boolean missing(ItemStack stack) {
            var data=ConceptRules.data(stack);
            return data!=null && (grouped() ? !data.getCompound(field).isEmpty() : data.hasUUID(field));
        }
        boolean missing(CompoundTag source,boolean learned) {
            return source.getCompound(learned ? "itemNbt" : TAG_SOURCE_ITEM_NBT).hasUUID(field);
        }
        static Part action(String name) {
            for (var part:PARTS) if (part.action() && part.name.equals(name)) return part;
            return null;
        }
        static Part parse(String key) {
            for (var part:PARTS) if (key.startsWith(part.prefix)) return part;
            return null;
        }
    }
    private static final Part[] PARTS=Part.values();
    static final java.util.regex.Pattern RELEASE_SLOT=java.util.regex.Pattern.compile(
            "@(?:[0-9]+|20[+])(?:#[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})?");
    private static final java.util.regex.Pattern HELD_SLOT=java.util.regex.Pattern.compile(
            "@held(?:#[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})?(?:![0-9]+)?");

    // A cut of e.g. target/minecraft:player_attack is a ticket, not
    // player data. Only recognize UUID cuts and one-byte directions on matching slots.
    static boolean registryCuts(String field,Tag value) {
        boolean direction=field.startsWith(ImpactFlip.FIELD);
        if ((!direction && !field.startsWith("above$cut_")) || !(value instanceof CompoundTag map) || map.isEmpty()) return false;
        for (var part:PARTS) {
            if (direction ? !ImpactFlip.supports(part) || !ImpactFlip.field(part).equals(field)
                    : !part.field.equals(field) || !part.grouped()) continue;
            var kind=part.channel();
            if (!part.flight() && kind!=Part.USE_BLINK && kind!=Part.USE_WEAR && kind!=Part.USE_COOLDOWN && kind!=Part.STATUS && kind!=Part.USE_DAMAGE && kind!=Part.HEAL && kind!=Part.SPAWN && !kind.media()) return false;
            for (var slot:map.getAllKeys()) {
                if (direction ? !map.contains(slot,Tag.TAG_BYTE) || map.getByte(slot)!=1 : !map.hasUUID(slot)) return false;
                var suffix=ReleaseSamples.suffix(slot);
                if (!suffix.isEmpty() && !(part.continuous() && HELD_SLOT.matcher(suffix).matches()
                        || part.press() && UseEmissions.click(suffix)
                        || part.release() && RELEASE_SLOT.matcher(suffix).matches()
                        || part.flight() && FlightImpact.validSuffix(suffix))) return false;
                if (part.flight() && suffix.isEmpty()) return false;
                String name=ReleaseSamples.id(slot);
                if (kind==Part.USE_BLINK) {
                    if (!BlinkTransfer.validSlot(name) || !part.flight() && name.endsWith("/impact")) return false;
                    continue;
                }
                if (kind==Part.HEAL) {
                    if (!name.equals("user/heal") && !name.equals("target/heal")) return false;
                    continue;
                }
                if (kind==Part.STATUS || kind==Part.USE_DAMAGE || part.flight() && !kind.media() && kind!=Part.USE_COOLDOWN) {
                    if (!name.startsWith("user/") && !name.startsWith("target/")
                            && !(part==Part.HIT_DAMAGE && name.startsWith("nearby/"))) return false;
                    name=name.substring(name.indexOf('/')+1);
                    if (kind==Part.USE_FIRE && name.equals("fire") || kind==Part.USE_PUSH && name.equals("push")) continue;
                }
                var id=ResourceLocation.tryParse(name);
                if (id==null || id.getPath().isEmpty() || !name.equals(id.toString())) return false;
            }
            return true;
        }
        return false;
    }
    static final String EDIT=PREFIX+"cadence/";
    static final String PAYLOAD="abovethememe:rating_source";
    private static final String HINT="持物挖掘，或贴给玩家、脚下方块和坐骑。可切回，贴回原件恢复。";

    @Override public String prefix() { return PREFIX; }

    private static Part rating(boolean speed) { return speed ? Part.SPEED : Part.DROPS; }

    public static boolean missing(ItemStack stack,boolean speed) {
        return rating(speed).missing(stack);
    }
    public static boolean hitGranted(ItemStack stack) { return NativeHit.present(MiningGrants.on(stack)); }
    public static boolean hitMissing(ItemStack stack) { return Part.HIT.missing(stack); }
    static boolean altered(ItemStack stack) {
        for (var part:PARTS) if (part.missing(stack) || ImpactFlip.altered(stack,part)) return true;
        return false;
    }
    static void transferred(ItemStack stack) {
        ConceptRules.clear(stack,FlightLinks.LINK);
        for (var part:PARTS) clearPart(stack,part);
    }

    private static void clearPart(ItemStack stack,Part part) {
        if (part.missing(stack)) ConceptRules.clear(stack,part.field);
        if (ImpactFlip.altered(stack,part)) ConceptRules.clear(stack,ImpactFlip.field(part));
    }

    static boolean mealAltered(ItemStack stack) {
        for (var part:PARTS) if (part.meal() && (part.missing(stack) || ImpactFlip.altered(stack,part))) return true;
        return false;
    }
    static void transferredMeal(ItemStack stack) {
        for (var part:PARTS) if (part.meal()) clearPart(stack,part);
    }

    private static boolean supports(ItemStack stack,Part part) {
        return switch (part) {
            case HIT -> NativeHit.supports(stack.getItem());
            case IGNITE, KNOCKBACK, SWEEP_PUSH, STATUS, SOUND, PARTICLE, MOTION, SPAWN,
                 HEAL, FINISH_HEAL, USE_HEAL, HOLD_HEAL, RELEASE_HEAL, SHOT_HEAL,
                 HIT_BLINK, USE_BLINK, HOLD_BLINK, RELEASE_BLINK, FINISH_BLINK, SHOT_BLINK,
                 HIT_WEAR, USE_WEAR, HOLD_WEAR, RELEASE_WEAR, FINISH_WEAR,
                 HIT_COOLDOWN, USE_COOLDOWN, HOLD_COOLDOWN, RELEASE_COOLDOWN, FINISH_COOLDOWN, SHOT_COOLDOWN,
                 FINISH_FIRE, FINISH_STATUS, FINISH_SPAWN, FINISH_SOUND, FINISH_PARTICLE,
                 USE_STATUS, HOLD_STATUS, RELEASE_STATUS,
                 SHOT_STATUS, SHOT_FIRE, SHOT_PUSH, SHOT_DAMAGE, SHOT_SOUND, SHOT_PARTICLE,
                 HIT_DAMAGE, FINISH_DAMAGE, USE_DAMAGE, HOLD_DAMAGE, RELEASE_DAMAGE, USE_PUSH, HOLD_PUSH, RELEASE_PUSH,
                 USE_FIRE, HOLD_FIRE, RELEASE_FIRE,
                 HOLD_MOTION, HOLD_SHOT, HOLD_SOUND, HOLD_PARTICLE,
                 USE_MOTION, RELEASE_MOTION, USE_SHOT, USE_SOUND, USE_PARTICLE, RELEASE_SHOT, RELEASE_SOUND, RELEASE_PARTICLE -> false;
            case SPEED -> (ItemCallbacks.ratingMask(stack)&1)!=0;
            case DROPS -> (ItemCallbacks.ratingMask(stack)&2)!=0;
            case STRIP, SCRAPE, WAX, PATH, TILL -> ToolWork.nativeAction(stack,part);
            case SNOW, WARMTH, PIGLINS, MASK -> WearableRules.known(stack.getItem(),part);
        };
    }

    private record Source(String path,ItemStack stack,CompoundTag whole) {
        String id() { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }
        private static final List<String> SINGLE=List.of("");
        Iterable<String> slots(Focus f,Part part) {
            if (onlyHit() && !part.hitPart() || path.startsWith("meal/") && !part.meal()
                    || part.meal() && NativeMeal.cut(stack)) return List.of();
            return part.grouped() ? HitEffects.slots(f.level(),stack,part) : SINGLE;
        }
        String key(Part part,String slot) { return part.prefix+path+id()+(slot.isEmpty() ? "" : "/"+slot); }
        UUID hole(Part part,String slot) {
            var data=ConceptRules.data(stack);
            if (data==null) return null;
            if (part.grouped()) {
                var group=data.getCompound(part.field);
                return group.hasUUID(slot) ? group.getUUID(slot) : null;
            }
            return data.hasUUID(part.field) ? data.getUUID(part.field) : null;
        }
        void change(Part part,String slot,UUID origin) {
            if (!part.grouped()) {
                marker(part,origin==null ? null : NbtUtils.createUUID(origin));
                return;
            }
            var data=ConceptRules.data(stack);
            var group=data==null ? new CompoundTag() : data.getCompound(part.field).copy();
            if (origin==null) group.remove(slot);
            else group.putUUID(slot,origin);
            marker(part,group.isEmpty() ? null : group);
        }
        void direction(Part part,String slot,ListTag rows) {
            if (!ImpactFlip.supports(part)) return;
            var current=ImpactFlip.flags(ConceptRules.data(stack),part);
            if (current==null && rows==null) return;
            var next=current==null ? new CompoundTag() : current.copy();
            ImpactFlip.transfer(part,slot,next,rows);
            if (!next.equals(current) && (current!=null || !next.isEmpty()))
                marker(ImpactFlip.field(part),next.isEmpty() ? null : next);
        }
        void marker(Part part,Tag marker) { marker(part.field,marker); }
        void marker(String field,Tag marker) {
            if (marker==null) ConceptRules.clear(stack,field);
            else ConceptRules.write(stack).put(field,marker.copy());
            if (whole!=null) {
                var tag=whole.getCompound(TAG_SOURCE_ITEM_NBT);
                if (marker==null) tag.remove(field);
                else tag.put(field,marker.copy());
                if (tag.isEmpty()) whole.remove(TAG_SOURCE_ITEM_NBT);
                else whole.put(TAG_SOURCE_ITEM_NBT,tag);
            }
        }
        void syncFlight(Focus f,Part part,UUID ticket) {
            if (!part.launch() && !part.flight()) return;
            UUID link=FlightLinks.id(stack,part.launch() ? ticket : null);
            if (link==null) return;
            marker(FlightLinks.LINK,FlightLinks.sync(f.level(),stack,link) ? NbtUtils.createUUID(link) : null);
        }
        boolean onlyHit() { return path.startsWith("hit/"); }
        boolean has(Focus focus,Part part,String slot) {
            return part.sampled() ? HitEffects.observed(focus.level(),stack,part,slot)!=null
                    : !onlyHit() && supports(stack,part);
        }
        void dirty(Focus f) {
            if (onlyHit() && f.block()) BlockMechanicManager.BlockSeverSavedData.get(f.level()).setDirty();
        }
        CompoundTag snapshot(Part selected,Focus f,String slot) {
            if (selected.sampled()) {
                // A separated operation needs no copy of the donor's energy or inventory.
                var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
                var sheet=JsonTraitPaperItem.createItemSpecialPaper("item_power:"+id,"","",id,null);
                var minimal=ItemPowerActivation.sanitize(ConceptRules.data(sheet));
                if (!minimal.isEmpty()) {
                    var rows=HitEffects.observed(f.level(),stack,selected,slot);
                    if (selected.channel()==Part.SPAWN) {
                        rows=selected.continuous() ? HeldWaves.freeze(f.level(),rows) : HitSpawns.freeze(f.level(),rows);
                    }
                    HitEffects.write(minimal,rows);
                    if (ImpactFlip.supports(selected))
                        ImpactFlip.capture(selected,slot,ImpactFlip.flags(ConceptRules.data(stack),selected),HitEffects.read(minimal));
                    if (selected.press() || selected.release() || selected.continuous() || selected.flight()) ReleaseSamples.tag(minimal,slot);
                }
                return minimal;
            }
            CompoundTag payload;
            if (whole!=null) payload=ItemPowerActivation.sanitize(whole);
            else {
                var item=BuiltInRegistries.ITEM.getKey(stack.getItem());
                var paper=JsonTraitPaperItem.createItemSpecialPaper("item_power:"+item,"","",item,ConceptRules.snapshot(stack));
                var tag=ConceptRules.data(paper);
                var caps=ConceptItemGrafting.extractProxyCaps(stack);
                if (caps!=null) tag.put("source_item_caps",caps);
                payload=ItemPowerActivation.sanitize(tag);
            }
            if (payload.isEmpty()) return payload;
            var nbt=payload.getCompound(TAG_SOURCE_ITEM_NBT);
            for (var part:PARTS) if (selected!=Part.HIT || !part.hitPart()) {
                nbt.remove(part.field);
                if (ImpactFlip.supports(part)) nbt.remove(ImpactFlip.field(part));
            }
            if (nbt.isEmpty()) payload.remove(TAG_SOURCE_ITEM_NBT);
            return payload;
        }
    }

    static ItemStack preview(CompoundTag payload) {
        if (payload.isEmpty() || ItemPowerActivation.source(payload)==null) return ItemStack.EMPTY;
        return PlayerUniversalTraitHandler.createProxyFromEntry(InheritanceEngine.sourceEntry(payload,false));
    }

    private static void embedded(List<Source> sources,String path,CompoundTag whole) {
        if (ItemPowerActivation.inUse(whole) || !whole.getString(TAG_KEY_ID).startsWith("item_power:")) return;
        try {
            var tool=preview(ItemPowerActivation.sanitize(whole));
            if (!tool.isEmpty())
                sources.add(new Source(path,tool,whole));
        } catch (RuntimeException | LinkageError unavailable) {
            // Leave the intact power and any other independent ratings accessible.
        }
    }

    private static List<Source> sources(Focus f) {
        var result=new ArrayList<Source>();
        var mounts=MiningGrants.read(f);
        if (mounts!=null) for (var key:mounts.getAllKeys()) {
            if (key.startsWith(Part.HIT.prefix)) embedded(result,"hit/"+key+"/",mounts.getCompound(key));
        }
        if (!f.item() || f.stack().getCount()!=1) return result;
        var host=f.stack();
        if (ConceptRules.key(host).startsWith(PREFIX+Part.HIT.prefix))
            embedded(result,"hit/paper/",ConceptRules.data(host).getCompound(PAYLOAD));
        if (!ItemMechanicInspector.isSpecialSevered(host)
                && InheritanceEngine.canTransfer(host))
            result.add(new Source("item/",host,null));
        // The whole meal owns its remaining effects, including holes for
        // already detached parts. A spent donor cannot supply another copy.
        if (NativeMeal.paper(ConceptRules.data(host))) mealSource(result,"meal/paper/",ConceptRules.data(host));
        if (ConceptRules.key(host).startsWith("item_power:")) embedded(result,"paper/",ConceptRules.data(host));
        var grafts=ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=0;i<grafts.size();i++) {
            var entry=grafts.getCompound(i);
            if (entry.getString("keyId").startsWith(NativeMeal.KEY) && !NativeMealUse.busy(host))
                mealSource(result,"meal/graft/"+i+"/",entry.getCompound("paperTag"));
            if (entry.getString("keyId").startsWith("item_power:"))
                embedded(result,"graft/"+i+"/",entry.getCompound("paperTag"));
        }
        return result;
    }

    private static void mealSource(List<Source> sources,String path,CompoundTag whole) {
        var meal=NativeMeal.proxy(whole);
        if (!meal.isEmpty()) sources.add(new Source(path,meal,whole));
    }

    // A whole held action can be split again on its sheet or on the current
    // carrier. The missing sub-actions travel inside the parent sample.
    private record Stream(String ticket,Part part,CompoundTag state,CompoundTag mounts) {
        ListTag rows() { return HitEffects.read(state); }
        String slot() { return part.slot(state); }
        String source() { return state.getString(TAG_SOURCE_ITEM_ID); }
        String key(int time) { return ticket+"/wave@held!"+time; }

        int mode() { return state.getInt(PulseRuns.MODE); }
        String edit() { return EDIT+ticket+"/"+mode(); }
        void list(List<TraitEntry> entries) {
            String name=switch(mode()) {
                case PulseRuns.BURST -> "整轮连发";
                case PulseRuns.CATCH -> "首波后截留";
                default -> "按住循环";
            };
            entries.add(new TraitEntry(KIND_RULE,0,edit(),"[触发] "+name+" · "+part.label(slot()),
                    switch(mode()) {
                        case PulseRuns.BURST -> "切换为截留。只发首波，剩余过程自动成纸。";
                        case PulseRuns.CATCH -> "恢复按住循环，其他触发只发一波。";
                        default -> "切换为整轮连发。触发一次放完实测波次，途中可从施放者或方块切走剩余过程。";
                    },false,source()));
            var cuts=HeldWaves.holes(rows());
            for (int time:HeldWaves.times(rows())) {
                entries.add(new TraitEntry(KIND_RULE,0,PREFIX+key(time),
                        "[单波] "+ImpactFlip.label(part,part.label(slot()+"!"+time),ImpactFlip.at(rows(),time))+" · "+source(),
                        "只取这一波，保留其余时刻。",cuts.hasUUID(Integer.toString(time)),source()));
            }
        }

        void change(Focus f,int time,UUID origin) {
            HeldWaves.change(rows(),time,origin);
            if (mounts!=null) MiningGrants.store(f,mounts);
            else savePaper(f);
        }

        void savePaper(Focus f) {
            updatePaper(f.stack(),ticket,state);
        }

        ItemStack cut(Focus f,String key) {
            int time=HeldWaves.tick(key);
            if (time<0 || !key.equals(key(time)) || ItemPowerActivation.inUse(state)
                    || HeldWaves.holes(rows()).hasUUID(Integer.toString(time))) return ItemStack.EMPTY;
            var frame=HeldWaves.select(rows(),time);
            if (frame==null) return ItemStack.EMPTY;
            var payload=ItemPowerActivation.sanitize(state);
            if (payload.isEmpty()) return ItemStack.EMPTY;
            HitEffects.write(payload,frame);
            ReleaseSamples.tag(payload,slot()+"!"+time);
            UUID origin=UUID.randomUUID();
            var sheet=sheet(part.prefix+origin,payload);
            if (!sheet.isEmpty()) change(f,time,origin);
            return sheet;
        }

        boolean restore(Focus f,Part child,String id,String slot,UUID token,ListTag frame) {
            int time=HeldWaves.tick(slot);
            if (child!=part || time<0 || !source().equals(id) || !slot.equals(slot()+"!"+time)
                    || ItemPowerActivation.inUse(state)) return false;
            var cuts=HeldWaves.holes(rows());
            String at=Integer.toString(time);
            if (!cuts.hasUUID(at) || !token.equals(cuts.getUUID(at))) return false;
            if (ImpactFlip.supports(part)) ImpactFlip.restoreWave(rows(),time,frame);
            change(f,time,null);
            return true;
        }
    }

    private static void stream(List<Stream> into,String key,CompoundTag source,CompoundTag mounts) {
        var part=Part.parse(key);
        if (part!=null && part.continuous() && HeldWaves.times(HitEffects.read(source)).length>1)
            into.add(new Stream(key,part,source,mounts));
    }

    private static List<Stream> streams(Focus f) {
        var result=new ArrayList<Stream>();
        var mounts=MiningGrants.read(f);
        if (mounts!=null) for (var key:mounts.getAllKeys()) stream(result,key,mounts.getCompound(key),mounts);
        if (f.item() && f.stack().getCount()==1) {
            String key=ConceptRules.key(f.stack());
            if (key.startsWith(PREFIX))
                stream(result,key.substring(PREFIX.length()),ConceptRules.data(f.stack()).getCompound(PAYLOAD),null);
        }
        return result;
    }

    static boolean configure(Focus f,String key) {
        for (var stream:streams(f)) {
            if (!stream.edit().equals(key) || ItemPowerActivation.inUse(stream.state)) continue;
            int next=(stream.mode()+1)%3;
            if (next==0) stream.state.remove(PulseRuns.MODE);
            else stream.state.putInt(PulseRuns.MODE,next);
            if (stream.mounts!=null) return MiningGrants.store(f,stream.mounts);
            stream.savePaper(f);
            return true;
        }
        return false;
    }

    @Override public void list(Focus f,List<TraitEntry> entries) {
        PulseRuns.list(f,entries);
        for (var stream:streams(f)) stream.list(entries);
        var mounts=MiningGrants.read(f);
        if (mounts!=null) for (var key:mounts.getAllKeys()) {
            var source=mounts.getCompound(key);
            var part=Part.parse(key);
            if (part!=null) entries.add(new TraitEntry(KIND_RULE,0,PREFIX+"take/"+key,
                    "[已嫁接] "+title(part,source)+" · "+source.getString(TAG_SOURCE_ITEM_ID),
                    grantHint(part,source,f.level()),false,source.getString(TAG_SOURCE_ITEM_ID)));
        }
        for (var src:sources(f)) {
            for (var part:PARTS) {
                for (var slot:src.slots(f,part)) {
                    boolean missing=src.hole(part,slot)!=null;
                    var rows=part.sampled() ? HitEffects.observed(f.level(),src.stack,part,slot) : null;
                    if (!missing && (part.sampled() ? rows==null : !src.has(f,part,slot))) continue;
                    if (rows!=null && ImpactFlip.altered(src.stack,part)) {
                        rows=rows.copy();
                        ImpactFlip.capture(part,slot,ImpactFlip.flags(ConceptRules.data(src.stack),part),rows);
                    }
                    String detail=part.sampled() ? HitEffects.describe(part,rows) : part.description;
                    if (part.continuous() && HeldWaves.tick(slot)>=0) {
                        detail="";
                        if (rows!=null && part==Part.HOLD_BLINK) detail=BlinkTransfer.describe(rows);
                        if (rows!=null && part==Part.HOLD_WEAR) detail=WearTransfer.describe(rows);
                        if (rows!=null && part==Part.HOLD_COOLDOWN) detail="冷却 "+rows.getCompound(0).getInt("ticks")+" 刻。";
                        detail+="单切这个时刻，贴给新载体后立即发动一次。";
                    }
                    if (part.release()) detail+=ReleaseSamples.suffix(slot).isEmpty()
                            ? "取走所有蓄力时长的这一项，新载体使用最近一次的结果。"
                            : "只取走这个蓄力时长的结果，新载体无需蓄力。";
                    String label=ImpactFlip.label(part,part.label(slot),rows!=null && ImpactFlip.reversed(rows));
                    entries.add(new TraitEntry(KIND_RULE,0,PREFIX+src.key(part,slot),
                            (part.meal() ? "[食用] " : part.activeUse() ? "[主动] " : part.hitPart() ? "[命中] " : src.whole!=null ? "[器物权能] " : part.wearable() ? "[装备] " : "[工具] ")+label+" · "+src.id(),
                            detail,missing,src.id()));
                }
            }
        }
    }

    static String title(Part part,CompoundTag source) {
        var dose=EffectRoutes.dose(source);
        if (dose!=null) return CarrierEffects.effectLabel(dose);
        return ImpactFlip.label(part,baseTitle(part,source),ImpactFlip.reversed(HitEffects.read(source)));
    }

    private static String baseTitle(Part part,CompoundTag source) {
        if (part.continuous() && PulseRuns.finite(source)) {
            if (HitEffects.read(source).isEmpty()) return PulseRuns.title(part,source);
            return (source.getInt(PulseRuns.MODE)==PulseRuns.CATCH ? "截留 · " : "整轮 · ")+part.label(part.slot(source));
        }
        if (part.activeUse() || part==Part.HEAL || part==Part.HIT_DAMAGE) return part.label(part.slot(source));
        return part.grouped() ? "命中 · "+part.label(part.slot(source)) : part.title;
    }

    private static String hint(Part part,CompoundTag source) {
        if (part.continuous() && PulseRuns.finite(source)) {
            if (HitEffects.read(source).isEmpty()) return PulseRuns.hint(source);
            String behavior=source.getInt(PulseRuns.MODE)==PulseRuns.CATCH
                    ? "只发首波，余下自动成纸。" : "一次触发按实测间隔连发一整轮。";
            return behavior+"再次解构可切换。手持右键、技能、吃完、下蛋、落地或"+(part.contact() ? "踩踏" : "方块通电")+"触发。";
        }
        if (part.continuous() && HeldWaves.tick(part.slot(source))>=0)
            return HitEffects.describe(part,HitEffects.read(source));
        if (part.continuous()) return HitEffects.describe(part,HitEffects.read(source))
                +"手持按住右键，松开停止。吃完、玩家技能、落地、下蛋或"
                +(part.contact() ? "踩踏" : "方块通电")+"触发一次。";
        if (part==Part.SWEEP_PUSH || part==Part.HIT_DAMAGE && part.slot(source).startsWith("nearby/"))
            return HitEffects.describe(part,HitEffects.read(source))+"近战命中触发。进食时以食用者为中心。贴给方块后站在上面攻击。";
        if (part==Part.HIT_BLINK) return HitEffects.describe(part,HitEffects.read(source))
                +"近战命中触发。贴给食物时作用于食用者，贴给方块时站在上面攻击。";
        if (part==Part.HIT_WEAR) return HitEffects.describe(part,HitEffects.read(source))
                +"近战命中时作用于攻击者，吃完时作用于食用者。贴给方块后站在上面攻击即可。";
        if (part==Part.HEAL || part==Part.HIT_DAMAGE) return HitEffects.describe(part,HitEffects.read(source))
                +"近战命中触发。贴给食物时作用于食用者，贴给方块时站在上面攻击即可。";
        if (part.contact()) return HitEffects.describe(part,HitEffects.read(source))
                +"吃完、手持右键、玩家技能、动物落地或下蛋时触发。贴给方块后，踩上去触发。";
        if (part.activeUse()) return HitEffects.describe(part,HitEffects.read(source))
                +"手持右键、玩家技能、进食、动物落地或下蛋、方块通电。";
        if (part.hitPart()) return HitEffects.describe(part,HitEffects.read(source))+"近战、进食或喂食触发。";
        if (part==Part.HIT) return "近战命中发动，吃下或喂食时作用于食用者。"+NativeHit.describe(source);
        if (part.wearable()) return part.description+"手持、穿戴或直接贴给生物。脚下方块与坐骑也能借给你。";
        return part.action() ? part.description+"贴给玩家、脚下方块或坐骑后可空手使用。" : HINT;
    }

    // A detached sound may still exist when its donor is not installed.
    // Check the actual resource at use time, never the name of the donor mod.
    private static String pending(Part part,CompoundTag source,ServerLevel level) {
        if (!part.sampled()) return ItemPowerActivation.source(source)==null
                ? "缺少原物品 "+source.getString(TAG_SOURCE_ITEM_ID) : "";
        var rows=HitEffects.read(source);
        if (rows.isEmpty()) return part.continuous() && PulseRuns.finite(source) ? "" : "缺少实测记录";
        var channel=part.channel();
        if (channel==Part.USE_DAMAGE && ImpactFlip.reversed(rows)) return "";
        String name=switch (channel) {
            case SPAWN -> HitSpawns.slot(rows);
            case SOUND, PARTICLE -> HitMedia.slot(rows);
            case STATUS -> rows.getCompound(0).getString(TAG_EFFECT_ID);
            case USE_DAMAGE -> rows.getCompound(0).getString("cause");
            default -> "";
        };
        if (name.isEmpty()) return "";
        var id=ResourceLocation.tryParse(name);
        if (id==null) return "无法识别 "+name;
        boolean present=switch (channel) {
            case SPAWN -> BuiltInRegistries.ENTITY_TYPE.containsKey(id);
            case SOUND -> BuiltInRegistries.SOUND_EVENT.containsKey(id);
            case PARTICLE -> BuiltInRegistries.PARTICLE_TYPE.containsKey(id);
            case STATUS -> BuiltInRegistries.MOB_EFFECT.containsKey(id);
            case USE_DAMAGE -> level==null || UseImpact.type(level,id)!=null;
            default -> true;
        };
        if (!present) return "缺少 "+name;
        if (level!=null && channel==Part.SPAWN && HitSpawns.stored(level,rows)==null)
            return "当前世界缺少发射记录，请回到原存档";
        return "";
    }

    static String pending(ItemStack paper) {
        var key=ConceptRules.key(paper);
        if (!key.startsWith(PREFIX)) return "";
        var part=Part.parse(key.substring(PREFIX.length()));
        return part==null ? "" : pending(part,ConceptRules.data(paper).getCompound(PAYLOAD),null);
    }

    private static String grantHint(Part part,CompoundTag source,ServerLevel level) {
        var dose=EffectRoutes.dose(source);
        if (dose!=null) return (CarrierEffects.read(dose,"")==null ? "缺少对应模组，效果暂停。" : "")+EffectRoutes.hint(source);
        if (part.continuous() && PulseRuns.finite(source) && HitEffects.read(source).isEmpty())
            return PulseRuns.hint(source);
        String problem=pending(part,source,level);
        if (problem.isEmpty() && (TriggerRoutes.mode(source)!=TriggerRoutes.DEFAULT
                || RecipientRoutes.mode(source)!=RecipientRoutes.ORIGINAL))
            return "触发时机 · "+TriggerRoutes.label(source)+"，给谁 · "+RecipientRoutes.label(source)+"。取回后按新载体重新选择。";
        return problem.isEmpty() ? hint(part,source) : problem+"。可取回原纸，补齐后自动恢复。";
    }

    static ItemStack sheet(String key,CompoundTag source) {
        var dose=EffectRoutes.dose(source);
        if (dose!=null) return EffectRoutes.sheet(source,dose);
        var part=Part.parse(key);
        if (part==null) return ItemStack.EMPTY;
        var paper=ConceptRules.paper(PREFIX+key,title(part,source)+" · "+source.getString(TAG_SOURCE_ITEM_ID),hint(part,source));
        var payload=source.copy();
        TriggerRoutes.detach(payload);
        if (!PulseRuns.tail(key)) RecipientRoutes.set(payload,RecipientRoutes.ORIGINAL);
        UseGrants.unbind(payload);
        ConceptRules.write(paper).put(PAYLOAD,payload);
        return paper;
    }

    static void updatePaper(ItemStack paper,String key,CompoundTag ticket) {
        var part=Part.parse(key);
        var tag=ConceptRules.write(paper);
        tag.putString(TAG_KEY_ID,PREFIX+key);
        tag.put(PAYLOAD,ticket);
        tag.putString(TAG_DISPLAY_LABEL,title(part,ticket)+" · "+ticket.getString(TAG_SOURCE_ITEM_ID));
        ConceptRules.hint(paper,hint(part,ticket));
    }

    @Override public ItemStack cut(Focus f,String key) {
        if (key.startsWith(PulseRuns.CUT)) return PulseRuns.cut(f,key);
        if (key.startsWith("take/")) {
            var mounts=MiningGrants.read(f);
            String ticket=key.substring(5);
            if (mounts==null || !mounts.contains(ticket) || ItemPowerActivation.inUse(mounts.getCompound(ticket)))
                return ItemStack.EMPTY;
            if (PulseRuns.tail(ticket)) return PulseRuns.detach(f,ticket,mounts);
            var paper=sheet(ticket,mounts.getCompound(ticket));
            if (paper.isEmpty()) return ItemStack.EMPTY;
            var next=mounts.copy();
            next.remove(ticket);
            return MiningGrants.store(f,next) ? paper : ItemStack.EMPTY;
        }
        var part=Part.parse(key);
        if (part==null) return ItemStack.EMPTY;
        if (part.continuous() && key.contains("/wave@held!")) {
            if (PulseRuns.process(key)) return PulseRuns.split(f,key);
            for (var stream:streams(f)) {
                var piece=stream.cut(f,key);
                if (!piece.isEmpty()) return piece;
            }
            // A registry path can itself end in /wave. Check the exact donor key below.
        }
        for (var src:sources(f)) for (var slot:src.slots(f,part)) {
            if (!src.key(part,slot).equals(key) || src.hole(part,slot)!=null || !src.has(f,part,slot)) continue;
            CompoundTag payload;
            try { payload=src.snapshot(part,f,slot); }
            catch (RuntimeException | LinkageError unavailable) { return ItemStack.EMPTY; }
            if (payload.isEmpty()) return ItemStack.EMPTY;
            if (part==Part.HIT && src.whole==null) ItemPowerActivation.rememberCooldown(f.actor(),src.stack.getItem(),payload);
            var origin=UUID.randomUUID();
            if (part.launch()) FlightLinks.bind(src.stack,part,payload,FlightLinks.id(src.stack,origin));
            var result=sheet(part.prefix+origin,payload);
            // Move the holes with the parent. Only its current holder can
            // receive them back, even after cutting the rest of the tool.
            if (part==Part.HIT) for (var child:PARTS) if (child.hitPart()) {
                if (child.missing(src.stack)) src.marker(child,null);
                if (ImpactFlip.altered(src.stack,child)) src.marker(ImpactFlip.field(child),null);
            }
            src.direction(part,slot,null);
            src.change(part,slot,origin);
            src.syncFlight(f,part,origin);
            src.dirty(f);
            return result;
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var part=Part.parse(key);
        if (part==null) return false;
        if (part.continuous() && PulseRuns.tail(key)) return PulseRuns.give(f,key);
        UUID id;
        try { id=UUID.fromString(key.substring(part.prefix.length())); }
        catch (IllegalArgumentException invalid) { return false; }
        var raw=ConceptRules.data(paper).getCompound(PAYLOAD);
        var payload=ItemPowerActivation.sanitize(raw);
        if (payload.isEmpty() || !payload.getString(TAG_KEY_ID).startsWith("item_power:")) return false;
        if (part==Part.HIT) NativeHit.copyUsage(raw,payload);
        if (part.sampled() && !HitEffects.copy(part,raw,payload)) return false;
        if (part.continuous() && HeldWaves.times(HitEffects.read(payload)).length>1) {
            int mode=raw.getInt(PulseRuns.MODE);
            if (mode==PulseRuns.BURST || mode==PulseRuns.CATCH) payload.putInt(PulseRuns.MODE,mode);
        }
        String slot=part.slot(payload);
        if (part.continuous() && HeldWaves.tick(slot)>=0) {
            for (var stream:streams(f))
                if (stream.restore(f,part,payload.getString(TAG_SOURCE_ITEM_ID),slot,id,HitEffects.read(payload))) return true;
        }
        for (var src:sources(f)) {
            if (id.equals(src.hole(part,slot))
                    && src.id().equals(payload.getString(TAG_SOURCE_ITEM_ID))) {
                if (part==Part.HIT) {
                    NativeHit.restore(f.actor(),src.stack,src.whole,payload);
                    var nested=payload.getCompound(TAG_SOURCE_ITEM_NBT);
                    for (var child:PARTS) if (child.hitPart()) {
                        if (nested.contains(child.field)) src.marker(child,nested.get(child.field));
                        if (ImpactFlip.supports(child) && nested.contains(ImpactFlip.field(child)))
                            src.marker(ImpactFlip.field(child),nested.get(ImpactFlip.field(child)));
                    }
                }
                src.direction(part,slot,HitEffects.read(payload));
                src.change(part,slot,null);
                if (part.continuous()) {
                    var cuts=HeldWaves.holes(HitEffects.read(payload));
                    for (int time:HeldWaves.times(HitEffects.read(payload))) {
                        String at=Integer.toString(time);
                        if (cuts.hasUUID(at)) src.change(part,slot+"!"+at,cuts.getUUID(at));
                    }
                }
                src.syncFlight(f,part,id);
                src.dirty(f);
                return true;
            }
        }
        String problem=pending(part,payload,f.level());
        if (!problem.isEmpty()) {
            f.actor().displayClientMessage(net.minecraft.network.chat.Component.literal(problem+"。已保留原纸。"),true);
            return false;
        }
        if (part.action() || part.wearable() || part==Part.HIT) {
            try {
                if (!supports(preview(payload),part)) return false;
            } catch (RuntimeException | LinkageError unavailable) { return false; }
        }
        var mounts=MiningGrants.read(f);
        if (mounts!=null && mounts.contains(key)) return false;
        var next=mounts==null ? new CompoundTag() : mounts.copy();
        next.put(key,payload);
        return MiningGrants.store(f,next);
    }

    // Only evaluate the requested rule. Never lend the donor's other abilities,
    // or deduplicate two independent grants merely because their items match.
    static boolean matches(CompoundTag grants,Part part,Predicate<ItemStack> test) {
        if (grants==null) return false;
        for (var key:grants.getAllKeys()) {
            if (!key.startsWith(part.prefix)) continue;
            try {
                var source=preview(grants.getCompound(key));
                if (!source.isEmpty() && supports(source,part) && test.test(source)) return true;
            } catch (RuntimeException | LinkageError unavailable) {
                // A missing donor must not prevent another grant from working.
            }
        }
        return false;
    }

    // Query a fresh isolated stack. A mod changing the stack during a read must
    // not change the grant, the source or the item in the player's real hand.
    public static float speed(ItemStack host,BlockState state,float base) {
        return best(host,state,true,base);
    }
    public static boolean harvest(ItemStack host,BlockState state,boolean base) {
        return base || best(host,state,false,0)>0;
    }
    private static float best(ItemStack host,BlockState state,boolean speed,float base) {
        var grants=MiningGrants.on(host);
        if (grants==null) return base;
        for (var key:grants.getAllKeys()) {
            if (!key.startsWith(rating(speed).prefix)) continue;
            try {
                var tool=preview(grants.getCompound(key));
                if (tool.isEmpty()) continue;
                if (!speed) {
                    if (tool.isCorrectToolForDrops(state)) return 1;
                } else {
                    float value=tool.getDestroySpeed(state);
                    if (Float.isFinite(value) && value>base) base=value;
                }
            } catch (RuntimeException | LinkageError unavailable) {
                // Keep native behavior and the detachable sheet if a mod is missing or incompatible.
            }
        }
        return base;
    }
}
