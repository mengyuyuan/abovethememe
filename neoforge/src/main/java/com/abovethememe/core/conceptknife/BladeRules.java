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
import net.minecraft.world.entity.item.ItemEntity;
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

    @Override public void list(Focus f, List<TraitEntry> rows) {
        if (f.self() && f.actor().getPersistentData().hasUUID(EYES))
            row(rows,"eyes","[双眼] 取回解构","不再显示视线中的概念，把解构纸接回原刀。");
        if (f.block()) {
            var field=ProcessFields.get(f.level()).find(f.pos());
            if (field!=null && field.getBoolean("blade") && f.actor().getUUID().equals(field.getUUID("owner")))
                row(rows,"drops","[雨滴] 取回切割","降雨仍将继续，锋刃可以接回原刀。");
        }
        if (f.item() && "process:rain".equals(ConceptRules.key(f.stack())) && StackData.getTag(f.stack()).getBoolean("blade"))
            row(rows,"drops","[余雨] 取回切割","将锋刃从余雨纸上取下。");
        var stack=chosen(f);
        if (!blade(stack) || lacks(stack,"identity")) return;
        for (int i=0;i<PART.size();i++) if (!lacks(stack,PART.get(i)))
            row(rows,PART.get(i),"[刀自身] "+NAME.get(i),HELP.get(i));
    }

    private ItemStack fragment(String key,UUID id) {
        int i=PART.indexOf(key);
        var result=paper(key,"刀自身 · "+NAME.get(i),HELP.get(i));
        StackData.getOrCreateTag(result).putUUID(TOKEN,id);
        return result;
    }

    @Override public ItemStack cut(Focus f,String key) {
        var actor=f.actor();
        if ("eyes".equals(key) && f.self() && actor.getPersistentData().hasUUID(EYES)) {
            var id=actor.getPersistentData().getUUID(EYES);
            actor.getPersistentData().remove(EYES);
            return fragment("read",id);
        }
        if ("drops".equals(key)) {
            var data=ProcessFields.get(f.level());
            var field=f.block()?data.find(f.pos()):StackData.getTag(f.stack());
            if (field==null || !field.hasUUID(TOKEN) || !field.getBoolean("blade")) return ItemStack.EMPTY;
            var id=field.getUUID(TOKEN);
            field.remove(TOKEN);
            field.remove("blade");
            data.setDirty();
            return fragment("edge",id);
        }
        var stack=chosen(f);
        if (!blade(stack) || !PART.contains(key) || lacks(stack,key) || lacks(stack,"identity")) return ItemStack.EMPTY;
        var id=UUID.randomUUID();
        var missing=StackData.getOrCreateTagElement(stack, PARTS);
        missing.putUUID(key,id);
        if ("identity".equals(key)) missing.putInt("ticks",1200);
        return fragment(key,id);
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

    @Override public boolean apply(Focus f,ItemStack sheet,String key) {
        if (!StackData.getTag(sheet).hasUUID(TOKEN)) return false;
        var id=StackData.getTag(sheet).getUUID(TOKEN);
        if (f.item() && blade(f.stack()) && PART.contains(key) && lacks(f.stack(),key)
                && id.equals(StackData.getTag(f.stack()).getCompound(PARTS).getUUID(key))) {
            repair(f.stack(),key);
            return true;
        }
        if ("read".equals(key) && f.self() && !f.actor().getPersistentData().hasUUID(EYES)) {
            f.actor().getPersistentData().putUUID(EYES,id);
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
            if (field==null || field.getBoolean("blade")) return false;
            field.putBoolean("blade",true);
            field.putUUID(TOKEN,id);
            data.setDirty();
            return true;
        }
        return false;
    }

    static void transferEdge(CompoundTag from,CompoundTag to) {
        if (from.getBoolean("blade") && from.hasUUID(TOKEN)) {
            to.putBoolean("blade",true);
            to.putUUID(TOKEN,from.getUUID(TOKEN));
        }
    }

    static void returnEdge(ServerLevel level,CompoundTag field,BlockPos pos) {
        if (!field.hasUUID(TOKEN)) return;
        var owner=level.getServer().getPlayerList().getPlayer(field.getUUID("owner"));
        var edge=new BladeRules().fragment("edge",field.getUUID(TOKEN));
        if (owner!=null) ConceptKnifeDispatcher.giveOrDrop(owner.serverLevel(),owner,owner,edge);
        else level.addFreshEntity(new ItemEntity(level,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,edge));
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
        if (data.hasUUID(EYES)) event.getEntity().getPersistentData().putUUID(EYES,data.getUUID(EYES));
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
