package com.abovethememe.item;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.AuthorBrushEvents;
import com.abovethememe.core.authorbrush.BrushImprint;
import com.abovethememe.core.authorbrush.AuthorCalligraphyManager;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.network.AuthorBrushNetworkHelper;
import com.abovethememe.network.WorldCodexNetworkHelper;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

public class AuthorBrushItem extends Item {

    public AuthorBrushItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    public static boolean hasAuthorBrushInInventory(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        if (player.getMainHandItem().getItem() instanceof AuthorBrushItem
                || player.getOffhandItem().getItem() instanceof AuthorBrushItem
                || (player.containerMenu != null && player.containerMenu.getCarried().getItem() instanceof AuthorBrushItem)) {
            return true;
        }
        for (ItemStack s : player.getInventory().items) {
            if (s.getItem() instanceof AuthorBrushItem) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        AuthorCalligraphySpell activeSpell = AuthorCalligraphySpell.getSelected(stack);
        tooltip.add(Component.literal("■ 作者之笔 · 凌空书道与宇宙法典").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tooltip.add(Component.literal("• 当前字诀：【" + activeSpell.glyph() + "】" + activeSpell.title()
                + "（[V] 键切换：放逐/山/水/风/火/囚禁/电/死/生）").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal("• 右键凌空写字：" + activeSpell.shortHint()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("• [G] 键 / 潜行+空手右键：打开【宇宙法典终端】（实录修订/世界法则/言出法随/源码）").withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.literal("• 潜行+右键目标：生物第贰章 ｜ 方块第叁章 ｜ 副手持物写朱批 ｜ 特性纸立区").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("• 左键收录/涂销 ｜ [Shift+Z] 局部撤回 ｜ [C] 手稿 ｜ [X] 就地改写").withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.literal("• 摹本  左键收录生物的招式与状态，主手持笔、副手普通纸右键复写").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("• 法典第贰章查看摹本，第伍章可驳回或改写模组负面状态").withStyle(ChatFormatting.DARK_AQUA));
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (player instanceof ServerPlayer sp && !sp.level().isClientSide) {
            AuthorBrushEvents.handleBrushSweep(sp, entity);
        }
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.disabled")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        if (sp.isShiftKeyDown()) {
            if (!com.abovethememe.core.authorbrush.RealityLogRewriter.hasPermission(sl.getServer(), sp)) {
                return InteractionResultHolder.fail(stack);
            }
            LivingEntity aimed = findAimedLiving(sl, sp, 24.0);
            if (aimed != null) {
                RealityLogLedger.catalogEntity(sl, aimed, sp);
                sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.15f);
                WorldCodexNetworkHelper.openCodex(sp, 1, aimed, null);
                return InteractionResultHolder.success(stack);
            }
            if (com.abovethememe.core.authorbrush.VoidPrisonManager.tryBreakOwnPrisonWithMeta(sp, "OOB-作者之笔")) {
                return InteractionResultHolder.success(stack);
            }
            InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            ItemStack otherStack = sp.getItemInHand(otherHand);
            if (!otherStack.isEmpty() && !(otherStack.getItem() instanceof AuthorBrushItem)) {
                if (otherStack.getItem() instanceof JsonTraitPaperItem
                        && AuthorBrushEvents.tryTranscribeTraitPaperToZone(sp, otherStack)) {
                    return InteractionResultHolder.success(stack);
                }
                sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.05f);
                AuthorBrushNetworkHelper.sendSync(sp, 2, -1);
                return InteractionResultHolder.success(stack);
            }
            HitResult hit = sp.pick(8.0, 0.0f, false);
            if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
                sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.85f, 1.08f);
                WorldCodexNetworkHelper.openCodex(sp, 2, null, bhr.getBlockPos());
                return InteractionResultHolder.success(stack);
            }
            sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.85f, 1.1f);
            WorldCodexNetworkHelper.openCodex(sp, 0, null, null);
            return InteractionResultHolder.success(stack);
        }

        if (BrushImprint.paperMode(sp, hand)) {
            return BrushImprint.replay(sp, true) ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
        }

        AuthorCalligraphySpell spell = AuthorCalligraphySpell.getSelected(stack);
        if (spell == AuthorCalligraphySpell.IMPRISON
                && com.abovethememe.core.authorbrush.VoidPrisonManager.tryBreakOwnPrisonWithMeta(sp, "OOB-作者之笔")) {
            return InteractionResultHolder.success(stack);
        }
        boolean castOk = AuthorCalligraphyManager.startCalligraphyCast(sp, hand, spell);
        return castOk ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    @Nullable
    public static LivingEntity findAimedLiving(ServerLevel level, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : level.getEntities(player, box)) {
            LivingEntity living = EntityUtils.unwrapLiving(e);
            if (living == null || living == player || !living.isAlive()) {
                continue;
            }
            if (e.getBoundingBox().inflate(0.45).clip(eye, end).isPresent()) {
                double d = e.distanceToSqr(eye);
                if (d < bestDist) {
                    bestDist = d;
                    best = living;
                }
            }
        }
        return best;
    }
}
