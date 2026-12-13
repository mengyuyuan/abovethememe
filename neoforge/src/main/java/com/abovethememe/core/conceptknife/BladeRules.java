package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;
import java.util.UUID;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BladeRules implements RuleLayer {
    private static final String PARTS="abovethememe:missing_rules", EYES="abovethememe:concept_eyes";
    private static final String TOKEN="blade_id";
    private static final List<String> PART=List.of("edge","aim","read","identity","direction");
    private static final List<String> NAME=List.of("切割","选定目标","解构","异常身份","切割方向");
    private static final List<String> HELP=List.of("刀失去切割能力。拿纸右键余雨纸或降雨中心，把锋刃接给雨滴。",
            "刀无法辨别外部目标，只能检视自己。拿纸右键原刀恢复。",
            "刀失去解构能力。对空使用赋予双眼，注视可读出构成，按 X 可取回。",
            "刀失去异常身份，手持或背包中满 60 秒后复原。可提前接回。",
            "左键挥刀将切下自己的一项概念。拿纸右键原刀恢复。");

    @Override public String prefix() { return "blade:"; }

    static boolean blade(ItemStack stack) {
        return stack.getItem() instanceof ConceptKnifeItem;
    }

    public static boolean altered(ItemStack stack) {
        return StackData.hasTag(stack) && StackData.getTag(stack).contains(PARTS);
    }

    public static boolean lacks(ItemStack stack, String key) {
        return altered(stack) && StackData.getTag(stack).getCompound(PARTS).hasUUID(key);
    }

    static ItemStack active(ServerPlayer actor) {
        if (ConceptBladeAttachment.isConceptBlade(actor.getMainHandItem())) return actor.getMainHandItem();
        if (ConceptBladeAttachment.isConceptBlade(actor.getOffhandItem())) return actor.getOffhandItem();
        if (actor.containerMenu!=null && ConceptBladeAttachment.isConceptBlade(actor.containerMenu.getCarried()))
            return actor.containerMenu.getCarried();
        for (int i=0;i<actor.getInventory().getContainerSize();i++) {
            var candidate=actor.getInventory().getItem(i);
            if (ConceptBladeAttachment.isConceptBlade(candidate)) return candidate;
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack chosen(Focus f) {
        return f.self()?active(f.actor()):f.stack();
    }

    private static BladeBook book(ServerLevel level) { return BladeLedger.get(level.getServer()); }

    static boolean recoveryKey(String key) {
        return "blade:eyes".equals(key) || key.startsWith("blade:recall/");
    }

    private static BladeBook.Part eyes(ServerPlayer actor) {
        var tag=actor.getPersistentData();
        if (!tag.hasUUID(EYES)) return null;
        return book(actor.serverLevel()).match(tag.getUUID(EYES),"read",BladeBook.EYES,tag,actor.getUUID());
    }

    private static void clearEyes(CompoundTag tag) {
        tag.remove(EYES);
        tag.remove(BladeBook.SEAL);
    }

    private static BladeBook.Part missing(ServerPlayer actor,ItemStack stack,String key) {
        if (!blade(stack) || !lacks(stack,key)) return null;
        return book(actor.serverLevel()).recoverable(StackData.getTag(stack).getCompound(PARTS).getUUID(key),key,actor.getUUID());
    }

    @Override public void list(Focus f, List<TraitEntry> rows) {
        if (f.self() && eyes(f.actor())!=null)
            row(rows,"eyes","[双眼] 取回解构","不再显示视线中的概念，把解构纸接回原刀。");
        if (f.block()) {
            var field=ProcessFields.get(f.level()).find(f.pos());
            if (field!=null && f.actor().getUUID().equals(field.getUUID("owner"))
                    && edge(f.level(),field,true,f.actor().getUUID())!=null)
                row(rows,"drops","[雨滴] 取回切割","降雨仍将继续，锋刃可以接回原刀。");
        }
        if (f.item() && "process:rain".equals(ConceptRules.key(f.stack()))
                && edge(f.level(),StackData.getTag(f.stack()),false,f.actor().getUUID())!=null)
            row(rows,"drops","[余雨] 取回切割","将锋刃从余雨纸上取下。");
        var stack=chosen(f);
        if (!blade(stack) || lacks(stack,"identity")) return;
        for (int i=0;i<PART.size();i++) {
            String key=PART.get(i);
            if (!lacks(stack,key)) row(rows,key,"[刀自身] "+NAME.get(i),HELP.get(i));
            else if (f.self()) {
                var part=missing(f.actor(),stack,key);
                if (part!=null) row(rows,part.recall(),"[原刀] 召回"+NAME.get(i)+" · "+part.label(),
                        "取回唯一有效的部件纸。原来那张纸、余雨中的锋刃或双眼中的能力会立即失效。");
            }
        }
    }

    private ItemStack fragment(BladeBook.Part part) {
        String key=part.kind();
        int i=PART.indexOf(key);
        var result=paper(key,"刀自身 · "+NAME.get(i),HELP.get(i));
        StackData.getOrCreateTag(result).putUUID(TOKEN,part.id());
        part.stamp(StackData.getOrCreateTag(result));
        return result;
    }

    @Override public ItemStack cut(Focus f,String key) {
        var actor=f.actor();
        var book=book(f.level());
        if ("eyes".equals(key) && f.self()) {
            var old=eyes(actor);
            if (old==null) return ItemStack.EMPTY;
            clearEyes(actor.getPersistentData());
            return fragment(book.rotate(old,BladeBook.PAPER));
        }
        if ("drops".equals(key)) {
            var data=ProcessFields.get(f.level());
            var field=f.block()?data.find(f.pos()):StackData.getTag(f.stack());
            if (field==null || f.block() && !actor.getUUID().equals(field.getUUID("owner"))) return ItemStack.EMPTY;
            var old=edge(f.level(),field,f.block(),actor.getUUID());
            if (old==null) return ItemStack.EMPTY;
            strip(field);
            if (f.block()) data.setDirty();
            return fragment(book.rotate(old,BladeBook.PAPER));
        }
        var stack=chosen(f);
        if (f.self() && key.startsWith("recall/")) {
            for (String kind:PART) {
                var old=missing(actor,stack,kind);
                if (old!=null && key.equals(old.recall())) {
                    if (old.equals(eyes(actor))) clearEyes(actor.getPersistentData());
                    return fragment(book.rotate(old,BladeBook.PAPER));
                }
            }
            return ItemStack.EMPTY;
        }
        if (!blade(stack) || !PART.contains(key) || lacks(stack,key) || lacks(stack,"identity")) return ItemStack.EMPTY;
        var part=book.issue(actor.getUUID(),key);
        var missing=StackData.getOrCreateTagElement(stack, PARTS);
        missing.putUUID(key,part.id());
        if ("identity".equals(key)) missing.putInt("ticks",1200);
        return fragment(part);
    }

    static void repair(ItemStack blade,String key) {
        if (!altered(blade)) return;
        var missing=StackData.getTag(blade).getCompound(PARTS);
        missing.remove(key);
        if ("identity".equals(key)) missing.remove("ticks");
        if (missing.isEmpty()) StackData.removeTagKey(blade, PARTS);
    }

    public static void tickIdentity(ItemStack blade) {
        if (!lacks(blade,"identity")) return;
        var missing=StackData.getTag(blade).getCompound(PARTS);
        int ticks=missing.getInt("ticks")-1;
        if (ticks<=0) repair(blade,"identity");
        else missing.putInt("ticks",ticks);
    }

    public static void tickIdentity(ItemStack blade,ServerLevel level) {
        if (!lacks(blade,"identity")) return;
        var missing=StackData.getTag(blade).getCompound(PARTS);
        if (missing.getInt("ticks")<=1) book(level).close(missing.getUUID("identity"));
        tickIdentity(blade);
    }

    @Override public boolean apply(Focus f,ItemStack sheet,String key) {
        if (!PART.contains(key) || !StackData.getTag(sheet).hasUUID(TOKEN)) return false;
        var id=StackData.getTag(sheet).getUUID(TOKEN);
        var book=book(f.level());
        var part=book.match(id,key,BladeBook.PAPER,StackData.getTag(sheet),f.actor().getUUID());
        if (part==null) return false;
        if (f.item() && blade(f.stack()) && lacks(f.stack(),key)
                && id.equals(StackData.getTag(f.stack()).getCompound(PARTS).getUUID(key))) {
            book.close(id);
            repair(f.stack(),key);
            return true;
        }
        if ("read".equals(key) && f.self() && eyes(f.actor())==null) {
            var tag=f.actor().getPersistentData();
            tag.putUUID(EYES,id);
            book.rotate(part,BladeBook.EYES).stamp(tag);
            return true;
        }
        if ("edge".equals(key)) {
            var data=ProcessFields.get(f.level());
            CompoundTag field=null;
            if (f.item() && "process:rain".equals(ConceptRules.key(f.stack()))) field=StackData.getTag(f.stack());
            if (f.block()) {
                field=data.find(f.pos());
                if (field!=null && (!"rain".equals(field.getString("kind")) || !f.actor().getUUID().equals(field.getUUID("owner")))) return false;
            }
            if (field==null || edge(f.level(),field,f.block(),f.actor().getUUID())!=null) return false;
            mount(field,book.rotate(part,f.block()?BladeBook.FIELD:BladeBook.RAIN));
            if (f.block()) data.setDirty();
            return true;
        }
        return false;
    }

    private static BladeBook.Part edge(ServerLevel level,CompoundTag tag,boolean placed,UUID owner) {
        if (!tag.getBoolean("blade") || !tag.hasUUID(TOKEN)) return null;
        return book(level).match(tag.getUUID(TOKEN),"edge",placed?BladeBook.FIELD:BladeBook.RAIN,tag,owner);
    }

    private static void strip(CompoundTag tag) {
        tag.remove(TOKEN);
        tag.remove("blade");
        tag.remove(BladeBook.SEAL);
    }

    private static void mount(CompoundTag tag,BladeBook.Part part) {
        tag.putBoolean("blade",true);
        tag.putUUID(TOKEN,part.id());
        part.stamp(tag);
    }

    static boolean transferEdge(ServerPlayer actor,CompoundTag from,CompoundTag to,boolean placing) {
        if (!from.getBoolean("blade")) return true;
        var part=edge(actor.serverLevel(),from,!placing,actor.getUUID());
        if (part==null) return false;
        mount(to,book(actor.serverLevel()).rotate(part,placing?BladeBook.FIELD:BladeBook.RAIN));
        return true;
    }

    static boolean armed(ServerLevel level,CompoundTag field) {
        if (!field.getBoolean("blade")) return false;
        if (edge(level,field,true,field.getUUID("owner"))!=null) return true;
        strip(field);
        return false;
    }

    static void returnEdge(ServerLevel level,CompoundTag field) {
        var part=edge(level,field,true,field.getUUID("owner"));
        if (part==null) return;
        strip(field);
        var owner=level.getServer().getPlayerList().getPlayer(part.owner());
        var book=book(level);
        if (owner==null || !owner.isAlive() || owner.getInventory().getFreeSlot()<0) {
            book.rotate(part,BladeBook.WAITING);
            return;
        }
        var edge=new BladeRules().fragment(book.rotate(part,BladeBook.PAPER));
        ConceptKnifeDispatcher.giveOrDrop(owner.serverLevel(),owner,owner,edge);
    }

    private static boolean peel(ServerPlayer actor, LivingEntity target) {
        if (!ConceptKnifeDispatcher.canConceptKnifeCut(actor,target)) return false;
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null) return false;
        int bit=ConceptKnifeDispatcher.nextAvailableTraitBit(cap);
        if (!ConceptKnifeDispatcher.peelSpecificJsonTrait(actor.serverLevel(),target,cap,bit,actor)) return false;
        ConceptKnifeDispatcher.syncAndPersist(target,cap);
        return true;
    }

    static void rain(ServerLevel level, ServerPlayer owner, BlockPos pos) {
        if (!level.mayInteract(owner,pos) || owner.isSpectator() || !owner.isAlive()) return;
        // One batch per shower tick. Each contact consumes an actual, still present trait.
        var victims=level.getEntitiesOfClass(Mob.class,new AABB(pos).inflate(2.2,2.5,2.2),
                m->m.isAlive() && (!(m instanceof OwnableEntity pet) || pet.getOwnerUUID()==null));
        for (int i=0;i<Math.min(4,victims.size());i++) {
            Mob target=victims.get((i+(int)((level.getGameTime()/5)%victims.size()))%victims.size());
            if (peel(owner,target)) level.sendParticles(ParticleTypes.CRIT,target.getX(),target.getY()+1.5,target.getZ(),8,.18,.6,.18,.08);
        }
    }

    static boolean intercept(ServerPlayer actor) {
        if (WorldConceptHandler.isActionFrozen(actor) || actor.isSpectator() || !actor.isAlive()) return true;
        var stack=active(actor);
        if (stack.isEmpty()) return true;
        if (!altered(stack)) return false;
        if (lacks(stack,"identity") || lacks(stack,"edge")) return true;
        if (lacks(stack,"direction")) {
            var data=actor.getPersistentData();
            long now=actor.level().getGameTime();
            if (data.getLong("abovethememe:reverse_until")<=now) {
                data.putLong("abovethememe:reverse_until",now+6);
                peel(actor,actor);
            }
            return true;
        }
        return lacks(stack,"aim");
    }

    public static boolean blind(ServerPlayer actor) {
        var stack=active(actor);
        return lacks(stack,"identity") || lacks(stack,"read");
    }

    public static boolean inward(ServerPlayer actor) { return lacks(active(actor),"aim"); }

    public static void tooltip(ItemStack stack,List<Component> tooltip) {
        if (!altered(stack)) return;
        for (int i=0;i<PART.size();i++) if (lacks(stack,PART.get(i))) {
            String time=i==3?" · "+(StackData.getTag(stack).getCompound(PARTS).getInt("ticks")+19)/20+" 秒":"";
            tooltip.add(Component.literal("缺失 · "+NAME.get(i)+time).withStyle(ChatFormatting.RED));
        }
    }

    @SubscribeEvent public static void preserveEyes(net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone event) {
        var data=event.getOriginal().getPersistentData();
        if (data.hasUUID(EYES)) {
            var next=event.getEntity().getPersistentData();
            next.putUUID(EYES,data.getUUID(EYES));
            if (data.hasUUID(BladeBook.SEAL)) next.putUUID(BladeBook.SEAL,data.getUUID(BladeBook.SEAL));
        }
    }

    public static boolean permitsShortcut(ServerPlayer player) {
        return !WorldConceptHandler.isActionFrozen(player) && canCutOutward(active(player));
    }

    public static boolean canCutOutward(ItemStack stack) {
        return ConceptBladeAttachment.isConceptBlade(stack)
                && !lacks(stack,"edge") && !lacks(stack,"aim") && !lacks(stack,"direction");
    }

    @SubscribeEvent public static void gaze(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.tickCount%10!=0
                || !sp.getPersistentData().hasUUID(EYES) || !sp.isAlive() || sp.isSpectator() || !ConceptSight.canSee(sp)) return;
        if (eyes(sp)==null) {
            clearEyes(sp.getPersistentData());
            return;
        }
        var level=sp.serverLevel();
        var target=ConceptKnifeDispatcher.findAimedLiving(level,sp,9);
        List<TraitEntry> rows;
        String label;
        if (target!=null && sp.hasLineOfSight(target)) {
            label=target.getName().getString();
            rows=ConceptKnifeDispatcher.describeTarget(sp,target).entries();
        } else {
            var eye=sp.getEyePosition();
            var hit=level.clip(new ClipContext(eye,eye.add(sp.getLookAngle().scale(9)),ClipContext.Block.OUTLINE,ClipContext.Fluid.SOURCE_ONLY,sp));
            if (hit.getType()!=HitResult.Type.BLOCK) return;
            var pos=hit.getBlockPos();
            label=level.getBlockState(pos).getBlock().getName().getString();
            rows=ConceptRules.extend(ConceptRules.block(sp,pos),BlockMechanicManager.collectBlockEntries(level,pos));
        }
        var choices=rows.stream().filter(r->!r.severed() && !r.keyId().startsWith("process:")).map(TraitEntry::title).distinct().toList();
        if (!choices.isEmpty()) sp.displayClientMessage(Component.literal(label+"  ·  "+choices.size()+" 项  ·  "
                +choices.get((sp.tickCount/30)%choices.size())).withStyle(ChatFormatting.AQUA),true);
    }
}
