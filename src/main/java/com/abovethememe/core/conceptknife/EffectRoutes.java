package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Ordinary effect paper stays in its original format until a player chooses a route.
 * Keep the paper inside the single status sample so even a projectile can use its real effect. */
final class EffectRoutes {
    private static final String PRINT="above$effectPrint";
    private static final String ORIGINAL="above$originalDose", OWNER="above$doseOwner";
    record Source(String token,CompoundTag tag,int index) {}
    private EffectRoutes() {}

    static boolean isEffect(CompoundTag tag) {
        return tag!=null && KIND_EFFECT.equals(tag.getString(TAG_PAPER_KIND));
    }

    static boolean prepared(ItemStack paper) {
        if (paper==null || !(paper.getItem() instanceof JsonTraitPaperItem)) return false;
        var tag=ConceptRules.data(paper);
        return isEffect(tag) && (RecipientRoutes.mode(tag)!=0 || TriggerRoutes.mode(tag)!=0);
    }

    // Apply the existing server policy both at transfer time and to the resolved recipient.
    static boolean allowed(LivingEntity source,LivingEntity target,CompoundTag row) {
        if (target==null) return false;
        if (source==target || !(source instanceof ServerPlayer actor) || !(target instanceof ServerPlayer)) return true;
        if (ConceptKnifeDispatcher.canPlayerConceptAttack(actor,target)) return true;
        var id=ResourceLocation.tryParse(row.getString(TAG_EFFECT_ID));
        var type=id==null ? null : BuiltInRegistries.MOB_EFFECT.get(id);
        return type!=null && type.isBeneficial();
    }

