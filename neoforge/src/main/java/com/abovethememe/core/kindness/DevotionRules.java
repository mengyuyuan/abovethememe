package com.abovethememe.core.kindness;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.MachineAutomation;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.bus.api.Event;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** A paper is a revocable handle to one of a donor's choices. No inventory is stored on paper. */
public final class DevotionRules implements RuleLayer {
    private static final GameProfile COURIER=new GameProfile(UUID.fromString("10eb95f9-2e6d-4817-b413-77e47762add6"),"[Alms]");
    private static final String TAG="abovethememe:devotion_";
    private static final String BOX_STAMP=TAG+"chest";
    private record Link(String key,String name,String hint) {}
    private static final List<Link> LINKS=List.of(
            new Link("to","受赠者","暂时停止赠物和援护。贴给生物或未上锁的普通单箱，重定向奉献。"),
            new Link("what","奉献的内容","停止赠物。贴给一件普通食物或材料，只送同类物品。"),
            new Link("will","无法拒绝的意愿","仅潜行时奉献，生物需被牵引。贴给物品改为手持同类时奉献。"),
            new Link("judge","善恶标准","立即平等援护敌友。贴给生物改成只帮助其同类。"),
            new Link("pain","代受痛苦","停止代受。贴给一个生物后，仅为它分担伤害。"),
            new Link("last","最后的奉献","飞升前多等十秒。贴给副手一朵虞美人，消耗它代为凋零一次。")
    );

    @Override public String prefix() { return "devotion:"; }

    private static boolean allowed(ServerPlayer actor,LivingEntity donor) {
        if (donor.level()!=actor.level() || !donor.isAlive() || donor.isSpectator()) return false;
        if (actor==donor) return true;
        if (actor.distanceToSqr(donor)>144 || !actor.serverLevel().mayInteract(actor,donor.blockPosition())
                || !ConceptKnifeDispatcher.canConceptKnifeCut(actor,donor)) return false;
        if (donor instanceof Player other) return other.isShiftKeyDown();
        return !(donor instanceof OwnableEntity pet) || pet.getOwnerUUID()==null || pet.getOwnerUUID().equals(actor.getUUID());
    }

    private static boolean available(ServerPlayer actor,LivingEntity donor) {
        return allowed(actor,donor) && KindnessCapabilityProvider.get(donor)
                .map(c->(c.isInfected() || c.isSwordHost()) && !c.isFullyTransformed()).orElse(false);
    }

    @Override public void list(Focus f,List<TraitEntry> entries) {
        if (!(f.target() instanceof LivingEntity d) || !available(f.actor(),d)) return;
        for (Link l:LINKS) {
            if (!visible(d,l.key)) continue;
            String label=d.getPersistentData().contains(TAG+l.key)?"重新裁定 · ":"";
            row(entries,l.key,"[善良] "+label+l.name,l.hint+" 贴回原主可复原。");
        }
    }

    private static boolean visible(LivingEntity d,String key) {
        return !("what".equals(key) && !(d instanceof Player))
                && !("last".equals(key) && (!(d instanceof Player) || link(d,key).contains("Flower")));
    }

