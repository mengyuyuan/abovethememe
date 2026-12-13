package com.abovethememe.core.anomaly;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.item.ContainmentBoxItem.*;

/** A seal can lend one power without releasing the anomaly. Every transfer spends its ticket. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class Loan implements RuleLayer {
    public enum Power {
        JUDGE(SEALED_KINDNESS,"择恶","手持时指向周围罪值最高者。丢出后追随目标。"),
        RIDE(SEALED_MADUBIAO,"迁徙","丢出后优先跟随骑手。贴给生物后铜印可在接触的宿主间迁徙。"),
        ROOT(SEALED_BITTER_POTATO,"根系重生","物品受损或生物濒死时，借附近一株马铃薯重生一次。也可嫁接给自己。"),
        FLAT(SEALED_DAYUN,"夹层","掉落时贴地滑行。手持或贴给自己后空手潜行右键方块切换二维。"),
        PULSE(SEALED_AIMU,"积拍","手持或贴给生物，受击后与痛觉反转共用三拍。借印不带贴纸和台词。"),
        COPY(SEALED_IMPOSTOR,"拟态","掉落时模仿附近生物手持物。贴给马化宿主，静止时伪装成原貌，随铜章迁徙。");
        public final String seal,name,hint;
        Power(String seal,String name,String hint) { this.seal=seal; this.name=name; this.hint=hint; }
    }
    private static final String SLOT="abovethememe:borrowed_";
    private static final String ORIGIN="abovethememe:origin_seal";
    private static final String TOKEN="abovethememe:transfer";
    private static final String OUT="abovethememe:lent";
    private static final String ROOT_SLOT=SLOT+SEALED_BITTER_POTATO;
    public static final String LOOK="abovethememe:borrowed_look";
    public static final String THIN="abovethememe:borrowed_thin";
    static final Power[] ALL=Power.values();

    /** A recalled token stops working instantly. Remove its stale tooltip on the next inventory sweep. */
    static boolean prune(ServerLevel level,ItemStack stack) {
        if (!StackData.hasTag(stack)) return false;
        boolean changed=false;
        for (Power p:ALL) {
            if (has(stack,p) && !Ledger.get(level).valid(p,StackData.getTag(stack),SLOT+p.seal)) {
                StackData.removeTagKey(stack, SLOT+p.seal);
                if (p==Power.FLAT) StackData.removeTagKey(stack, THIN);
                if (p==Power.COPY) StackData.removeTagKey(stack, LOOK);
                changed=true;
            }
        }
        return changed;
    }

    private static final java.util.Set<ServerPlayer> JUST_RECALLED=
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    @SubscribeEvent public static void releaseKey(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && !p.isShiftKeyDown()) JUST_RECALLED.remove(p);
    }

    /** A second physical box cannot spend, free or destroy a borrowed seal. */
    public static boolean foreign(ServerLevel sl,ItemStack box) {
        if (!(box.getItem() instanceof ContainmentBoxItem)) return false;
        var p=find(getSealedType(box));
        if (p==null) return false;
        var live=Ledger.get(sl).live;
        return live.hasUUID(ORIGIN+p.seal)
                && (!lent(box) || !StackData.getTag(box).getUUID(OUT).equals(live.getUUID(ORIGIN+p.seal)) || SealLab.otherBox(sl,p,box));
    }


    /** Maximum six active transfers per world, matching the unique sealed anomalies. */
    public static final class Ledger extends SavedData {
        final CompoundTag live=new CompoundTag();
        public static Ledger get(ServerLevel sl) {
            return sl.getServer().overworld().getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(Ledger::new, (tag, provider) -> Ledger.load(tag)), "abovethememe_loans");
        }
        static Ledger load(CompoundTag tag) { var l=new Ledger(); l.live.merge(tag); return l; }
        @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) { return tag.merge(live); }
        UUID move(Power p,UUID origin) {
            if (p==Power.ROOT || p==Power.PULSE) SealLab.silence(this);
            var id=UUID.randomUUID();
            live.putUUID(p.seal,id);
            live.putUUID(ORIGIN+p.seal,origin);
            setDirty();
            return id;
        }
        boolean valid(Power p,CompoundTag data,String key) {
            return data!=null && data.hasUUID(key) && live.hasUUID(p.seal) && live.hasUUID(ORIGIN+p.seal)
                    && live.getUUID(p.seal).equals(data.getUUID(key));
        }
        void clear(Power p) {
            SealLab.close(this,p);
            SealLab.unseat(this,p);
            live.remove(p.seal);
            live.remove(ORIGIN+p.seal);
            setDirty();
        }
    }

    static Power find(String id) {
        for (var p:ALL) if (p.seal.equals(id)) return p;
        return null;
    }
    public static boolean lent(ItemStack box) { return StackData.hasTag(box) && StackData.getTag(box).hasUUID(OUT); }
    public static boolean has(ItemStack s,Power p) {
        return StackData.hasTag(s) && StackData.getTag(s).hasUUID(SLOT+p.seal);
    }
    public static boolean active(ServerLevel sl,ItemStack s,Power p) {
        return s.getCount()==1 && has(s,p) && Ledger.get(sl).valid(p,StackData.getTag(s),SLOT+p.seal);
    }
    static UUID origin(ItemStack box) {
        return lent(box)?StackData.getTag(box).getUUID(OUT):null;
    }

    static boolean body(ServerLevel sl,LivingEntity host,Power power) {
        var tag=host.getPersistentData();
        return tag.hasUUID(SLOT+power.seal) && Ledger.get(sl).valid(power,tag,SLOT+power.seal);
    }

    public static boolean pulse(LivingEntity host) {
        return host.level() instanceof ServerLevel sl && (body(sl,host,Power.PULSE)
                || active(sl,host.getMainHandItem(),Power.PULSE) || active(sl,host.getOffhandItem(),Power.PULSE));
    }

    private static boolean lends(ItemStack box,Power p) {
        if (p!=Power.PULSE) return true;
        var patch=com.abovethememe.core.aimu.AimuTattoo.unpack(box.copy());
        return !patch.isEmpty() && !com.abovethememe.core.aimu.AimuTattoo.blank(patch);
    }

    static void moveCopper(ServerLevel sl,LivingEntity from,LivingEntity to,boolean carryFlat) {
        if (!body(sl,from,Power.RIDE) || from==to) return;
        var book=Ledger.get(sl);
        for (var p:BODY_POWERS) {
            if (p!=Power.RIDE && !(p==Power.FLAT && carryFlat && body(sl,from,p))) continue;
            from.getPersistentData().remove(SLOT+p.seal);
            to.getPersistentData().putUUID(SLOT+p.seal,book.move(p,book.live.getUUID(ORIGIN+p.seal)));
        }
    }

    private static final List<Power> BODY_POWERS=List.of(Power.PULSE,Power.RIDE,Power.FLAT);

    public static boolean rooted(ServerLevel sl,LivingEntity host) {
        var tag=host.getPersistentData();
        return tag.hasUUID(ROOT_SLOT) && Ledger.get(sl).valid(Power.ROOT,tag,ROOT_SLOT);
    }
    static void spend(ServerLevel sl,CompoundTag tag) {
        tag.remove(ROOT_SLOT);
        Ledger.get(sl).clear(Power.ROOT);
    }
    public static void recall(ServerLevel sl,ItemStack box) {
        if (!lent(box)) return;
        Power p=find(getSealedType(box));
        Ledger l=Ledger.get(sl);
        if (p!=null && l.live.hasUUID(ORIGIN+p.seal) && !SealLab.otherBox(sl,p,box)
                && l.live.getUUID(ORIGIN+p.seal).equals(StackData.getTag(box).getUUID(OUT))) l.clear(p);
        StackData.getOrCreateTag(box).remove(OUT);
    }
    public static boolean intercept(ServerPlayer user,ItemStack box) {
        if (user.isShiftKeyDown() && JUST_RECALLED.contains(user)) return true;
        if (foreign(user.serverLevel(),box)) {
            ConceptSight.tell(user,Component.literal("同类异常已有借印。请使用当初借出的原盒。"),true);
            return true;
        }
        if (!lent(box)) return false;
        if (user.isShiftKeyDown()) {
            JUST_RECALLED.add(user);
            recall(user.serverLevel(),box);
            ConceptSight.tell(user,Component.literal("能力已收回，旧纸和旧嫁接同时失效。封印仍在。"),true);
            user.getCooldowns().addCooldown(box.getItem(),12);
        } else ConceptSight.tell(user,Component.literal("能力借出中 · 潜行右键可收回，不会开盒。"),true);
        return true;
    }

    private static final String MASK_SLOT=SLOT+SEALED_IMPOSTOR;
    public static final String VEIL="abovethememe:quiet_horse";
    private static boolean marked(LivingEntity host) {
        return com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(host)
                .map(v->v.hasBadge() || v.isFullyTransformed()).orElse(false);
    }

    private static boolean mask(ServerLevel sl,LivingEntity host) {
        var tag=host.getPersistentData();
        return tag.hasUUID(MASK_SLOT) && Ledger.get(sl).valid(Power.COPY,tag,MASK_SLOT);
    }

    public static void migrate(ServerLevel sl,LivingEntity from,LivingEntity to) {
        if (!mask(sl,from)) return;
        var book=Ledger.get(sl);
        from.getPersistentData().remove(MASK_SLOT);
        to.getPersistentData().putUUID(MASK_SLOT,book.move(Power.COPY,book.live.getUUID(ORIGIN+SEALED_IMPOSTOR)));
        show(from,false);
        show(to,true);
    }

    private static void show(LivingEntity host,boolean masked) {
        var tag=host.getPersistentData();
        if (tag.getBoolean(VEIL)==masked) return;
        if (masked) tag.putBoolean(VEIL,true); else tag.remove(VEIL);
        com.abovethememe.core.madubiao.MadubiaoManager.syncEntity(host);
    }

    @SubscribeEvent public static void conceal(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var host=Port.living(event);
        if (!(host.level() instanceof ServerLevel sl) || host.tickCount%4!=0) return;
        var tag=host.getPersistentData();
        if (tag.contains(SLOT+SEALED_MADUBIAO) || tag.contains(CopperTrail.ROUTE)) CopperTrail.tick(sl,host);
        for (var power:BODY_POWERS) if (tag.contains(SLOT+power.seal) && !body(sl,host,power))
            tag.remove(SLOT+power.seal);
        if (!tag.hasUUID(MASK_SLOT) && !tag.contains(VEIL)) return;
        boolean active=mask(sl,host);
        if (!active) tag.remove(MASK_SLOT);
        show(host,active && marked(host) && host.hurtTime<=0 && !host.isVehicle()
                && host.getDeltaMovement().horizontalDistanceSqr()<.001 && !host.isSprinting());
    }

    private static boolean accessible(Focus f) {
        return f.target() instanceof LivingEntity le && le.isAlive() && !le.isSpectator()
                && (!(le instanceof net.minecraft.world.entity.OwnableEntity pet) || pet.getOwnerUUID()==null
                        || pet.getOwnerUUID().equals(f.actor().getUUID()))
                && (le==f.actor() || (!(le instanceof ServerPlayer) || le.isShiftKeyDown()) &&
                le.distanceToSqr(f.actor())<=100 && ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),le));
    }
    @Override public String prefix() { return "anomaly:"; }
    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (f.item() && f.stack().getCount()==1) {
            if (f.stack().getItem() instanceof ContainmentBoxItem) {
                var p=find(getSealedType(f.stack()));
                if (p!=null && lends(f.stack(),p) && !lent(f.stack()) && !foreign(f.level(),f.stack())) row(rows,p.seal,"[封存] "+p.name,p.hint+" 借出期间封印锁定。");
            } else for (var p:ALL) if (active(f.level(),f.stack(),p))
                row(rows,p.seal,"[转借] "+p.name,p.hint);
        } else if (f.target() instanceof LivingEntity le && accessible(f)) {
            for (var p:BODY_POWERS) if (body(f.level(),le,p)) row(rows,p.seal,"[转借] "+p.name,p.hint);
            if (rooted(f.level(),le)) row(rows,Power.ROOT.seal,"[转借] 根系重生",Power.ROOT.hint);
            if (mask(f.level(),le)) row(rows,Power.COPY.seal,"[转借] 借面",Power.COPY.hint);
        }
    }

    @Override public ItemStack cut(Focus f,String key) {
        Power p=find(key);
        if (p==null) return ItemStack.EMPTY;
        UUID origin;
        Ledger book=Ledger.get(f.level());
        if (f.item() && f.stack().getCount()==1 && f.stack().getItem() instanceof ContainmentBoxItem
                && key.equals(getSealedType(f.stack())) && lends(f.stack(),p) && !lent(f.stack()) && !foreign(f.level(),f.stack())) {
            origin=UUID.randomUUID();
            StackData.getOrCreateTag(f.stack()).putUUID(OUT,origin);
        } else {
            CompoundTag from;
            if (f.item() && active(f.level(),f.stack(),p)) from=StackData.getTag(f.stack());
            else if ((p==Power.ROOT || BODY_POWERS.contains(p)) && f.target() instanceof LivingEntity le
                    && body(f.level(),le,p) && accessible(f))
                from=le.getPersistentData();
            else if (p==Power.COPY && f.target() instanceof LivingEntity le && mask(f.level(),le) && accessible(f)) {
                from=le.getPersistentData();
                show(le,false);
            } else return ItemStack.EMPTY;
            origin=book.live.getUUID(ORIGIN+key);
            from.remove(SLOT+key);
            if (p==Power.RIDE) from.remove(CopperTrail.ROUTE);
            if (p==Power.COPY) from.remove(LOOK);
            if (p==Power.FLAT) from.remove(THIN);
        }
        var paper=paper(key,"封存 · "+p.name,p.hint+" 可贴回原盒。");
        StackData.getOrCreateTag(paper).putUUID(TOKEN,book.move(p,origin));
        return paper;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        Power p=find(key);
        Ledger book=Ledger.get(f.level());
        if (p==null || !book.valid(p,StackData.getTag(paper),TOKEN)) return false;
        UUID origin=book.live.getUUID(ORIGIN+key);
        if (f.item() && f.stack().getCount()==1 && !ConceptRules.special(f.stack())) {
            ItemStack target=f.stack();
            if (target.getItem() instanceof ContainmentBoxItem) {
                if (!lent(target) || !getSealedType(target).equals(key) || !StackData.getTag(target).getUUID(OUT).equals(origin)) return false;
                if (foreign(f.level(),target)) return false;
                recall(f.level(),target);
            } else {
                if (active(f.level(),target,p) || target.is(com.abovethememe.registry.ModItems.QUANTUM_EGG.get())
                        || target.getItem() instanceof com.abovethememe.item.JsonTraitPaperItem) return false;
                StackData.getOrCreateTag(target).putUUID(SLOT+key,book.move(p,origin));
            }
            return true;
        }
        if (!(f.target() instanceof LivingEntity host) || !accessible(f)) return false;
        if (BODY_POWERS.contains(p)) {
            if (body(f.level(),host,p)) return false;
            if (p==Power.RIDE && !CopperTrail.accepts(host)) return false;
            host.getPersistentData().putUUID(SLOT+p.seal,book.move(p,origin));
            if (p==Power.RIDE) CopperTrail.start(host,f.actor());
            if (p==Power.PULSE) com.abovethememe.core.aimu.AimuTattoo.refresh(host);
            return true;
        }
        if (p==Power.COPY && marked(host) && !mask(f.level(),host)) {
            host.getPersistentData().putUUID(MASK_SLOT,book.move(p,origin));
            show(host,true);
            return true;
        }
        if (p!=Power.ROOT || rooted(f.level(),host)) return false;
        host.getPersistentData().putUUID(ROOT_SLOT,book.move(p,origin));
        return true;
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        ItemStack item=event.getItemStack();
        if (!StackData.hasTag(item)) return;
        var sealed=lent(item)?find(getSealedType(item)):null;
        if (!ConceptSight.canSee(event.getEntity())) return;
        if (sealed!=null) {
            event.getToolTip().add(Component.literal("封印锁定 · "+sealed.name+"已借出 · 潜行右键收回").withStyle(ChatFormatting.GOLD));
            event.getToolTip().add(Component.literal("放入展示框，潜行用铜锭点选两只原盒。空手潜行右键召回。").withStyle(ChatFormatting.GRAY));
        }
        for (Power p:ALL) if (has(item,p)) event.getToolTip().add(Component.literal("借印 · "+p.name+"（原盒可收回）").withStyle(ChatFormatting.AQUA));
    }
}