    static boolean blockDose(ServerLevel level,BlockPos pos,Direction face,LivingEntity actor,UUID owner,CompoundTag row) {
        var spec=CarrierEffects.read(row,"");
        if (spec==null) return false;
        var source=UseGrants.emitter(level,pos,face);
        source.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER,owner);
        var normal=Vec3.atLowerCornerOf(face.getNormal());
        var origin=Vec3.atCenterOf(pos).add(normal.scale(.501));
        int role=RecipientRoutes.mode(row);
        LivingEntity user=actor==null ? source : actor;
        LivingEntity target;
        if (role==RecipientRoutes.SELF && actor!=null) target=actor;
        else if (role==RecipientRoutes.OTHER || role==RecipientRoutes.SELF)
            target=UseGrants.first(level,user,origin,normal);
        else target=RecipientRoutes.resolve(role,user,role==RecipientRoutes.OWNER ?
                UseGrants.first(level,user,origin,normal) : null,origin);
        var installer=level.getServer().getPlayerList().getPlayer(owner);
        return allowed(actor,target,row) && allowed(installer,target,row) && CarrierEffects.apply(source,target,spec);
    }

    static String hint(CompoundTag state) {
        return "触发时机 · "+TriggerRoutes.label(state)+"，给谁 · "+RecipientRoutes.label(state)
                +(state.getBoolean(PRINT) ? "。创造拓印，切除不掉纸。" : "。切回普通效果纸后可重新选择。");
    }

    private static List<Source> sources(Focus f) {
        var out=new ArrayList<Source>();
        if (f.item()) {
            var stack=f.stack();
            if (stack.getCount()!=1) return out;
            var root=ConceptRules.data(stack);
            if (root==null) return out;
            if (stack.getItem() instanceof JsonTraitPaperItem && isEffect(root)
                    && !ConceptItemGrafting.hasAnyGraft(stack) && MiningGrants.on(stack)==null
                    && !ConceptBladeAttachment.isAttached(stack))
                out.add(new Source("paper/"+root.hashCode(),root,-1));
            var grafts=ConceptItemGrafting.getGraftedTraitsTag(stack);
            int hash=0;
            for (int i=0;i<grafts.size();i++) {
                var row=grafts.getCompound(i).getCompound("paperTag");
                if (!isEffect(row)) continue;
                if (hash==0) hash=grafts.hashCode();
                out.add(new Source("item/"+i+"/"+hash,row,i));
            }
        } else if (f.block()) BlockSkillGrafts.listDoses(f,out);
        else if (f.target() instanceof LivingEntity) DoseMemory.listDoses(f,out);
        return out;
    }

    private static String editor(Focus f,Source source,boolean recipient) {
        int mode=recipient ? RecipientRoutes.mode(source.tag) : TriggerRoutes.mode(source.tag);
        return DirectionRules.EDIT+(recipient ? "recipient:" : f.block() ? "blockedge:" : "landing:")
                +mode+":direct/dose/"+source.token;
    }

    static void list(Focus f,List<TraitEntry> rows) {
        for (var source:sources(f)) {
            var tag=source.tag;
            String id=tag.getString(TAG_EFFECT_ID);
            String title=CarrierEffects.effectLabel(tag);
            String hint=source.index==-1 ? "贴出时生效。贴方块沿用对象，触发时机在方块上选。"
                    : source.index==-3 ? "只改对象仍会常驻。选主动才改用技能键。"
                    : source.index==-2 ? "只改对象保留方块原有触发。"
                    : "只改这一条效果。切回普通纸后可重新选择。";
            String role=f.block() ? "对方取贴纸面前的生物。" : "受击选对方给攻击者，进食选对方给喂食者。";
            rows.add(new TraitEntry(KIND_RULE,0,editor(f,source,true),"[给谁] "+title+" · "+RecipientRoutes.label(tag),
                    hint+"\n"+role,false,id));
            rows.add(new TraitEntry(KIND_RULE,0,editor(f,source,false),"[接法] "+title+" · "+TriggerRoutes.label(tag),
                    (f.block() ? "可改为通电、断电、打开或踩踏。" : "可改为命中、主动、受击或落地。")+"\n"+hint,false,id));
        }
    }

    static boolean configure(Focus f,String request) {
        if (!request.contains(":direct/dose/")) return false;
        int choice=request.charAt(request.length()-1)-'0';
        if (choice<0 || choice>5) return false;
        boolean recipient=request.startsWith(DirectionRules.EDIT+"recipient:");
        for (var source:sources(f)) {
            if (!request.equals(editor(f,source,recipient)+"/"+choice)) continue;
            var tag=source.tag.copy();
            if (recipient) RecipientRoutes.set(tag,choice);
            else TriggerRoutes.set(tag,f.block() && choice!=0 ? 10+choice : choice);
            if (tag.equals(source.tag)) return true;
            if (source.index==-1) {
                ConceptRules.replace(f.stack(),tag);
                return true;
            }
            if (source.index==-2) return BlockSkillGrafts.rerouteDose(f,source.token,tag);
            if (source.index==-3) return DoseMemory.rerouteDose(f,source.token,tag);
            // Commit both changes together, leaving every other graft and component intact.
            var copy=f.stack().copy();
            if (ConceptItemGrafting.ungraftAt(copy,source.index,"效果纸").isEmpty() || !installItem(copy,tag)) return false;
            ConceptRules.replace(f.stack(),ConceptRules.data(copy).copy());
            return true;
        }
        return false;
    }

    // Armour is an extra live event source only for opted-in ordinary doses.
    // Never replay unrelated tool recordings that happen to share the same item.
    static CompoundTag worn(ItemStack stack) {
        var grants=MiningGrants.on(stack);
        if (grants==null) return null;
        CompoundTag selected=null;
        for (String key:grants.getAllKeys()) {
            if (!key.startsWith(Part.USE_STATUS.prefix)) continue;
            var state=grants.getCompound(key);
            if (dose(state)==null) continue;
            if (selected==null) selected=new CompoundTag();
            selected.put(key,state);
        }
        return selected;
    }

    static CompoundTag dose(CompoundTag state) {
        var rows=HitEffects.read(state);
        if (rows.size()!=1) return null;
        var row=rows.getCompound(0);
        return isEffect(row) ? row : null;
    }

    private static CompoundTag mount(CompoundTag grants,CompoundTag tag,boolean block,boolean returnable) {
        var row=BlockSkillGrafts.sanitize(tag);
        if (!isEffect(row)) return null;
        String id=row.getString(TAG_EFFECT_ID);
        var type=BuiltInRegistries.MOB_EFFECT.get(ResourceLocation.tryParse(id));
        if (type==null) return null;
        row.putBoolean("self",DirectionRules.effectSelf(row,type.isBeneficial()));
        var rows=new ListTag();
        rows.add(row);
        var state=new CompoundTag();
        state.putString(TAG_SOURCE_ITEM_ID,id);
        if (!returnable) state.putBoolean(PRINT,true);
        int mode=TriggerRoutes.mode(tag);
        // Hand and world events have different meanings. Do not silently turn a
        // projectile choice into a step, or a melee choice into a redstone edge.
        if (block ? mode>=TriggerRoutes.STEP : mode<TriggerRoutes.STEP) TriggerRoutes.set(state,mode);
        RecipientRoutes.set(state,RecipientRoutes.mode(tag));
        HitEffects.write(state,rows);
        var next=grants==null ? new CompoundTag() : grants.copy();
        next.put(Part.USE_STATUS.prefix+UUID.randomUUID(),state);
        return next;
    }

    static boolean installItem(ItemStack item,CompoundTag tag) {
        if (item.getCount()!=1 || ConceptRules.special(item) || FluidBody.occupied(item)) return false;
        var next=mount(MiningGrants.on(item),tag,false,true);
        if (next==null) return false;
        ConceptRules.write(item).put(MiningGrants.MOUNT,next);
        return true;
    }

    static boolean install(Focus f,CompoundTag tag,boolean returnable) {
        if (f.item()) return installItem(f.stack(),tag);
        if (f.target() instanceof LivingEntity target && !allowed(f.actor(),target,tag)) return false;
        var next=mount(MiningGrants.read(f),tag,f.block(),returnable);
        return next!=null && MiningGrants.store(f,next);
    }

    // Remember an old installation only when changing its trigger. Returning to
    // Default must restore its native renewal or block listeners, not a new skill.
    static boolean migrate(Focus f,CompoundTag tag,boolean returnable,UUID owner) {
        var grants=MiningGrants.read(f);
        var next=mount(grants,tag,f.block(),returnable);
        if (next==null) return false;
        for (String key:next.getAllKeys()) {
            if (grants!=null && grants.contains(key)) continue;
            var state=next.getCompound(key);
            state.putBoolean(ORIGINAL,true);
            if (owner!=null) state.putUUID(OWNER,owner);
        }
        return MiningGrants.store(f,next);
    }

    static boolean restore(Focus f,String key,CompoundTag grants) {
        var state=grants.getCompound(key);
        var row=dose(state);
        if (row==null) return false;
        var paper=BlockSkillGrafts.sanitize(row);
        RecipientRoutes.set(paper,RecipientRoutes.mode(state));
        if (f.block()) {
            if (!state.hasUUID(OWNER) || !BlockSkillGrafts.restoreDose(f,paper,state.getUUID(OWNER),
                    !state.getBoolean(PRINT),UseGrants.face(state))) return false;
        } else if (!(f.target() instanceof LivingEntity living) || !DoseMemory.restore(living,paper)) return false;
        var next=grants.copy();
        next.remove(key);
        return MiningGrants.store(f,next);
    }

    static boolean migrated(CompoundTag state) {
        return state.getBoolean(ORIGINAL) && dose(state)!=null;
    }

    static ItemStack sheet(CompoundTag state,CompoundTag row) {
        if (state.getBoolean(PRINT)) return ItemStack.EMPTY;
        var paper=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        ConceptRules.replace(paper,BlockSkillGrafts.sanitize(row));
        return paper;
    }

    static boolean clearPrint(Focus f,String key) {
        if (!f.block() || !key.startsWith(ToolRatings.PREFIX+"take/"+Part.USE_STATUS.prefix)) return false;
        String ticket=key.substring(ToolRatings.PREFIX.length()+5);
        var grants=MiningGrants.read(f);
        if (grants==null) return false;
        var state=grants.getCompound(ticket);
        if (!state.getBoolean(PRINT) || dose(state)==null || ItemPowerActivation.inUse(state)) return false;
        var next=grants.copy();
        next.remove(ticket);
        return MiningGrants.store(f,next);
    }
}
