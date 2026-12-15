package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A cooldown is an operation on one user's tracker for one item type.
 * Removing the operation leaves all existing timers and consumption intact. */
public final class CooldownTransfer {
    private CooldownTransfer() {}

    private static final ThreadLocal<Proxy> WATCH=new ThreadLocal<>();

    // A whole-item proxy sometimes supplies a fallback cooldown. Distinguish
    // a suppressed native write from a callback that never tried to write one.
    public static final class Proxy implements AutoCloseable {
        private final Proxy parent=WATCH.get();
        private final ItemStack source;
        private boolean blocked;

        private Proxy(ItemStack source) { this.source=source; WATCH.set(this); }
        public boolean blocked() { return blocked; }
        @Override public void close() {
            if (parent==null) WATCH.remove();
            else WATCH.set(parent);
        }
    }

    public static Proxy watch(ItemStack source) { return new Proxy(source); }

    static final class Scope {
        private final ItemStack stack;
        private final Item item;
        private final Player user;
        private final CompoundTag missing,sample;
        private final String phase;

        Scope(ItemStack stack,LivingEntity actor,Part part,String phase,CompoundTag sample) {
            this.stack=stack;
            this.item=stack.getItem();
            this.user=actor instanceof Player player ? player : null;
            this.missing=part.missing(stack) ? ConceptRules.data(stack).getCompound(part.field) : null;
            this.phase=phase;
            this.sample=sample;
        }

        private boolean observe(ItemCooldowns tracker,Item target,int ticks) {
            if (user==null || user.getCooldowns()!=tracker || item!=target) return false;
            String id=BuiltInRegistries.ITEM.getKey(item).toString();
            if (ReleaseSamples.removed(missing,id,phase)) {
                var watch=WATCH.get();
                if (watch!=null && watch.source==stack) watch.blocked=true;
                return true;
            }
            if (sample!=null) record(sample,id,ticks);
            return false;
        }
    }

    public static boolean intercept(ItemCooldowns tracker,Item item,int ticks) {
        if (ticks<=0 || item==Items.AIR) return false;
        var scope=HitEffects.cooldown();
        return scope!=null ? scope.observe(tracker,item,ticks) : FlightImpact.cooldown(tracker,item,ticks);
    }

    static void record(CompoundTag note,String id,int ticks) {
        var group=note.getCompound(Part.USE_COOLDOWN.name);
        var rows=new ListTag();
        var row=new CompoundTag();
        row.putString("item",id);
        row.putInt("ticks",ticks);
        rows.add(row);
        group.put(id,rows);
        note.put(Part.USE_COOLDOWN.name,group);
    }

    static String slot(ListTag rows) { return rows.isEmpty() ? "" : rows.getCompound(0).getString("item"); }

    static boolean valid(ListTag rows) {
        if (rows.size()!=1) return false;
        var row=rows.getCompound(0);
        String id=slot(rows);
        var name=ResourceLocation.tryParse(id);
        return name!=null && !name.getPath().isEmpty() && name.toString().equals(id)
                && row.contains("ticks",Tag.TAG_INT) && row.getInt("ticks")>0;
    }

    static String describe(Part part,ListTag rows) {
        if (part==Part.HIT_COOLDOWN) return "冷却 "+rows.getCompound(0).getInt("ticks")
                +" 刻。命中时冷却攻击者的主手物品，吃下时冷却同类食物。";
        return "冷却 "+rows.getCompound(0).getInt("ticks")+" 刻。贴给物品时冷却该物品，食物吃完才触发。"
                +"玩家使用技能或踩上方块时冷却自己的主手物品，空手或生物触发时延后原生技能。";
    }

    static boolean apply(LivingEntity actor,Item host,ListTag rows) {
        if (!valid(rows)) return false;
        int ticks=rows.getCompound(0).getInt("ticks");
        if (actor instanceof Player user) {
            Item item=host==null ? user.getMainHandItem().getItem() : host;
            if (item!=Items.AIR) {
                if (ItemPowerActivation.cooldownTicks(user,item)<ticks)
                    user.getCooldowns().addCooldown(item,ticks);
                return true;
            }
        }
        String key=actor instanceof Player ? NativeMobMechanicEngine.TAG_SKILL_COOLDOWN : LivingSkillActivation.COOLDOWN;
        var data=actor.getPersistentData();
        data.putLong(key,Math.max(data.getLong(key),actor.level().getGameTime()+ticks));
        return true;
    }
}