    @Override public ItemStack cut(Focus f,String key) {
        if (!(f.target() instanceof LivingEntity donor) || !available(f.actor(),donor) || !visible(donor,key)) return ItemStack.EMPTY;
        for (Link l:LINKS) if (l.key.equals(key)) {
            UUID id=UUID.randomUUID();
            var note=new CompoundTag();
            note.putUUID("Ticket",id);
            donor.getPersistentData().put(TAG+key,note);
            var sheet=paper(key,l.name+" · "+donor.getName().getString(),l.hint+" 在原主附近使用，贴回原主可复原。");
            var data=StackData.getOrCreateTag(sheet);
            data.putUUID("Donor",donor.getUUID());
            data.putUUID("Ticket",id);
            return sheet;
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var data=StackData.getTag(paper);
        if (data==null || !data.hasUUID("Donor") || !data.hasUUID("Ticket")) return false;
        var actor=f.actor();
        var id=data.getUUID("Donor");
        var source=actor.getUUID().equals(id)?actor:f.level().getEntity(id);
        if (!(source instanceof LivingEntity d) || !available(actor,d)) return false;
        var old=link(d,key);
        if (!old.hasUUID("Ticket") || !old.getUUID("Ticket").equals(data.getUUID("Ticket"))) return false;
        if (f.target()==d) {
            d.getPersistentData().remove(TAG+key);
            return true;
        }
        var state=new CompoundTag();
        if ("to".equals(key) && f.block()) {
            var box=permittedChest(actor,f.pos());
            if (box==null || f.pos().distToCenterSqr(d.position())>144) return false;
            var tag=box.getPersistentData();
            if (!tag.hasUUID(BOX_STAMP)) {
                tag.putUUID(BOX_STAMP,UUID.randomUUID());
                box.setChanged();
            }
            state.putUUID("Chest",tag.getUUID(BOX_STAMP));
            state.putLong("Pos",f.pos().asLong());
            state.putString("Dim",f.level().dimension().location().toString());
            state.putUUID("Actor",actor.getUUID());
        } else if (f.target() instanceof LivingEntity target && allowed(actor,target)) {
            switch (key) {
                case "to","pain" -> state.putUUID("Recipient",target.getUUID());
                case "judge" -> state.putString("Kind",BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString());
                default -> { return false; }
            }
        } else if (("what".equals(key) || "will".equals(key)) && f.item()) {
            if ("what".equals(key) && !KindnessStageHandler.canOffer(f.stack(),true)) return false;
            state.putString("Item",itemId(f.stack()));
        } else if ("last".equals(key) && f.item() && f.stack().is(Items.POPPY) && !StackData.hasTag(f.stack())) {
            f.stack().shrink(1);
            state.putBoolean("Flower",true);
        } else return false;
        d.getPersistentData().put(TAG+key,state);
        ConceptSight.tell(actor, Component.literal("「"+d.getName().getString()+"」的奉献规则已改变。"),true);
        return true;
    }

    private static String itemId(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }

    private static CompoundTag link(LivingEntity d,String key) {
        return d.getPersistentData().getCompound(TAG+key);
    }

    static boolean willing(LivingEntity d) {
        if (!d.getPersistentData().contains(TAG+"will")) return true;
        var tag=link(d,"will");
        if (tag.hasUUID("Ticket")) return d instanceof Mob mob?mob.isLeashed():d.isShiftKeyDown();
        String item=tag.getString("Item");
        return itemId(d.getMainHandItem()).equals(item) || itemId(d.getOffhandItem()).equals(item);
    }

    static boolean accepts(LivingEntity d,LivingEntity target,boolean universal) {
        if (target==d || target.isSpectator() || !target.isAlive()) return false;
        if (d.getPersistentData().contains(TAG+"to")) {
            var to=link(d,"to");
            if (!to.hasUUID("Recipient") || !to.getUUID("Recipient").equals(target.getUUID())) return false;
            if (!d.getPersistentData().contains(TAG+"judge")) return true;
        }
        if (d.getPersistentData().contains(TAG+"judge")) {
            var rule=link(d,"judge");
            return rule.hasUUID("Ticket") || rule.getString("Kind").equals(BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString());
        }
        return KindnessStageHandler.isFriendlyOrKind(target) || universal && target instanceof Enemy;
    }

    static boolean canShield(LivingEntity d,LivingEntity target) {
        if (!d.getPersistentData().contains(TAG+"pain")) return true;
        var tag=link(d,"pain");
        return tag.hasUUID("Recipient") && tag.getUUID("Recipient").equals(target.getUUID());
    }

    static boolean sharesXp(LivingEntity d) { return !d.getPersistentData().contains(TAG+"what"); }

    static boolean offers(LivingEntity d,ItemStack stack) {
        return !d.getPersistentData().contains(TAG+"what") || itemId(stack).equals(link(d,"what").getString("Item"));
    }

    static boolean waitingForFlower(LivingEntity d) {
        return link(d,"last").hasUUID("Ticket");
    }

    static boolean useFlower(LivingEntity d) {
        if (!link(d,"last").getBoolean("Flower")) return false;
        d.getPersistentData().remove(TAG+"last");
        if (d instanceof ServerPlayer player) ConceptSight.chat(player, Component.literal("那朵虞美人替你凋零了。"));
        return true;
    }

    static boolean redirected(LivingEntity d) {
        return d.getPersistentData().contains(TAG+"to") || d.getPersistentData().contains(TAG+"judge");
    }

    static boolean hasChest(LivingEntity d) { return link(d,"to").hasUUID("Chest"); }

    private static @Nullable ChestBlockEntity permittedChest(ServerPlayer actor,BlockPos pos) {
        ServerLevel sl=actor.serverLevel();
        if (!actor.isAlive() || actor.isSpectator() || !actor.mayBuild() || !sl.hasChunkAt(pos)
                || !sl.getWorldBorder().isWithinBounds(pos) || !sl.mayInteract(actor,pos)
                || !sl.getBlockState(pos).is(Blocks.CHEST)
                || sl.getBlockState(pos).getValue(ChestBlock.TYPE)!=ChestType.SINGLE
                || MachineAutomation.closed(sl,pos) || ChestBlock.isChestBlockedAt(sl,pos)
                || !(sl.getBlockEntity(pos) instanceof ChestBlockEntity box) || !box.canOpen(actor)
                || box.saveWithoutMetadata(com.abovethememe.port.Port.registries()).contains("LootTable")) return null;
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        // Do not reenter the actor's knife/paper use event or borrow their operator permissions.
        var courier=FakePlayerFactory.get(sl,COURIER);
        courier.setPos(actor.position());
        if (!sl.mayInteract(courier,pos)) return null;
        var event=CommonHooks.onRightClickBlock(courier,InteractionHand.MAIN_HAND,pos,hit);
        return event.isCanceled() || event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE || event.getUseItem()==net.neoforged.neoforge.common.util.TriState.FALSE
                || sl.getBlockEntity(pos)!=box?null:box;
    }

    /** The linked chest is a local endpoint. Never load a chunk or recreate stock in a replacement chest. */
    static @Nullable ChestBlockEntity chest(ServerLevel level,LivingEntity d) {
        var dest=link(d,"to");
        if (!dest.hasUUID("Chest") || !dest.hasUUID("Actor")
                || !level.dimension().location().toString().equals(dest.getString("Dim"))) return null;
        var at=BlockPos.of(dest.getLong("Pos"));
        if (at.distToCenterSqr(d.position())>144) return null;
        var owner=dest.getUUID("Actor");
        var actor=d instanceof ServerPlayer sp && sp.getUUID().equals(owner)?sp:level.getPlayerByUUID(owner);
        if (!(actor instanceof ServerPlayer player)) return null;
        var box=permittedChest(player,at);
        if (box==null || !box.getPersistentData().hasUUID(BOX_STAMP)
                || !dest.getUUID("Chest").equals(box.getPersistentData().getUUID(BOX_STAMP))) return null;
        return box;
    }

    static boolean put(ChestBlockEntity chest,ItemStack item,LivingEntity donor) {
        for (int i=0;i<chest.getContainerSize();i++) {
            var existing=chest.getItem(i);
            if (existing.isEmpty()) chest.setItem(i,item.copy());
            else if (ItemStack.isSameItemSameComponents(existing,item) && existing.getCount()+item.getCount()
                    <=Math.min(existing.getMaxStackSize(),chest.getMaxStackSize())) existing.grow(item.getCount());
            else continue;
            chest.setChanged();
            Vec3 from=donor.getEyePosition(), line=Vec3.atCenterOf(chest.getBlockPos()).subtract(from);
            for (int j=0;j<12;j++) {
                Vec3 p=from.add(line.scale(j/12.0));
                ConceptSight.particles((ServerLevel)donor.level(), ParticleTypes.END_ROD,p.x,p.y,p.z,1,0,0,0,0);
            }
            return true;
        }
        return false;
    }
}
