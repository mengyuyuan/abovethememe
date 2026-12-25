package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.UUID;

/** Persistent hosts such as boats, minecarts, frames and modded interactable entities. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class EntitySkillGrafts {
    private static final String KEY = "abovethememe:mounted_abilities";
    private static final int LIMIT = 32;

    private EntitySkillGrafts() {}

    static void lendItems(Entity host, BorrowedItemCallbacks.Session session) {
        if (host == null || !host.isAlive() || host instanceof LivingEntity) return;
        var root = host.getPersistentData();
        var data = root.getCompound(KEY);
        var list = data.getList("papers",Tag.TAG_COMPOUND);
        for (int i=0; i<Math.min(LIMIT,list.size()) && !session.stopped(); ++i) {
            var tag = list.getCompound(i);
            if (!ItemPowerActivation.lends(tag) && !ItemPowerActivation.spent(tag)) continue;
            session.use(tag,host,false);
            if (root.getCompound(KEY) != data || i >= list.size() || list.getCompound(i)!=tag) return;
            if (!ItemPowerActivation.spent(tag)) continue;
            list.remove(i--);
            if (list.isEmpty()) { root.remove(KEY); return; }
            data.putInt("cursor",Math.floorMod(data.getInt("cursor"),list.size()));
        }
    }

    static void patterns(Entity host,
                         java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.block.entity.BannerPattern>> patterns) {
        if (host==null || !host.isAlive() || host instanceof LivingEntity) return;
        var papers=host.getPersistentData().getCompound(KEY).getList("papers",Tag.TAG_COMPOUND);
        for (int i=0;i<Math.min(LIMIT,papers.size());i++) LoomPattern.add(papers.getCompound(i),patterns);
    }

    static void armors(Entity host, ArmorInheritance view) {
        if (host==null || !host.isAlive() || host instanceof LivingEntity) return;
        var root=host.getPersistentData();
        var data=root.getCompound(KEY);
        var papers=data.getList("papers",Tag.TAG_COMPOUND);
        for (int i=0;i<Math.min(LIMIT,papers.size());i++) {
            var tag=papers.getCompound(i);
            if (MountArmor.paper(tag)) view.offerMount(tag);
            if (!ArmorShell.paper(tag)) continue;
            view.offer(tag,() -> {},() -> {
                if (root.getCompound(KEY)!=data || !papers.remove(tag)) return;
                if (papers.isEmpty()) root.remove(KEY);
                else data.putInt("cursor",Math.floorMod(data.getInt("cursor"),papers.size()));
            });
        }
    }

    private static boolean ridingOnly(CompoundTag tag) {
        if (FluidBody.paper(tag)) return true;
        return UpgradePart.paper(tag) || MountArmor.paper(tag) || LoomPattern.paper(tag) || ArmorShell.paper(tag) || EquipmentLoans.passive(tag) || ItemPowerActivation.passiveOnly(tag);
    }

    /** A passenger touches the mounted fluid once per living tick. Dismounting ends contact immediately. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void riderContact(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity rider = Port.living(event);
        Entity host = rider.getVehicle();
        if (host==null || host instanceof LivingEntity || !host.isAlive() || !rider.isAlive() || rider.isSpectator()
                || !(rider.level() instanceof ServerLevel level) || host.level()!=level) return;
        CompoundTag root = host.getPersistentData();
        if (!root.contains(KEY,Tag.TAG_COMPOUND)) return;
        CompoundTag data = root.getCompound(KEY);
        if (!data.hasUUID("owner") || LivingSkillActivation.protectedByOwner(rider,rider,data.getUUID("owner"))) return;
        ListTag papers = data.getList("papers",Tag.TAG_COMPOUND);
        for (int i=0; i<Math.min(LIMIT,papers.size()); ++i) {
            var tag = papers.getCompound(i);
            if (!FluidBody.paper(tag)) continue;
            var source = FluidBody.resolve(tag.getString(JsonTraitPaperItem.TAG_KEY_ID));
            if (source==null || FluidBody.fluid(rider)==source) continue;
            FluidBody.touch(level,host.blockPosition(),source,rider);
            if (!host.isAlive() || rider.getVehicle()!=host || !rider.isAlive() || root.get(KEY)!=data) return;
        }
    }

    static void borrow(Entity host, EquipmentLoans.View view) {
        if (host == null || !host.isAlive() || host instanceof LivingEntity) return;
        var papers = host.getPersistentData().getCompound(KEY).getList("papers",Tag.TAG_COMPOUND);
        for (int i=0; i<Math.min(LIMIT,papers.size()); ++i) {
            var tag = papers.getCompound(i);
            if (EquipmentLoans.passive(tag) && tag.hasUUID("loanId")) view.add(tag.getUUID("loanId"),tag);
        }
    }

    private static int nextActive(ListTag papers, int cursor) {
        for (int i=0;i<papers.size();i++) {
            int index = Math.floorMod(cursor+i,papers.size());
            if (!ridingOnly(papers.getCompound(index))) return index;
        }
        return -1;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void specific(PlayerInteractEvent.EntityInteractSpecific event) {
        interact(event, event.getTarget());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void generic(PlayerInteractEvent.EntityInteract event) {
        interact(event, event.getTarget());
    }

    static ItemStack transferPart(ServerPlayer player,Entity host) {
        var root=host.getPersistentData();
        var data=root.getCompound(KEY);
        if (!data.hasUUID("owner") || !player.getUUID().equals(data.getUUID("owner")) && !player.hasPermissions(2))
            return ItemStack.EMPTY;
        var papers=data.getList("papers",Tag.TAG_COMPOUND);
        for (int i=0;i<papers.size();i++) {
            var sheet=papers.getCompound(i);
            if (sheet.getBoolean("creative") && !player.getAbilities().instabuild) continue;
            var result=UpgradeRelay.prepare(player,sheet);
            if (result.isEmpty()) continue;
            papers.remove(i);
            if (papers.isEmpty()) root.remove(KEY);
            else {
                int cursor=data.getInt("cursor");
                data.putInt("cursor",Math.floorMod(cursor-(i<cursor?1:0),papers.size()));
            }
            return result;
        }
        return ItemStack.EMPTY;
    }

    private static void interact(PlayerInteractEvent event, Entity host) {
        if (!event.getEntity().isShiftKeyDown() || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || !host.isAlive() || host.level() != player.level() || host instanceof LivingEntity
                || host instanceof PartEntity<?> || host instanceof ItemEntity || host instanceof Projectile) return;
        ItemStack hand = player.getMainHandItem();
        CompoundTag root = host.getPersistentData();
        boolean install = hand.getItem() instanceof JsonTraitPaperItem && !IngredientPower.paper(StackData.getTag(hand)) && BlockSkillGrafts.supports(StackData.getTag(hand))
                && BlockEssence.family(StackData.getTag(hand)) != BlockEssence.SWITCH;
        boolean cut = ConceptBladeAttachment.isConceptBlade(hand);
        if (!install && (!root.contains(KEY, Tag.TAG_COMPOUND) || (!hand.isEmpty() && !cut))) return;
        ServerLevel level = player.serverLevel();
        ((net.neoforged.bus.api.ICancellableEvent)event).setCanceled(true);
        com.abovethememe.port.Port.interactionResult(event, InteractionResult.CONSUME);
        if (!player.mayBuild() || !level.mayInteract(player, host.blockPosition())
                || !player.canInteractWithEntity(host, 0.5) || WorldConceptHandler.isInsideActiveTimeStop(level, player)
                || (host instanceof OwnableEntity owned && owned.getOwnerUUID() != null
                && !owned.getOwnerUUID().equals(player.getUUID()))) return;

        CompoundTag data = root.getCompound(KEY);
        ListTag papers = data.getList("papers", Tag.TAG_COMPOUND);
        UUID owner = data.hasUUID("owner") ? data.getUUID("owner") : player.getUUID();
        if ((install || cut) && !owner.equals(player.getUUID()) && !player.hasPermissions(2)) {
            message(player, "只有赋予者可以改动这处技能");
            return;
        }
        if (install) {
            CompoundTag clean = BlockSkillGrafts.sanitize(StackData.getTag(hand));
            if (clean.isEmpty() || (FluidBody.paper(clean) || UpgradePart.paper(clean) || MountArmor.paper(clean) || LoomPattern.paper(clean) || NativeMeal.paper(clean)) && ConceptItemGrafting.hasAnyGraft(hand)) return;
            if (papers.size() >= LIMIT) {
                message(player, "此处技能已满");
                return;
            }
            for (int i = 0; i < papers.size(); ++i) {
                CompoundTag other = papers.getCompound(i);
                if (BlockSkillGrafts.sameAbility(other,clean)) {
                    message(player, "已拥有这个技能");
                    return;
                }
            }
            if (ridingOnly(clean)) {
                if (!(host instanceof net.minecraft.world.entity.vehicle.Boat)
                        && !(host instanceof net.minecraft.world.entity.vehicle.AbstractMinecart) && !host.isVehicle()) {
                    message(player, "此特性需要载具。其他模组的载具请先让乘客上车，纸张已保留");
                    return;
                }
                if (!FluidBody.paper(clean)) clean.putUUID("loanId",UUID.randomUUID());
            }
            if (player.getAbilities().instabuild) clean.putBoolean("creative", true);
            papers.add(clean);
            data.put("papers", papers);
            data.putUUID("owner", owner);
            root.put(KEY, data);
            if (!player.getAbilities().instabuild) hand.shrink(1);
            message(player, "已赋予 " + host.getDisplayName().getString() + (FluidBody.paper(clean)
                    ? " · 乘客接触" + FluidBody.name(clean.getString(JsonTraitPaperItem.TAG_KEY_ID)) + "，赋予者豁免，潜行持刀右键取回" : UpgradePart.paper(clean)
                    ? " · 副手概念刀，主手单件物品，潜行右键移植组件" : NativeMeal.paper(clean)
                    ? " · 潜行空主手右键食用一份，潜行持刀右键取回" : ridingOnly(clean)
                    ? " · 乘坐时生效，潜行持刀右键取回" : " · 潜行空手右键轮流释放，潜行持刀右键取回"));
        } else if (!papers.isEmpty() && cut) {
            if (ItemPowerActivation.inUse(papers.getCompound(papers.size()-1))) return;
            ItemStack paper = paper(papers.getCompound(papers.size() - 1));
            papers.remove(papers.size() - 1);
            if (papers.isEmpty()) root.remove(KEY);
            else data.putInt("cursor", Math.floorMod(data.getInt("cursor"), papers.size()));
            if (!paper.isEmpty() && !PaperCargo.storeCut(player, paper)) player.drop(paper, false);
            message(player, "已切回最近赋予的技能 · 剩余 " + papers.size());
        } else if (!papers.isEmpty() && hand.isEmpty()) {
            long now = level.getGameTime();
            if (now < data.getLong("ready")) return;
            int index = nextActive(papers,data.getInt("cursor"));
            if (index < 0) return;
            var serving=papers.getCompound(index);
            if (NativeMeal.paper(serving)) {
                data.putLong("ready",now+1);
                var outcome=NativeMealUse.serve(player,serving);
                if (outcome==NativeMealUse.Serving.FAILED) {
                    message(player,"现在无法食用，餐点已保留");
                    return;
                }
                if (outcome==NativeMealUse.Serving.USED) papers.remove(index);
                int next=outcome==NativeMealUse.Serving.RETAINED ? index+1 : index;
                if (papers.isEmpty()) root.remove(KEY);
                else data.putInt("cursor",next%papers.size());
                return;
            }
            data.putLong("ready", now + 20);
            CompoundTag mounted = papers.getCompound(index);
            boolean fired = HeldItemPower.fromCarrier(host, player, mounted,
                    () -> host.isAlive() && host.level() == level && root.getCompound(KEY) == data
                            && index < papers.size() && papers.getCompound(index) == mounted,
                    () -> {
                        if (!ItemPowerActivation.spent(mounted)) return;
                        papers.remove(index);
                        if (papers.isEmpty()) root.remove(KEY);
                        else {
                            int cursor = data.getInt("cursor");
                            data.putInt("cursor", Math.floorMod(cursor - (index < cursor ? 1 : 0), papers.size()));
                        }
                    },
                    () -> BlockSkillGrafts.cast(level, host.getBoundingBox().getCenter(), owner, player,
                            mounted, player.getLookAngle()));
            if (!host.isAlive() || root.getCompound(KEY) != data) return;
            if (ItemPowerActivation.spent(mounted)) {
                papers.remove(index);
                if (papers.isEmpty()) {
                    root.remove(KEY);
                    message(player, "已耗尽此物品权能");
                    return;
                }
                data.putInt("cursor", index % papers.size());
            } else {
                data.putInt("cursor", (index + 1) % papers.size());
            }
            if (!fired) {
                data.putLong("ready", now + 3);
                message(player, "当前技能缺少可用目标或来源模组");
            }
        }
    }

    private static void message(ServerPlayer player, String text) {
        ConceptSight.tell(player, Component.literal(text).withStyle(ChatFormatting.AQUA), true);
    }

    private static ItemStack paper(CompoundTag tag) {
        CurioInheritance.detach(tag);
        if (tag.getBoolean("creative") || ItemPowerActivation.inUse(tag) || ItemPowerActivation.spent(tag)) return ItemStack.EMPTY;
        CompoundTag clean = BlockSkillGrafts.sanitize(tag);
        if (clean.isEmpty()) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        StackData.setTag(stack, clean);
        return stack;
    }

    @SubscribeEvent
    public static void removed(EntityLeaveLevelEvent event) {
        Entity host = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || host.getRemovalReason() != Entity.RemovalReason.KILLED
                || host instanceof LivingEntity || host instanceof ItemEntity || !host.getPersistentData().contains(KEY)) return;
        ListTag papers = host.getPersistentData().getCompound(KEY).getList("papers", Tag.TAG_COMPOUND);
        host.getPersistentData().remove(KEY);
        for (int i = 0; i < Math.min(LIMIT, papers.size()); ++i) {
            ItemStack stack = paper(papers.getCompound(i));
            if (!stack.isEmpty()) level.addFreshEntity(new ItemEntity(level, host.getX(), host.getY(), host.getZ(), stack));
        }
    }
}
