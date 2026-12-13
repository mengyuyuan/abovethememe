package com.abovethememe.core.kindness;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.sin.SinScoreTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Comparator;
import java.util.UUID;

/** A gift stays ordinary food or a tool. The donor alone keeps proof of the original and the recipient. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class KindnessAid {
    private KindnessAid() {}
    private static final String RECEIPTS="abovethememe:given_alms";
    private static final String SEAL="abovethememe:return_to_donor";
    private static final String BROKEN="abovethememe:broken_pick";
    private static final String LAST_GUARD="abovethememe:shielded_at";
    private static final int MAX_GIFTS=24;

    @SubscribeEvent public static void brokenTool(PlayerDestroyItemEvent event) {
        if (event.getEntity().level() instanceof ServerLevel level && event.getOriginal().getItem() instanceof PickaxeItem)
            event.getEntity().getPersistentData().putLong(BROKEN,level.getGameTime()+400);
    }

    static boolean marked(ItemStack stack) {
        return StackData.hasTag(stack) && StackData.getTag(stack).contains(SEAL,Tag.TAG_COMPOUND);
    }

    @SubscribeEvent public static void explain(ItemTooltipEvent event) {
        if (!marked(event.getItemStack())) return;
        var tag=StackData.getTag(event.getItemStack()).getCompound(SEAL);
        event.getToolTip().add(Component.literal("「"+tag.getString("Name")+"」赠予的原物").withStyle(ChatFormatting.GOLD));
        event.getToolTip().add(Component.literal("由收礼者在飞升倒数时，持原物右键赠予者。").withStyle(ChatFormatting.GRAY));
    }

    static boolean needsPick(Player p) {
        var hand=p.getMainHandItem();
        if (hand.getItem() instanceof PickaxeItem && hand.getMaxDamage()-hand.getDamageValue()<=3) return true;
        return p.getPersistentData().getLong(BROKEN)>p.level().getGameTime()
                && p.getInventory().items.stream().noneMatch(s->s.getItem() instanceof PickaxeItem);
    }

    private static boolean plainPick(ItemStack stack) {
        if (!(stack.is(Items.WOODEN_PICKAXE) || stack.is(Items.STONE_PICKAXE) || stack.is(Items.IRON_PICKAXE))) return false;
        return !StackData.hasCustomHoverName(stack) && !stack.isEnchanted()
                && !stack.has(net.minecraft.core.component.DataComponents.UNBREAKABLE)
                && stack.getMaxDamage()-stack.getDamageValue()>3 && (!StackData.hasTag(stack)
                || StackData.getTag(stack).size()==1 && StackData.getTag(stack).contains("Damage"));
    }

    private static boolean hungry(Player p) { return p.getFoodData().getFoodLevel()<=14; }

    public static boolean canHelp(ServerPlayer donor,LivingEntity target) {
        return target instanceof ServerPlayer other && (hungry(other) || needsPick(other))
                && donor.distanceToSqr(other)<=100 && donor.hasLineOfSight(other);
    }

    /** Sort by actual need rather than by entity load order. */
    static double priority(LivingEntity e) {
        double health=e.getHealth()/Math.max(1,e.getMaxHealth());
        if (e instanceof Player p) {
            if (hungry(p)) return p.getFoodData().getFoodLevel()-20;
            if (needsPick(p)) return -2;
            return health;
        }
        return 2+health;
    }

    static int slot(Player donor,LivingEntity target,boolean universal,boolean urgent) {
        boolean pick=target instanceof Player p && needsPick(p);
        boolean food=target instanceof Player p && hungry(p);
        int candidate=-1,tool=-1;
        var inventory=donor.getInventory().items;
        for (int i=0;i<inventory.size();i++) {
            var s=inventory.get(i);
            if (s.isEmpty() || !DevotionRules.offers(donor,s) || marked(s)) continue;
            if (pick && plainPick(s) && s!=donor.getMainHandItem() && tool<0) tool=i;
            if (!KindnessStageHandler.canOffer(s,universal)) continue;
            if (food && StackData.isEdible(s) && !StackData.hasTag(s) && s.getItem().getFoodProperties(s,target)!=null
                    && s.getItem().getFoodProperties(s,target).effects().isEmpty()) return i;
            if (!urgent && candidate<0) candidate=i;
        }
        return tool>=0?tool:candidate;
    }

    /** Direct delivery to an empty slot. Neither a passer-by nor a hopper can claim someone's receipt. */
    public static boolean offer(ServerPlayer donor,ServerPlayer other,boolean urgent) {
        if (donor==other || donor.level()!=other.level() || !donor.isAlive() || donor.isSpectator() || !other.isAlive()
                || other.isSpectator() || donor.distanceToSqr(other)>100 || !donor.hasLineOfSight(other)
                || !DevotionRules.willing(donor) || KindnessManager.isWorldContained(donor.serverLevel())) return false;
        var cap=KindnessCapabilityProvider.get(donor).orElse(null);
        if (cap==null || !(cap.isInfected() || cap.isSwordHost()) || cap.getStage()<2 || (!urgent && cap.getStage()<3)) return false;
        boolean universal=cap.getKindnessProgress()>=85;
        if (!DevotionRules.accepts(donor,other,universal)) return false;
        int empty=other.getInventory().getFreeSlot();
        if (empty<0) return false;
        int i=slot(donor,other,universal,urgent);
        if (i<0) return false;
        var item=donor.getInventory().getItem(i);
        var copy=item.copyWithCount(1);
        UUID ticket=UUID.randomUUID();
        var receipt=new CompoundTag();
        receipt.putUUID("Id",ticket);
        receipt.putUUID("Receiver",other.getUUID());
        receipt.put("Item",StackData.serializeNBT(copy));
        var mark=new CompoundTag();
        mark.putUUID("Id",ticket);
        mark.putString("Name",donor.getGameProfile().getName());
        StackData.getOrCreateTag(copy).put(SEAL,mark);
        var data=donor.getPersistentData();
        var list=data.getList(RECEIPTS,Tag.TAG_COMPOUND);
        if (list.size()>=MAX_GIFTS) list.remove(0);
        list.add(receipt);
        data.put(RECEIPTS,list);
        item.shrink(1);
        donor.getInventory().setChanged();
        other.getInventory().setItem(empty,copy);
        other.getInventory().setChanged();
        other.getPersistentData().remove(BROKEN);
        if (other.connection!=null) other.displayClientMessage(Component.literal(donor.getGameProfile().getName()
                +" 把"+copy.getHoverName().getString()+"递给了你。原物能在飞升时救回对方。"),true);
        if (donor.connection!=null) donor.displayClientMessage(Component.literal("你将"+copy.getHoverName().getString()
                +"送给了"+other.getGameProfile().getName()+"。"),true);
        if (urgent || other.getHealth()<other.getMaxHealth()) SinScoreTracker.addRedemption(donor,20);
        trail(donor,other);
        return true;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void onReturn(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer holder) || !(event.getTarget() instanceof ServerPlayer donor)) return;
        if (returnGift(holder,donor,event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static boolean valid(CompoundTag row,ServerPlayer holder,ItemStack stack) {
        if (!marked(stack) || stack.getCount()!=1 || !row.hasUUID("Receiver") || !row.hasUUID("Id")
                || !holder.getUUID().equals(row.getUUID("Receiver"))) return false;
        var seal=StackData.getTag(stack).getCompound(SEAL);
        if (!seal.hasUUID("Id") || !row.getUUID("Id").equals(seal.getUUID("Id"))) return false;
        var original=stack.copy();
        StackData.removeTagKey(original, SEAL);
        return ItemStack.isSameItemSameComponents(original,StackData.load(row.getCompound("Item")));
    }

    public static boolean returnGift(ServerPlayer holder,ServerPlayer donor,ItemStack item) {
        if (holder==donor || holder.level()!=donor.level() || !marked(item) || !holder.isAlive() || !donor.isAlive()
                || holder.isSpectator() || donor.isSpectator() || holder.distanceToSqr(donor)>25 || !holder.hasLineOfSight(donor)
                || !KindnessStageHandler.isAscensionInterruptible(donor)) return false;
        var list=donor.getPersistentData().getList(RECEIPTS,Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            if (!valid(row,holder,item)) continue;
            var cap=KindnessCapabilityProvider.get(donor).orElse(null);
            if (cap==null || !cap.isFullyTransformed() || !KindnessStageHandler.interruptAscension(donor.serverLevel(),donor,cap)) return false;
            com.abovethememe.core.sin.KindnessHistory.gift(holder,donor,row.getUUID("Id"));
            list.remove(i);
            var restored=StackData.load(row.getCompound("Item"));
            item.shrink(1);
            holder.getInventory().setChanged();
            if (!donor.getInventory().add(restored) && !restored.isEmpty()) donor.drop(restored,false);
            trail(holder,donor);
            if (holder.connection!=null) holder.displayClientMessage(Component.literal("礼物已归还。对方的飞升停止了。"),true);
            return true;
        }
        return false;
    }

    static void warn(ServerLevel level,Player donor,int seconds) {
        var list=donor.getPersistentData().getList(RECEIPTS,Tag.TAG_COMPOUND);
        for (var witness:level.players()) {
            if (witness==donor || witness.isSpectator() || witness.distanceToSqr(donor)>16*16 || !witness.hasLineOfSight(donor)) continue;
            String tip="空收容盒或概念刀可以打断";
            if (!list.isEmpty()) {
                outer: for (ItemStack s:witness.getInventory().items) {
                    if (!marked(s)) continue;
                    for (int i=0;i<list.size();i++) if (valid(list.getCompound(i),witness,s)) {
                        tip="拿起"+s.getHoverName().getString()+"右键还礼";
                        break outer;
                    }
                }
            }
            witness.displayClientMessage(Component.literal(donor.getGameProfile().getName()+" 将在 "+seconds+" 秒后飞升 · "+tip)
                    .withStyle(ChatFormatting.GOLD),true);
        }
    }

    private static void trail(LivingEntity donor,LivingEntity recipient) {
        Vec3 start=donor.getEyePosition().add(0,-.3,0),end=recipient.getEyePosition().add(0,-.3,0);
        var level=(ServerLevel)donor.level();
        for (int i=0;i<12;i++) {
            Vec3 p=start.lerp(end,i/12.0).add(0,Math.sin(i*Math.PI/12)*.5,0);
            level.sendParticles(ParticleTypes.END_ROD,p.x,p.y,p.z,1,.02,.02,.02,0);
        }
    }

    /** Pay from real health only after normal mitigation. Never dispatch a second hurt event. */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void intercede(LivingDamageEvent.Pre event) {
        LivingEntity ward=event.getEntity();
        if (!(ward.level() instanceof ServerLevel level) || !ward.isAlive() || ward.isSpectator()
                || !(event.getNewDamage()>0) || event.getNewDamage()>128
                || KindnessManager.isWorldContained(level)) return;
        var source=event.getSource();
        boolean fall=source.is(DamageTypes.FALL);
        if (!fall && !(source.getEntity() instanceof LivingEntity)) return;
        var candidates=level.getEntitiesOfClass(LivingEntity.class,ward.getBoundingBox().inflate(6),
                d->d!=ward && d!=source.getEntity() && d.isAlive() && !d.isSpectator()
                        && !(d instanceof Player p && p.isCreative()) && d.distanceToSqr(ward)<=36
                        && KindnessCapabilityProvider.get(d).map(c->c.getStage()>=2 && (c.isInfected() || c.isSwordHost())
                                && DevotionRules.accepts(d,ward,c.getKindnessProgress()>=85)).orElse(false));
        candidates.sort(Comparator.comparingDouble(e->ward.distanceToSqr(e)));
        for (var helper:candidates) {
            if (!DevotionRules.willing(helper) || !DevotionRules.canShield(helper,ward) || !helper.hasLineOfSight(ward)) continue;
            if (helper instanceof Player player && source.getEntity() instanceof Player attacker && !attacker.canHarmPlayer(player)) continue;
            var pd=helper.getPersistentData();
            if (pd.contains(LAST_GUARD) && level.getGameTime()-pd.getLong(LAST_GUARD)<20) continue;
            double floor=helper instanceof Player?Math.max(1,ServerConfig.PLAYER_MIN_HEALTH_FLOOR.get()):1;
            float want=fall || event.getNewDamage()>=ward.getHealth()?event.getNewDamage():event.getNewDamage()*.5f;
            float paid=(float)Math.min(helper.getHealth()-floor,want);
            if (paid<=.01f) continue;
            helper.setHealth(helper.getHealth()-paid);
            pd.putLong(LAST_GUARD,level.getGameTime());
            event.setNewDamage(Math.max(0,event.getNewDamage()-paid));
            SinScoreTracker.addRedemption(helper,20);
            trail(helper,ward);
            if (helper instanceof ServerPlayer sp && sp.connection!=null)
                sp.displayClientMessage(Component.literal("你替"+ward.getName().getString()+"承担了"+Math.round(paid*10)/10f+"点伤害。"),true);
            return;
        }
    }
}
