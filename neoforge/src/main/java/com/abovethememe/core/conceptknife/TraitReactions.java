package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.MinedEntityBlockEntity;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;
import java.util.Locale;

import static com.abovethememe.core.conceptknife.LivingLiquefactionHandler.*;

/**
 * Reactions depend on properties of a carrier and its surroundings, not the id of a pair of donors.
 * The same probes serve the live entity, the mining snapshot, and later block / contact events.
 * Only material actually cut from a source may be cut again. A derived state never mints a copy.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class TraitReactions implements RuleLayer {
    static final int FLOW = 1, AQUEOUS = 2, COLD = 4, HEAT = 8, IMPACT = 16, PIGMENT = 32,
            PLANAR = 64, FIBRE = 128, BOUND_VOLUME = 256, SOLID = 512, LOOSE = 1024, THRUST = 2048,
            STRONG_HEAT = 4096, STEAM = 8192, WET = 16384;

    enum Response {
        CRYSTALLISE(AQUEOUS | COLD, HEAT | STEAM),
        EVAPORATE(AQUEOUS | STRONG_HEAT, COLD | WET | STEAM),
        SETTLE(STEAM | IMPACT, 0),
        SLAM(FLOW | IMPACT, STEAM),
        DISPERSE(FLOW | PIGMENT, STEAM),
        MIST_STAIN(STEAM | PIGMENT, 0),
        BIND(PLANAR | FIBRE | BOUND_VOLUME, 0),
        FALL(SOLID | LOOSE, 0),
        SLIDE(SOLID | THRUST, 0);

        private final int needs, excludes;
        Response(int needs, int excludes) { this.needs = needs; this.excludes = excludes; }
        boolean accepts(int material) {
            return (material & needs) == needs && (material & excludes) == 0;
        }
    }

    private static final String FIBRES = "abovethememe:book_fibres";
    private static final String BIND_HINT = "嫁接给二维玩家，空手右键有书的讲台。左右移动翻页，潜行离开。";
    private static final String TINT_HINT = "右键自己或生物上色。流体接触可传色，两股着色液体会混合。";
    private static final String MASS_HINT = "贴给放下的玩家或生物方块，失去支撑就会落下并堆叠。";

    static int material(LivingEntity subject, ISeveredCapability cap, int form) {
        int flags = 0;
        if (SteamPhase.active(cap)) flags |= STEAM;
        if (form != LIQUID_NONE) flags |= FLOW;
        if (form == LIQUID_WATER || form == LIQUID_MODDED && aqueous(cap)) flags |= AQUEOUS;
        if (cap.getPigment() >= 0) flags |= PIGMENT;
        if (cap.hasBorrowedBlockSpecial("ice") || subject.getTicksFrozen() > 0
                || cap.getBorrowedBioPassives().contains(EntityConceptRulesHandler.BIO_CLIMATE_COLD)) flags |= COLD;
        if (cap.hasBorrowedBlockSpecial("fire_burn") || cap.hasBorrowedBlockSpecial("lava_burn")
                || cap.getBorrowedBioPassives().contains(EntityConceptRulesHandler.BIO_CLIMATE_NETHER)
                || subject.isOnFire() || subject.isInLava()) flags |= HEAT;
        if (cap.getBorrowedBioPassives().contains(PlayerUniversalTraitHandler.BIO_GRAVITY_SLAM)) {
            flags |= LOOSE;
            if ("gravity:anvil".equals(subject.getPersistentData().getString(PlayerUniversalTraitHandler.TAG_GRAVITY_SLAM_KEY)))
                flags |= IMPACT;
        }
        if (cap.hasBorrowedBlockSpecial("anvil")) flags |= IMPACT;
        return flags;
    }

    private static boolean aqueous(ISeveredCapability cap) {
        var fluid = FluidBody.from(cap);
        return fluid != null && fluid.is(FluidTags.WATER);
    }

    /** Stored on the mined body, not on the location it was mined from. */
    public static boolean loose(LivingEntity subject) {
        return SeveredCapabilityProvider.get(subject)
                .map(cap -> (material(subject, cap, LIQUID_NONE) & LOOSE) != 0).orElse(false);
    }

    public static boolean canBind(ServerPlayer player, IFlat2dCapability flat, boolean book) {
        int material = (flat.is2d() ? PLANAR : 0) | (book ? BOUND_VOLUME : 0);
        if (player.getPersistentData().getBoolean(FIBRES)) material |= FIBRE;
        return Response.BIND.accepts(material);
    }

    public static void sync(LivingEntity entity, ISeveredCapability cap) {
        SeveredCapabilityProvider.syncToPersistentData(entity, cap);
        ConceptKnifeDispatcher.syncSever(entity);
    }

    @Override public String prefix() { return "reaction:"; }

    private static String tintKey(int rgb) { return String.format(Locale.ROOT, "pigment:%06X", rgb); }

    private static int dye(ItemStack stack) {
        if (!(stack.getItem() instanceof DyeItem dye)) return -1;
        return dye.getDyeColor().getTextureDiffuseColor() & 0xFFFFFF;
    }

    private static boolean plain(ItemStack stack) {
        return !stack.isEmpty() && !StackData.hasTag(stack);
    }

    @Override public void list(Focus focus, List<TraitEntry> entries) {
        if (focus.item() && plain(focus.stack())) {
            if (focus.stack().is(Items.PAPER))
                row(entries, "fibre", "纸张 · 装订性", "消耗一张纸。" + BIND_HINT);
            int rgb = dye(focus.stack());
            if (rgb >= 0) row(entries, tintKey(rgb), "染料 · 色素", "消耗一份染料。" + TINT_HINT);
        } else if (focus.block() && focus.level().getBlockEntity(focus.pos()) instanceof MinedEntityBlockEntity body) {
            if (!body.getAddedGravity().isEmpty())
                row(entries, "mass:" + body.getAddedGravity(), "取回 · 下落重力", MASS_HINT);
        } else if (focus.target() instanceof LivingEntity living
                && ConceptKnifeDispatcher.canPlayerConceptAttack(focus.actor(), living)) {
            if (living instanceof Player && living.getPersistentData().getBoolean(FIBRES))
                row(entries, "fibre", "取回 · 装订性", BIND_HINT);
            SeveredCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.getPigment() >= 0 && cap.getStainTicks() == 0)
                    row(entries, tintKey(cap.getPigment()), "取回 · 色素", TINT_HINT);
            });
        }
    }

    @Override public ItemStack cut(Focus focus, String key) {
        if (focus.item() && plain(focus.stack())) {
            int rgb = dye(focus.stack());
            if ("fibre".equals(key) && focus.stack().is(Items.PAPER)) {
                focus.stack().shrink(1);
                return paper(key, "纸张 · 装订性", BIND_HINT);
            }
            if (rgb >= 0 && tintKey(rgb).equals(key)) {
                focus.stack().shrink(1);
                return paper(key, "色素 · #" + key.substring(8), TINT_HINT);
            }
        } else if (focus.block() && focus.level().getBlockEntity(focus.pos()) instanceof MinedEntityBlockEntity body) {
            String kind = body.getAddedGravity();
            if (!kind.isEmpty() && key.equals("mass:" + kind)) {
                body.setAddedGravity("");
                return JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL,
                        "gravity:" + kind, "方块化身");
            }
        } else if (focus.target() instanceof LivingEntity living
                && ConceptKnifeDispatcher.canPlayerConceptAttack(focus.actor(), living)) {
            if (key.equals("fibre") && living instanceof Player && living.getPersistentData().getBoolean(FIBRES)) {
                living.getPersistentData().remove(FIBRES);
                return paper(key, "纸张 · 装订性", BIND_HINT);
            }
            var cap = SeveredCapabilityProvider.get(living).orElse(null);
            if (cap != null && cap.getPigment() >= 0 && cap.getStainTicks() == 0 && tintKey(cap.getPigment()).equals(key)) {
                cap.setPigment(-1, 0);
                sync(living, cap);
                return paper(key, "色素 · #" + key.substring(8), TINT_HINT);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean apply(Focus focus, ItemStack paper, String key) {
        if (!(focus.target() instanceof LivingEntity living)
                || !ConceptKnifeDispatcher.canPlayerConceptAttack(focus.actor(), living)) return false;
        if ("fibre".equals(key) && living instanceof ServerPlayer player && !living.getPersistentData().getBoolean(FIBRES)) {
            player.getPersistentData().putBoolean(FIBRES, true);
            ConceptSight.tell(player, Component.literal("装订性 · 二维状态下空手右键讲台上的书"), true);
            return true;
        }
        if (!key.startsWith("pigment:") || key.length() != 14) return false;
        int rgb;
        try { rgb = Integer.parseInt(key.substring(8), 16); }
        catch (NumberFormatException invalid) { return false; }
        if (rgb < 0 || !key.equals(tintKey(rgb))) return false;
        var cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap == null || cap.getPigment() == rgb && cap.getStainTicks() == 0) return false;
        LiquidReactions.tint(living, cap, LiquidReactions.mix(cap.getPigment(), rgb), 0);
        return true;
    }

    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) SteamPhase.reset(p);
    }
    @SubscribeEvent public static void enter(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) SteamPhase.reset(p);
    }
    @SubscribeEvent public static void travel(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) SteamPhase.reset(p);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) SteamPhase.reset(p);
    }

    @SubscribeEvent
    public static void cloneBinding(PlayerEvent.Clone event) {
        if (!event.getEntity().level().isClientSide && event.getOriginal().getPersistentData().getBoolean(FIBRES))
            event.getEntity().getPersistentData().putBoolean(FIBRES, true);
    }

    @SubscribeEvent
    public static void tickStain(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        var living = Port.living(event);
        if (living.level().isClientSide) return;
        var cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap == null || cap.getStainTicks() <= 0) return;
        int left = cap.getStainTicks() - (living.isInWaterRainOrBubble() ? 8 : 1);
        if (left > 0) cap.setPigment(cap.getPigment(), left);
        else {
            cap.setPigment(-1, 0);
            sync(living, cap);
        }
    }

    /** Ordinary sand and anvil papers use the block entity's own, portable save data. */
    public static InteractionResult onBlockPaper(ServerLevel level, Player actor, BlockPos pos,
                                                 ItemStack stack, String key, boolean interactive) {
        if (!"gravity:sand".equals(key) && !"gravity:anvil".equals(key) && !"physics_gravity".equals(key))
            return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof MinedEntityBlockEntity body)) return InteractionResult.PASS;
        if (body.isLoose() || !body.isSolidCollision() || !MovingBody.unattached(level, pos) || actor == null
                || !actor.mayBuild() || !level.mayInteract(actor, pos)) return InteractionResult.FAIL;
        body.setAddedGravity("gravity:anvil".equals(key) ? "anvil" : "sand");
        if (interactive) {
            // Creative game mode restores the count on the original reference after useItemOn.
            // Detach it from the hand so a later cut returns exactly one gravity sheet.
            for (var hand : net.minecraft.world.InteractionHand.values()) {
                if (actor.getItemInHand(hand) == stack && stack.getCount() == 1) {
                    actor.setItemInHand(hand, ItemStack.EMPTY);
                    break;
                }
            }
            stack.shrink(1);
        }
        level.scheduleTick(pos, body.getBlockState().getBlock(), 2);
        if (interactive) ConceptSight.tell(actor, Component.literal("已接入重力 · 移走下方支撑即可下落"), true);
        return InteractionResult.SUCCESS;
    }
}
