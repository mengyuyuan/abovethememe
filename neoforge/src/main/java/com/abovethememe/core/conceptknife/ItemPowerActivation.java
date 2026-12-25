package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Bind a borrowed item callback to a single, mutable power, never a copy of the holder's inventory. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ItemPowerActivation {
    private static final String KEY = "item_power:";
    private static final String SKILL = "item_power_cast|";
    private static final String CAPS = "source_item_caps";
    static final String READY = "power_ready";

    public static boolean restoredCooling(ItemStack stack,net.minecraft.world.level.Level level) {
        return ItemReturn.cooling(stack,level);
    }
    static final String SPENT = "power_spent";
    private static final ThreadLocal<CompoundTag> RUNNING = new ThreadLocal<>();

    private ItemPowerActivation() {}

    public static boolean isPower(String kind, @Nullable String key) {
        return key != null && ((KIND_ITEM_SPECIAL.equals(kind) && (key.startsWith(KEY) || key.startsWith(PlacementPower.KEY)))
                || (KIND_NATIVE_SKILL.equals(kind) && key.startsWith(SKILL)));
    }

    static boolean isPower(CompoundTag paper) {
        return isPower(paper.getString(TAG_PAPER_KIND), paper.getString(TAG_KEY_ID));
    }

    @Nullable
    private static ResourceLocation id(CompoundTag paper) {
        String key = paper.getString(TAG_KEY_ID);
        if (!isPower(paper)) return null;
        boolean placement = PlacementPower.paper(paper);
        String raw = placement ? key.substring(PlacementPower.KEY.length()) :
                key.startsWith(KEY) ? key.substring(KEY.length()) : key.substring(SKILL.length()).split("[|;]", 2)[0];
        if (placement && !raw.equals(paper.getString(TAG_SOURCE_ITEM_ID))) return null;
        if (raw.length() > 160 || !raw.contains(":")
                || paper.contains(TAG_SOURCE_ITEM_ID) && !raw.equals(paper.getString(TAG_SOURCE_ITEM_ID))) return null;
        ResourceLocation id = ResourceLocation.tryParse(raw);
        return id == null || !placement && AboveTheMemeMod.MOD_ID.equals(id.getNamespace()) ? null : id;
    }

    static @Nullable Item resolve(String raw) {
        var key = ResourceLocation.tryParse(raw);
        if (key == null || AboveTheMemeMod.MOD_ID.equals(key.getNamespace())) return null;
        var source = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        return source == Items.AIR ? null : source;
    }

    static @Nullable Item source(CompoundTag paper) {
        if (paper == null || spent(paper) || PlacementPower.paper(paper)) return null;
        var key = id(paper);
        if (key == null) return null;
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        return item == Items.AIR ? null : item;
    }

    // Equipment-only use on armor would replace a real chest/helmet with a temporary stack.
    static boolean active(Item item, boolean hand) {
        if (item == null || item instanceof SpawnEggItem || item instanceof BlockItem) return false;
        return ItemCallbacks.interact(item) || ItemCallbacks.use(item)
                && !ItemCallbacks.defaultArmorUse(item)
                || hand && ItemCallbacks.useOn(item);
    }

    static boolean blockAction(@Nullable Item item) {
        return item != null && !(item instanceof BlockItem) && !(item instanceof SpawnEggItem) && ItemCallbacks.useOn(item);
    }

    static boolean lends(@Nullable Item item) {
        return InheritanceEngine.lends(item);
    }

    public static boolean lends(@Nullable CompoundTag paper) {
        return paper != null && isPower(paper) && (PlacementPower.available(paper) || lends(source(paper)));
    }

    public static boolean passiveOnly(CompoundTag paper) {
        if (paper == null) return false;
        if (!isPower(paper)) return false;
        if (PlacementPower.paper(paper)) return true;
        var item = source(paper);
        return lends(item) && !active(item,false);
    }

    public static String loanHint(CompoundTag tag) {
        if (PlacementPower.paper(tag)) return "右键放置一次 · 方块物品潜行放下宿主 · 站上后潜行右键借用";
        return loanHint(source(tag),tag.getCompound(TAG_SOURCE_ITEM_NBT));
    }

    static String loanHint(@Nullable Item item, CompoundTag state) {
        var hints = new java.util.ArrayList<String>();
        if (ItemCallbacks.flight(item)) hints.add("空中跳跃滑翔");
        if (CurioApiBridge.supports(item)) hints.add("原饰品效果");
        if (WearableRules.supports(item)) {
            String rules = WearableRules.describe(new ItemStack(item));
            if (!rules.isEmpty()) hints.add(rules);
        }
        if (ItemCallbacks.inventory(item)) hints.add("随身被动");
        if (ItemCallbacks.armor(item)) hints.add("玩家穿戴被动");
        if (ItemCallbacks.tool(item)) hints.add("挖掘与采集");
        if (blockAction(item)) hints.add("潜行右键方块");
        if (ItemCallbacks.hit(item)) hints.add("近战命中");
        if (ItemCallbacks.leftClick(item)) hints.add("左键攻击");
        if (ItemCallbacks.swing(item)) hints.add("挥动");
        if (active(item,false)) hints.add("主动施放");
        if (item != null) {
            ItemStack preview = new ItemStack(item);
            if (!state.isEmpty() && !PowerComponents.restore(preview, state))
                return "来源组件暂不可用，保留原纸";
            if (preview.isDamageableItem() && preview.getMaxDamage() > 0)
                hints.add("耐久 " + Math.max(0,preview.getMaxDamage()-preview.getDamageValue()) + "/" + preview.getMaxDamage());
        }
        return String.join(" · ",hints);
    }

    static boolean supports(CompoundTag paper) {
        if (PlacementPower.paper(paper)) return PlacementPower.available(paper);
        var item = source(paper);
        return active(item,false) || lends(item);
    }

    /** Reject inventories and bindings instead of dropping them and restoring an item at full charge. */
    static boolean portable(@Nullable CompoundTag state) {
        return state == null || state.isEmpty() || (state.sizeInBytes() <= 65536
                && ConceptItemGrafting.isTagWithinCapsLimit(state) && safe(state, 0));
    }

    // Some mods call their item port settings "items". Only carry the six direction
    // modes and optional auto-eject flag. Inventory lists and nested data stay local.
    private static final java.util.Set<String> PORT_FACES = java.util.Set.of("front","back","left","right","top","bottom");
    private static boolean portSettings(Tag value) {
        if (!(value instanceof CompoundTag config) || !(config.get("side") instanceof CompoundTag sides)
                || config.size() != (config.contains("eject", Tag.TAG_BYTE) ? 2 : 1)
                || sides.isEmpty() || !PORT_FACES.containsAll(sides.getAllKeys())) return false;
        for (var face : sides.getAllKeys()) {
            if (!sides.contains(face,Tag.TAG_STRING)) return false;
            switch (sides.getString(face)) {
                case "input", "output", "input_output", "none" -> {}
                default -> { return false; }
            }
        }
        return true;
    }

    private static boolean safe(Tag value, int depth) {
        if (depth > 8) return false;
        if (value instanceof CompoundTag node) {
            if (node.contains("id") && (node.contains("Count") || node.contains("count"))) return false;
            // A default, empty ItemStackHandler serializes its capacity too.
            // Preserve that schema, never a slot, storage reference or player binding.
            if (node.size()==2 && node.contains("Size",Tag.TAG_INT) && node.getInt("Size")>0
                    && node.getInt("Size")<=4096 && node.get("Items") instanceof ListTag empty && empty.isEmpty()) return true;
            for (String name : node.getAllKeys()) {
                if (depth==0 && ToolRatings.registryCuts(name,node.get(name))) continue;
                String key = name.toLowerCase(Locale.ROOT).replace("_", "");
                if ((key.equals("storage") || key.equals("storageid")) && node.hasUUID(name)) return false;
                if (key.equals("items") && portSettings(node.get(name))) continue;
                if (key.contains("inventory") || key.contains("container") || key.contains("itemhandler")
                        || key.contains("backpack") || key.contains("blockentitytag") || key.contains("entitytag")
                        || key.equals("items") || key.equals("chargedprojectiles") || key.contains("loottable")
                        || key.contains("command") || key.contains("owner") || key.contains("uuid")
                        || key.contains("player") || key.contains("passenger") || key.contains("capabilitydispatcher")
                        || key.equals("forgedata") || key.equals("forgecaps") || key.startsWith("abovethememe:")) return false;
                if (!safe(node.get(name), depth + 1)) return false;
            }
        } else if (value instanceof ListTag list) {
            if (list.size() > 128) return false;
            for (Tag child : list) if (!safe(child, depth + 1)) return false;
        }
        return true;
    }

    static void rememberComponents(CompoundTag row,CompoundTag state) {
        if (!state.contains(PowerComponents.EXTRA,Tag.TAG_COMPOUND)) return;
        var keys=new CompoundTag();
        for (String key:state.getCompound(PowerComponents.EXTRA).getAllKeys()) keys.putBoolean(key,true);
        row.put("componentKeys",keys);
    }

    static boolean rejoinComponents(ItemStack target,CompoundTag row,CompoundTag state) {
        try {
            return PowerComponents.rejoin(target,row.getCompound("componentKeys"),state);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Return a self-contained canonical paper, also readable when the source mod is absent. */
    public static CompoundTag sanitize(CompoundTag paper) {
        ResourceLocation id = id(paper);
        CompoundTag out = new CompoundTag();
        if (id == null || spent(paper) || !portable(paper.getCompound(TAG_SOURCE_ITEM_NBT))
                || !portable(paper.getCompound(CAPS))) return out;
        out.putString(TAG_PAPER_KIND, KIND_ITEM_SPECIAL);
        boolean placement = PlacementPower.paper(paper);
        if (placement) {
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id) && !(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null) instanceof BlockItem)) return new CompoundTag();
            PlacementPower.copyLosses(paper,out);
        }
        out.putString(TAG_KEY_ID, (placement ? PlacementPower.KEY : KEY) + id);
        out.putString(TAG_SOURCE_ITEM_ID, id.toString());
        for (String field : new String[]{TAG_DISPLAY_LABEL, TAG_SOURCE_NAME}) {
            String label = paper.getString(field);
            if (!label.isEmpty()) out.putString(field, label.substring(0, Math.min(128, label.length())));
        }
        if (paper.contains(TAG_SOURCE_ITEM_NBT, Tag.TAG_COMPOUND)) out.put(TAG_SOURCE_ITEM_NBT, paper.getCompound(TAG_SOURCE_ITEM_NBT).copy());
        if (paper.contains(CAPS, Tag.TAG_COMPOUND)) out.put(CAPS, paper.getCompound(CAPS).copy());
        ActionCustody.copyOrigin(paper,out);
        SkillInk.copy(paper, out);
        if (paper.contains(READY)) out.putLong(READY, paper.getLong(READY));
        return out;
    }

    static void appendEquipment(ItemStack stack, EquipmentSlot slot, Set<String> out) {
        ListTag entries = ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i = 0; i < entries.size(); ++i) {
            CompoundTag paper = entries.getCompound(i).getCompound("paperTag");
            if (!active(source(paper),true)) continue;
            out.add(SKILL + id(paper) + ";" + slot.name() + "|" + paper.getString(TAG_DISPLAY_LABEL));
        }
    }

    static boolean cast(ServerLevel level, LivingEntity caster, String param, String label, Vec3 aim) {
        if (RUNNING.get() != null || param == null || param.isBlank()) return false;
        int split = param.indexOf(';');
        if (split > 0) {
            EquipmentSlot slot;
            try { slot = EquipmentSlot.valueOf(param.substring(split + 1)); }
            catch (IllegalArgumentException invalid) { return false; }
            ItemStack stack = caster.getItemBySlot(slot);
            ListTag entries = ConceptItemGrafting.getGraftedTraitsTag(stack);
            for (int i = 0; i < entries.size(); ++i) {
                CompoundTag entry = entries.getCompound(i);
                CompoundTag paper = entry.getCompound("paperTag");
                ResourceLocation id = id(paper);
                if (id == null || !id.toString().equals(param.substring(0, split))) continue;
                var binding = new HeldItemPower.Binding(caster,
                        () -> caster.getItemBySlot(slot) == stack && !stack.isEmpty()
                                && ConceptItemGrafting.getGraftedTraitsTag(stack).stream().anyMatch(it -> it == entry)
                                && entry.getCompound("paperTag") == paper,
                        () -> { if (spent(paper)) ConceptItemGrafting.discardConsumedPower(stack, entry); });
                boolean fired = castPaper(level, caster, paper, aim, binding, param);
                if (spent(paper)) ConceptItemGrafting.discardConsumedPower(stack, entry);
                return fired;
            }
            return false;
        }
        ListTag powers = caster.getPersistentData().getList(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS, Tag.TAG_COMPOUND);
        for (int i = 0; i < powers.size(); ++i) {
            CompoundTag entry = powers.getCompound(i);
            if (!param.equals(entry.getString("itemId")) || !active(resolve(param),caster instanceof ServerPlayer)) continue;
            var binding = new HeldItemPower.Binding(caster,
                    () -> caster.getPersistentData().getList(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS, Tag.TAG_COMPOUND)
                            .stream().anyMatch(it -> it == entry),
                    () -> { if (spent(entry)) removePower(caster, param); });
            boolean fired = execute(level, caster, entry, entry, label, aim, binding, param);
            if (spent(entry)) removePower(caster, param);
            return fired;
        }
        return false;
    }

    static void removePower(LivingEntity caster, String param) {
        PlayerUniversalTraitHandler.consumeStoredItemPower(caster, param);
        SeveredCapabilityProvider.get(caster).ifPresent(cap -> {
            cap.removeBorrowedSkillKey(KEY + param);
            cap.removeBorrowedSkillKey(PlacementPower.KEY + param);
            cap.getBorrowedActiveSkills().removeIf(s -> s.startsWith(SKILL + param + "|"));
            SeveredCapabilityProvider.syncToPersistentData(caster, cap);
            ConceptKnifeDispatcher.syncSever(caster);
        });
    }

    /** A freshly applied vanilla item cooldown can also outlive the hand holding the borrowed source. */
    static void rememberCooldown(Player user, Item item, CompoundTag state) {
        if (user.level().isClientSide || user instanceof PowerUser) return;
        int remaining = cooldownTicks(user,item);
        if (remaining>0) state.putLong(READY, Math.max(state.getLong(READY), user.level().getGameTime() + remaining));
    }

    static int cooldownTicks(Player user, Item item) {
        ItemCooldowns cooldowns = user.getCooldowns();
        float now = cooldowns.getCooldownPercent(item, 0);
        if (now <= 0) return 0;
        float next = cooldowns.getCooldownPercent(item, 1);
        return now>next ? Math.max(1,Math.round(now/(now-next))) : 0;
    }

    static boolean spent(CompoundTag paper) { return paper.getBoolean(SPENT); }
    static boolean inCallback() { return RUNNING.get()!=null; }
    static boolean inUse(CompoundTag paper) { return RUNNING.get() == paper; }

    static boolean enterCallback(CompoundTag state) {
        if (RUNNING.get()!=null) return false;
        RUNNING.set(state);
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        return true;
    }

    static void leaveCallback() {
        RUNNING.remove();
        DynamicModBehaviorSniffer.endConceptKnifeCast();
    }

    static boolean castPaper(ServerLevel level, LivingEntity caster, CompoundTag paper, Vec3 aim) {
        return castPaper(level, caster, paper, aim, HeldItemPower.carrier(caster), paper.getString(TAG_SOURCE_ITEM_ID));
    }

    private static boolean castPaper(ServerLevel level, LivingEntity caster, CompoundTag paper, Vec3 aim,
                                     HeldItemPower.Binding binding, String param) {
        if (!active(source(paper),caster instanceof ServerPlayer)) return false;
        CompoundTag clean = sanitize(paper);
        if (clean.isEmpty()) return false;
        CompoundTag entry = new CompoundTag();
        entry.putString("itemId", clean.getString(TAG_SOURCE_ITEM_ID));
        if (clean.contains(TAG_SOURCE_ITEM_NBT)) entry.put("itemNbt", clean.getCompound(TAG_SOURCE_ITEM_NBT));
        if (clean.contains(CAPS)) entry.put(CAPS, clean.getCompound(CAPS));
        return execute(level, caster, paper, entry, clean.getString(TAG_DISPLAY_LABEL), aim, binding, param);
    }

    static void save(@Nullable ServerPlayer user, CompoundTag state, CompoundTag entry) {
        if (spent(entry) || !portable(entry.getCompound("itemNbt")) || !portable(entry.getCompound(CAPS))) {
            state.putBoolean(SPENT, true);
            return;
        }
        if (user instanceof PowerUser proxy && proxy.cooldown > 0) {
            state.putLong(READY, user.level().getGameTime() + proxy.cooldown);
            proxy.cooldown = 0;
        }
        if (entry == state) return;
        if (entry.getLong(READY) > state.getLong(READY)) state.putLong(READY, entry.getLong(READY));
        for (String field : new String[]{"itemNbt", CAPS}) {
            String dest = field.equals("itemNbt") ? TAG_SOURCE_ITEM_NBT : CAPS;
            if (entry.contains(field)) state.put(dest, entry.getCompound(field).copy());
            else state.remove(dest);
        }
    }

    static int advance(ServerPlayer user, CompoundTag state, CompoundTag entry, ItemStack item, int remaining, boolean release) {
        if (RUNNING.get() != null) return 0;
        RUNNING.set(state);
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        try (var cast = new SkillDamage(user, SkillInk.read(state))) {
            int next = PlayerUniversalTraitHandler.continueItemPower(user, entry, item, remaining, release);
            save(user, state, entry);
            return next;
        } finally {
            RUNNING.remove();
            DynamicModBehaviorSniffer.endConceptKnifeCast();
        }
    }

    private static boolean execute(ServerLevel level, LivingEntity caster, CompoundTag state, CompoundTag entry,
                                   String label, Vec3 aim, HeldItemPower.Binding binding, String param) {
        if (RUNNING.get() != null || spent(state) || level.getGameTime() < state.getLong(READY)
                || HeldItemPower.busy(level, binding.anchor())
                || !portable(entry.getCompound("itemNbt")) || !portable(entry.getCompound(CAPS))) return false;
        RUNNING.set(state);
        DynamicModBehaviorSniffer.beginConceptKnifeCast();
        PowerUser proxy = null;
        HeldItemPower use = null;
        try (var cast = new SkillDamage(caster, SkillInk.read(state))) {
            ServerPlayer user;
            if (caster instanceof ServerPlayer player) user = player;
            else user = proxy = new PowerUser(level, caster, aim);
            use = new HeldItemPower(level, binding, caster, user, state, entry, param);
            boolean result = PlayerUniversalTraitHandler.useItemPower(level, user, entry, label, use);
            save(user, state, entry);
            return result;
        } finally {
            RUNNING.remove();
            DynamicModBehaviorSniffer.endConceptKnifeCast();
            if (proxy != null && (use == null || !use.running())) {
                proxy.getInventory().clearContent();
                proxy.discard();
            }
        }
    }

    /** Fresh survival-only callback context. Never borrows an online player's profile, inventory or permissions. */
    static final class PowerUser extends FakePlayer {
        private static final UUID PROFILE = UUID.nameUUIDFromBytes("abovethememe:item_user".getBytes(StandardCharsets.UTF_8));
        private final LivingEntity host;
        private int cooldown;

        PowerUser(ServerLevel level, LivingEntity host, Vec3 aim) {
            super(level, new GameProfile(PROFILE, "ATMItemUser"));
            this.host = host;
            getInventory().clearContent();
            getAbilities().instabuild = false;
            getAbilities().mayBuild = false;
            float yaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(aim.y, Math.hypot(aim.x, aim.z)));
            moveTo(host.getX(), host.getEyeY() - getEyeHeight(), host.getZ(), yaw, pitch);
            setYHeadRot(yaw);
            yRotO = yaw;
            xRotO = pitch;
        }

        boolean eligible(LivingEntity target) {
            return !(target instanceof Player) && LivingSkillActivation.validTarget(serverLevel(), host, target);
        }

        @Override protected int getPermissionLevel() { return 0; }

        @Override protected ItemCooldowns createItemCooldowns() {
            return new ItemCooldowns() {
                @Override protected void onCooldownStarted(Item item, int ticks) {
                    cooldown = Math.max(cooldown, ticks);
                }
            };
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void protectBystanders(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof PowerUser user && !user.eligible(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attributeProjectile(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && !event.loadedFromDisk() && event.getEntity() instanceof AbstractArrow)
            BowCallbacks.shot(event.getEntity());
        if (RUNNING.get() == null || event.getLevel().isClientSide || event.loadedFromDisk()) return;
        if (event.getEntity() instanceof Projectile shot && shot.getOwner() instanceof PowerUser user) {
            shot.setOwner(user.host);
            if (shot instanceof AbstractArrow arrow) arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        } else if (event.getEntity() instanceof AreaEffectCloud cloud && cloud.getOwner() instanceof PowerUser user) {
            cloud.setOwner(user.host);
        } else if (event.getEntity() instanceof EvokerFangs fangs && fangs.getOwner() instanceof PowerUser user) {
            fangs.setOwner(user.host);
        }
    }
}
