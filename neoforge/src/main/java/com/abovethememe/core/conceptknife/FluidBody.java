package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A portable fluid is identified by the registry id of its source, never by a water/lava tag.
 * The world keeps its real blocks. Only the contact callback sees the borrowed fluid state. */
public final class FluidBody {
    private FluidBody() {}
    public static final String KEY="fluid_body:";
    private static final Set<String> FAILED=new HashSet<>();
    private static final ThreadLocal<Boolean> CONTACT=new ThreadLocal<>();

    private static void failed(String path,Throwable error) {
        if (FAILED.add(path)) AboveTheMemeMod.LOGGER.warn("Fluid body callback failed for {}",path,error);
    }

    @Nullable public static Fluid source(Fluid raw) {
        if (raw==null || raw==Fluids.EMPTY || raw==Fluids.WATER || raw==Fluids.FLOWING_WATER
                || raw==Fluids.LAVA || raw==Fluids.FLOWING_LAVA) return null;
        try {
            var fluid=raw instanceof FlowingFluid flowing ? flowing.getSource() : raw;
            if (fluid==Fluids.WATER || fluid==Fluids.LAVA || fluid==Fluids.EMPTY || fluid==null
                    || !(fluid.getBucket() instanceof BucketItem bucket) || bucket instanceof MobBucketItem
                    || bucket.content!=fluid || net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid)==null) return null;
            var state=fluid.defaultFluidState();
            if (!state.isSource() || state.createLegacyBlock().getFluidState().getType()!=fluid) return null;
            return fluid;
        } catch (RuntimeException | LinkageError e) {
            failed(raw.getClass().getName(),e);
            return null;
        }
    }

    @Nullable public static Fluid fluid(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BucketItem bucket) || bucket instanceof MobBucketItem) return null;
        try {
            Fluid fluid=source(bucket.content);
            return fluid!=null && fluid.getBucket()==bucket ? fluid : null;
        } catch (RuntimeException | LinkageError e) { failed(bucket.getClass().getName(),e); return null; }
    }

    public static String key(Fluid fluid) { return KEY+net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid); }
    public static boolean matches(String k) { return k!=null && k.startsWith(KEY); }
    @Nullable public static Fluid resolve(String k) {
        if (!matches(k) || k.length()>256) return null;
        var id=ResourceLocation.tryParse(k.substring(KEY.length()));
        if (id==null || !net.minecraft.core.registries.BuiltInRegistries.FLUID.containsKey(id)) return null;
        var found=source(net.minecraft.core.registries.BuiltInRegistries.FLUID.get(id));
        return found!=null && key(found).equals(k) ? found : null;
    }
    @Nullable static Fluid from(ISeveredCapability cap) {
        if (cap==null || cap.getBorrowedBlockSpecials().isEmpty()) return null;
        for (String k:cap.getBorrowedBlockSpecials().keySet()) if (matches(k)) return resolve(k);
        return null;
    }
    @Nullable public static Fluid fluid(LivingEntity entity) {
        return from(SeveredCapabilityProvider.get(entity).orElse(null));
    }

    public static String name(String key) {
        Fluid f=resolve(key);
        if (f==null) return key;
        try {
            String text=f.getFluidType().getDescription().getString();
            if (!text.isBlank() && !text.startsWith("fluid_type.") && !text.startsWith("fluid.")
                    && !text.startsWith("block.") && !text.startsWith("item.")) return text;
            // Many packs only ship the bucket translation, even for placeable fluids.
            var bucket=f.getBucket();
            String label=bucket.getDescription().getString();
            if (!label.isBlank() && !label.equals(bucket.getDescriptionId())) {
                String name=label.replaceFirst("(?i)^(bucket of |桶装)","")
                        .replaceFirst("(?i)( bucket|桶)$","").trim();
                if (!name.isBlank()) return name;
            }
            var block=f.defaultFluidState().createLegacyBlock().getBlock();
            String blockText=block.getName().getString();
            if (!blockText.isBlank() && !blockText.equals(block.getDescriptionId())) return blockText;
        } catch (RuntimeException | LinkageError e) { failed(key+"/name",e); }
        return key.substring(key.indexOf(':',KEY.length())+1).replace('_',' ');
    }
    public static String hint(String key) {
        return "贴身化为"+name(key)+"，用空桶舀起，倒出仍是液态\n近战、踩踏或乘坐时按原液体的接触条件触发";
    }
    public static boolean paper(@Nullable CompoundTag tag) {
        return tag!=null && KIND_BLOCK_TRAIT.equals(tag.getString(TAG_PAPER_KIND))
                && tag.getInt(TAG_TRAIT_BIT)==ISeveredCapability.TRAIT_BLOCK_SPECIAL && matches(tag.getString(TAG_KEY_ID));
    }
    public static boolean conflicts(LivingEntity target,String key) {
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null) return false;
        for (String existing:cap.getBorrowedBlockSpecials().keySet()) {
            if (matches(existing)) return true;
            if (matches(key) && ("fluid_flow_water".equals(existing) || "fluid_flow_lava".equals(existing)
                    || "fluid_flow_fire".equals(existing))) return true;
        }
        return false;
    }

    @Nullable public static Component learn(LivingEntity target,ItemStack stack) {
        var tag=StackData.getTag(stack);
        if (!paper(tag) || ConceptItemGrafting.hasAnyGraft(stack) || !target.isAlive()
                || target instanceof Player player && PlayerBlockCaptivityManager.isPlayerCaptive(player)) return null;
        String k=tag.getString(TAG_KEY_ID);
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null || resolve(k)==null || conflicts(target,k)) return null;
        cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL,ISeveredCapability.PERMANENT_DURATION);
        cap.addBorrowedBlockSpecial(k,"");
        cap.setLiquidSolidifyTicks(0);
        SeveredCapabilityProvider.syncToPersistentData(target,cap);
        ConceptKnifeDispatcher.syncSever(target);
        target.refreshDimensions();
        return Component.literal("流体化身 · "+name(k));
    }

    static ItemStack make(Fluid fluid) {
        return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL,key(fluid),name(key(fluid)));
    }
    static CompoundTag sanitize(CompoundTag tag) {
        if (!paper(tag)) return new CompoundTag();
        String k=tag.getString(TAG_KEY_ID);
        var f=resolve(k);
        if (f!=null) return StackData.getOrCreateTag(make(f)).copy();
        // Allow recovery when a pack no longer provides the original registry entry.
        if (k.length()>256 || ResourceLocation.tryParse(k.substring(KEY.length()))==null) return new CompoundTag();
        return StackData.getOrCreateTag(JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL,k,k)).copy();
    }
    public static boolean occupied(ItemStack stack) {
        return stack!=null && StackData.hasTag(stack) && (StackData.getTag(stack).contains(LivingLiquefactionHandler.TAG_LIQUID_MOB_ID)
                || StackData.getTag(stack).contains(LivingLiquefactionHandler.TAG_LIQUID_PLAYER_TOKEN));
    }
    private static boolean eligible(ItemStack stack) {
        return !StackData.hasTag(stack) && !stack.isEmpty() && !ConceptBladeAttachment.isAttached(stack);
    }
    static void describe(ItemStack stack,List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        if (!eligible(stack)) return;
        var f=fluid(stack);
        if (f==null) return;
        var k=key(f);
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                0,k,"[流体化身] "+name(k),"消耗一桶原液，返还空桶\n"+hint(k),false,
                String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))));
    }
    static ItemStack sever(ItemStack donor,String key) {
        if (!eligible(donor) || donor.getCount()!=1) return ItemStack.EMPTY;
        var f=fluid(donor);
        if (f==null || !key(f).equals(key)) return ItemStack.EMPTY;
        var sheet=make(f);
        donor.shrink(1);
        return sheet;
    }

    /** Remove exactly one freestanding source. Never drain a waterlogged inventory or a flowing clone. */
    static boolean extract(ServerLevel level,BlockPos pos,String k,@Nullable ServerPlayer player) {
        var state=level.getBlockState(pos);
        var fs=state.getFluidState();
        var f=resolve(k);
        if (f==null || !fs.isSource() || fs.getType()!=f || !(state.getBlock() instanceof LiquidBlock)
                || state.hasBlockEntity() || BlockMechanicManager.hasFlag(level,pos,BlockMechanicManager.BLOCK_FLOW_CLONE)
                || player!=null && (!player.mayBuild() || !level.mayInteract(player,pos))) return false;
        var sheet=make(f);
        if (!level.setBlockAndUpdate(pos,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState())
                || level.getFluidState(pos).getType()==f) return false;
        if (player==null || !player.getInventory().add(sheet)) Block.popResource(level,pos,sheet);
        return true;
    }

    /** Match native timing. Some mods implement chemistry on LiquidBlock, others on FluidType.move. */
    static void touch(ServerLevel level,BlockPos pos,Fluid source,LivingEntity target) {
        if (CONTACT.get()!=null || target.level()!=level || !target.isAlive() || target.isSpectator()
                || !level.isLoaded(pos) || target instanceof Player p && p.isCreative()) return;
        var state=source.defaultFluidState();
        CONTACT.set(true);
        try {
            try {
                state.createLegacyBlock().entityInside(level,pos,target);
            } catch (RuntimeException | LinkageError e) { failed(key(source)+"/block",e); }
            if (target.isAlive() && target.level()==level) {
                try {
                    state.move(target,Vec3.ZERO,0.08D);
                } catch (RuntimeException | LinkageError e) { failed(key(source)+"/movement",e); }
            }
        } finally { CONTACT.remove(); }
    }

    static void contact(ServerLevel level,LivingEntity host,Fluid fluid) {
        if (host.isSpectator() || !LivingLiquefactionHandler.isActivelyLiquefied(host)) return;
        var area=host.getBoundingBox().inflate(.04,.02,.04);
        for (var other:level.getEntitiesOfClass(LivingEntity.class,area,e->e!=host && e.isAlive())) {
            if (!host.isAlive() || host.level()!=level) return;
            if (!canTouch(host,other) || fluid(other)==fluid) continue;
            touch(level,host.blockPosition(),fluid,other);
        }
    }

    static boolean canTouch(LivingEntity host,LivingEntity other) {
        if (other==host || other.isSpectator() || host.isAlliedTo(other) || other.isAlliedTo(host)
                || host.isPassengerOfSameVehicle(other)) return false;
        if (host instanceof ServerPlayer sp && !ConceptKnifeDispatcher.canPlayerConceptAttack(sp,other)) return false;
        if (host instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerUUID()!=null
                && LivingSkillActivation.protectedByOwner(host,other,pet.getOwnerUUID())) return false;
        return !(other instanceof net.minecraft.world.entity.OwnableEntity pet && host.getUUID().equals(pet.getOwnerUUID()));
    }

    static void hit(ServerLevel level,LivingIncomingDamageEvent event) {
        if (CONTACT.get()!=null || event.getAmount()<=0 || event.isCanceled()
                || !(event.getSource().getDirectEntity() instanceof LivingEntity attacker)
                || event.getSource().getEntity()!=attacker) return;
        var held=attacker.getMainHandItem();
        if (!StackData.hasTag(held) || !StackData.getTag(held).contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS)) return;
        var rows=ConceptItemGrafting.getGraftedTraitsTag(held);
        for (int i=0;i<Math.min(64,rows.size());i++) {
            var row=rows.getCompound(i);
            String k=row.getString("keyId");
            if (!matches(k)) continue;
            var data=row.getCompound("paperTag");
            if (!paper(data) || !k.equals(data.getString(TAG_KEY_ID))) continue;
            var f=resolve(k);
            var target=event.getEntity();
            if (f!=null && canTouch(attacker,target)) touch(level,target.blockPosition(),f,target);
        }
    }
}
