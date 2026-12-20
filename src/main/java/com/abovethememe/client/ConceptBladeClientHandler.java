package com.abovethememe.client;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.client.desktop.ClientSharedDesktopState;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.network.CastStolenSkillPacket;
import com.abovethememe.network.ConceptActionPacket;
import com.abovethememe.network.MineEntityTickPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.util.EntityUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class ConceptBladeClientHandler {
    private static int attachedChargeTicks = 0;
    private static int minePulseCooldown = 0;
    private static long skillCooldownUntilMs = 0L;
    private static long suppressSocialScreenUntilMs = 0L;

    public enum ActiveAnomaly {
        CONCEPT_KNIFE,
        AUTHOR_BRUSH,
        NONE
    }

    private static final long[] LAST_KEY_TRIGGER_MS = new long[7];

    private ConceptBladeClientHandler() {
    }

    @SubscribeEvent
    public static void onClientLogout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        attachedChargeTicks = 0;
        minePulseCooldown = 0;
        skillCooldownUntilMs = 0L;
        java.util.Arrays.fill(LAST_KEY_TRIGGER_MS, 0L);
    }

    public static ActiveAnomaly resolveActiveAnomaly(Player player) {
        if (player == null) {
            return ActiveAnomaly.NONE;
        }
        ItemStack main = player.getMainHandItem();
        if (ConceptBladeAttachment.isConceptBlade(main)) {
            return ActiveAnomaly.CONCEPT_KNIFE;
        }
        if (main.getItem() instanceof AuthorBrushItem) {
            return ActiveAnomaly.AUTHOR_BRUSH;
        }
        ItemStack off = player.getOffhandItem();
        if (ConceptBladeAttachment.isConceptBlade(off)) {
            return ActiveAnomaly.CONCEPT_KNIFE;
        }
        if (off.getItem() instanceof AuthorBrushItem) {
            return ActiveAnomaly.AUTHOR_BRUSH;
        }
        return ConceptKnifeDispatcher.hasConceptKnifeInInventory(player)
                ? ActiveAnomaly.CONCEPT_KNIFE
                : ActiveAnomaly.NONE;
    }

    public static int getAttachedChargeTicks() {
        return attachedChargeTicks;
    }

    public static void suppressSocialScreenForDesktopShare() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options != null) {
            while (mc.options.keySocialInteractions.consumeClick()) {}
        }
        suppressSocialScreenUntilMs = System.currentTimeMillis() + 200L;
    }

    public static float getSkillCooldownFraction() {
        long rem = skillCooldownUntilMs - System.currentTimeMillis();
        return rem > 0L ? Math.min(1.0f, rem / 1000.0f) : 0.0f;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onKeyInput(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.isPaused() || DesktopWalkController.isActive()) {
            return;
        }
        InputConstants.Key pressedKey = InputConstants.getKey(event.getKey(), event.getScanCode());
        boolean shift = mc.player.isShiftKeyDown() || Screen.hasShiftDown();

        if (matchesKeyMapping(ClientSetup.KEY_CAST_STOLEN_SKILL, event.getKey(), event.getScanCode(), pressedKey)) {
            if (claimKeyWindow(0)) {
                handleCastStolenKey(mc.player, shift);
                while (ClientSetup.KEY_CAST_STOLEN_SKILL.consumeClick()) {}
            }
        } else if (matchesKeyMapping(ClientSetup.KEY_CYCLE_STOLEN_SKILL, event.getKey(), event.getScanCode(), pressedKey)) {
            if (claimKeyWindow(1)) {
                handleCycleStolenKey(mc.player);
                while (ClientSetup.KEY_CYCLE_STOLEN_SKILL.consumeClick()) {}
            }
        } else if (matchesKeyMapping(ClientSetup.KEY_OPEN_DISSECT_PANEL, event.getKey(), event.getScanCode(), pressedKey)) {
            if (claimKeyWindow(2)) {
                handleOpenDissectKey(mc.player, shift);
                while (ClientSetup.KEY_OPEN_DISSECT_PANEL.consumeClick()) {}
            }
        } else if (matchesKeyMapping(ClientSetup.KEY_TIME_CUT, event.getKey(), event.getScanCode(), pressedKey)) {
            if (claimKeyWindow(3)) {
                handleTimeCutKey(mc.player, shift);
                while (ClientSetup.KEY_TIME_CUT.consumeClick()) {}
            }
        } else if (matchesKeyMapping(ClientSetup.KEY_SPACE_CUT, event.getKey(), event.getScanCode(), pressedKey)) {
            if (claimKeyWindow(4)) {
                handleSpaceCutKey(mc.player, shift);
                while (ClientSetup.KEY_SPACE_CUT.consumeClick()) {}
            }
        } else if (matchesKeyMapping(ClientSetup.KEY_CONCEPT_UTILITY, event.getKey(), event.getScanCode(), pressedKey)) {
            if (claimKeyWindow(5)) {
                handleUtilityKey(mc.player, shift);
                while (ClientSetup.KEY_CONCEPT_UTILITY.consumeClick()) {}
            }
        } else if ((event.getKey() == GLFW.GLFW_KEY_P
                || (event.getKey() == GLFW.GLFW_KEY_UNKNOWN && event.getScanCode() > 0
                    && event.getScanCode() == GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_P)))
                && !shift
                && ClientSharedDesktopState.getRemoteVisitorCountOnMyDesktop() > 0) {
            suppressSocialScreenForDesktopShare();
            if (claimKeyWindow(6)) {
                boolean enabled = ClientSharedDesktopState.toggleEffectiveSharing();
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        enabled ? "✦ [OOB 桌面共享] 已开启实时桌面画面共享" : "✦ [OOB 桌面共享] 已关闭实时桌面画面共享")
                        .withStyle(enabled ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GRAY), true);
            }
        }
    }

    private static boolean matchesKeyMapping(net.minecraft.client.KeyMapping km, int key, int scanCode,
                                           InputConstants.Key pressedKey) {
        if (km.isActiveAndMatches(pressedKey)) {
            return true;
        }
        return key == GLFW.GLFW_KEY_UNKNOWN
                && scanCode > 0
                && km.getKeyConflictContext().isActive()
                && km.getKeyModifier().isActive(km.getKeyConflictContext())
                && km.getKey().getType() == InputConstants.Type.KEYSYM
                && km.getKey().getValue() > 0
                && GLFW.glfwGetKeyScancode(km.getKey().getValue()) == scanCode;
    }

    private static boolean claimKeyWindow(int idx) {
        long now = System.currentTimeMillis();
        if (now - LAST_KEY_TRIGGER_MS[idx] < 60L) {
            return false;
        }
        LAST_KEY_TRIGGER_MS[idx] = now;
        return true;
    }

    private static void handleCastStolenKey(Player player, boolean shift) {
        ActiveAnomaly active = resolveActiveAnomaly(player);
        if (active == ActiveAnomaly.AUTHOR_BRUSH && !shift) {
            ModNetwork.sendToServer(new AuthorBrushActionPacket(
                    AuthorBrushActionPacket.Action.OPEN_CODEX_TERMINAL, 0, "", ""));
            return;
        }
        if (active != ActiveAnomaly.AUTHOR_BRUSH
                && !com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(player)
                && com.abovethememe.core.conceptknife.NativeMobMechanicEngine.collectAllAvailableActiveSkills(player).isEmpty()) {
            return;
        }
        if (active != ActiveAnomaly.AUTHOR_BRUSH && shift) {
            ModNetwork.sendToServer(new CastStolenSkillPacket(true));
            return;
        }
        ModNetwork.sendToServer(new CastStolenSkillPacket(false));
        skillCooldownUntilMs = System.currentTimeMillis() + 1000L;
    }

    private static void handleCycleStolenKey(Player player) {
        if (resolveActiveAnomaly(player) == ActiveAnomaly.AUTHOR_BRUSH) {
            ModNetwork.sendToServer(new AuthorBrushActionPacket(
                    AuthorBrushActionPacket.Action.CYCLE_CALLIGRAPHY_SPELL, 0, "", ""));
            return;
        }
        if (!com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(player)
                && com.abovethememe.core.conceptknife.NativeMobMechanicEngine.collectAllAvailableActiveSkills(player).isEmpty()) {
            return;
        }
        ModNetwork.sendToServer(new CastStolenSkillPacket(true));
    }

    private static void handleOpenDissectKey(Player player, boolean shift) {
        ActiveAnomaly active = resolveActiveAnomaly(player);
        if (active == ActiveAnomaly.AUTHOR_BRUSH) {
            if (com.abovethememe.client.gui.WorldWriting.act(shift)) return;
            ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                    AuthorFeatureActionPacket.Action.QUICK_INSPECT_TARGET, 0, "", ""));
            return;
        }
        if (active == ActiveAnomaly.CONCEPT_KNIFE) {
            ItemStack off = player.getOffhandItem();
            boolean dissectOffhand = shift && ConceptKnifeDispatcher.isDissectableItemStack(off);
            ModNetwork.sendToServer(new ConceptActionPacket(
                    dissectOffhand ? ConceptActionPacket.Action.OPEN_OFFHAND_DISSECT : ConceptActionPacket.Action.OPEN_SELF_DISSECT));
        }
    }

    private static void handleTimeCutKey(Player player, boolean shift) {
        ActiveAnomaly active = resolveActiveAnomaly(player);
        if (active == ActiveAnomaly.AUTHOR_BRUSH) {
            if (shift) {
                ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                        AuthorFeatureActionPacket.Action.QUICK_UNDO_REGION, 56, "", ""));
            }
            return;
        }
        if (active == ActiveAnomaly.CONCEPT_KNIFE) {
            ModNetwork.sendToServer(new ConceptActionPacket(
                    shift ? ConceptActionPacket.Action.TIME_REWIND : ConceptActionPacket.Action.TIME_FREEZE));
        }
    }

    private static void handleSpaceCutKey(Player player, boolean shift) {
        ActiveAnomaly active = resolveActiveAnomaly(player);
        if (active == ActiveAnomaly.AUTHOR_BRUSH) {
            ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                    AuthorFeatureActionPacket.Action.QUICK_CAPTURE_ENTITY, 0, "", ""));
            return;
        }
        if (active == ActiveAnomaly.CONCEPT_KNIFE) {
            ConceptActionPacket.Action spAct = shift
                    ? (player.getXRot() < -50.0f ? ConceptActionPacket.Action.SKY_TEAR : ConceptActionPacket.Action.RIFT_SHIELD)
                    : ConceptActionPacket.Action.SPACE_WARP;
            ModNetwork.sendToServer(new ConceptActionPacket(spAct));
        }
    }

    private static void handleUtilityKey(Player player, boolean shift) {
        if (resolveActiveAnomaly(player) == ActiveAnomaly.CONCEPT_KNIFE) {
            ModNetwork.sendToServer(new ConceptActionPacket(
                    shift ? ConceptActionPacket.Action.SEVER_UI_CURSE : ConceptActionPacket.Action.TOGGLE_OVERRIDE_SILENCE));
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        com.abovethememe.client.gui.StoryProofScreen.tickPick(mc);
        if (System.currentTimeMillis() <= suppressSocialScreenUntilMs) {
            while (mc.options.keySocialInteractions.consumeClick()) {}
            if (mc.screen instanceof net.minecraft.client.gui.screens.social.SocialInteractionsScreen) {
                mc.setScreen(null);
                suppressSocialScreenUntilMs = 0L;
            }
        }
        if (mc.player == null || mc.screen != null || DesktopWalkController.isActive()) {
            drainConceptKeyClicks();
            attachedChargeTicks = 0;
            return;
        }
        if (!mc.isPaused()) {
            SeveredCapabilityProvider.get(mc.player).ifPresent(ISeveredCapability::tickBorrowedTraits);
            boolean shift = mc.player.isShiftKeyDown() || Screen.hasShiftDown();
            while (ClientSetup.KEY_CAST_STOLEN_SKILL.consumeClick()) {
                if (claimKeyWindow(0)) handleCastStolenKey(mc.player, shift);
            }
            while (ClientSetup.KEY_CYCLE_STOLEN_SKILL.consumeClick()) {
                if (claimKeyWindow(1)) handleCycleStolenKey(mc.player);
            }
            while (ClientSetup.KEY_OPEN_DISSECT_PANEL.consumeClick()) {
                if (claimKeyWindow(2)) handleOpenDissectKey(mc.player, shift);
            }
            while (ClientSetup.KEY_TIME_CUT.consumeClick()) {
                if (claimKeyWindow(3)) handleTimeCutKey(mc.player, shift);
            }
            while (ClientSetup.KEY_SPACE_CUT.consumeClick()) {
                if (claimKeyWindow(4)) handleSpaceCutKey(mc.player, shift);
            }
            while (ClientSetup.KEY_CONCEPT_UTILITY.consumeClick()) {
                if (claimKeyWindow(5)) handleUtilityKey(mc.player, shift);
            }
            if (minePulseCooldown > 0) {
                minePulseCooldown--;
            }
            if (mc.options.keyAttack.isDown() && minePulseCooldown <= 0
                    && EntityBlockMiningHandler.canMineEntityWith(mc.player, mc.player.getMainHandItem())) {
                LivingEntity target = EntityUtils.unwrapLiving(mc.crosshairPickEntity);
                if (target != null && SeveredCapabilityProvider.get(target)
                        .map(c -> c.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)).orElse(false)) {
                    mc.player.swing(InteractionHand.MAIN_HAND);
                    ModNetwork.sendToServer(new MineEntityTickPacket(target.getId(), false));
                    minePulseCooldown = 3;
                } else if (mc.player.isShiftKeyDown() && mc.player.getXRot() > 45.0f
                        && SeveredCapabilityProvider.get(mc.player)
                        .map(c -> c.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)).orElse(false)) {
                    mc.player.swing(InteractionHand.MAIN_HAND);
                    ModNetwork.sendToServer(new MineEntityTickPacket(mc.player.getId(), true));
                    minePulseCooldown = 3;
                }
            }
            if (ConceptBladeAttachment.isAttached(mc.player.getMainHandItem())) {
                boolean useDown = mc.options.keyUse.isDown();
                boolean canCharge = mc.player.isShiftKeyDown() && mc.player.getOffhandItem().isEmpty();
                if (!canCharge) {
                    attachedChargeTicks = 0;
                } else if (useDown) {
                    attachedChargeTicks++;
                } else if (attachedChargeTicks > 0) {
                    if (attachedChargeTicks >= ConceptKnifeItem.REALITY_BREAK_CHARGE_TICKS) {
                        ModNetwork.sendToServer(new ConceptActionPacket(ConceptActionPacket.Action.REALITY_BREAK));
                    } else if (attachedChargeTicks <= 5 && mc.crosshairPickEntity == null) {
                        ModNetwork.sendToServer(new ConceptActionPacket(ConceptActionPacket.Action.RIGHT_AIR));
                    }
                    attachedChargeTicks = 0;
                }
            } else {
                attachedChargeTicks = 0;
            }
        } else {
        }
    }

    private static void drainConceptKeyClicks() {
        while (ClientSetup.KEY_CAST_STOLEN_SKILL.consumeClick()) {}
        while (ClientSetup.KEY_CYCLE_STOLEN_SKILL.consumeClick()) {}
        while (ClientSetup.KEY_OPEN_DISSECT_PANEL.consumeClick()) {}
        while (ClientSetup.KEY_TIME_CUT.consumeClick()) {}
        while (ClientSetup.KEY_SPACE_CUT.consumeClick()) {}
        while (ClientSetup.KEY_CONCEPT_UTILITY.consumeClick()) {}
    }

    @SubscribeEvent
    public static void onSocialScreenOpening(net.minecraftforge.client.event.ScreenEvent.Opening event) {
        if (System.currentTimeMillis() <= suppressSocialScreenUntilMs
                && event.getNewScreen() instanceof net.minecraft.client.gui.screens.social.SocialInteractionsScreen) {
            suppressSocialScreenUntilMs = 0L;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onManuscriptPick(InputEvent.InteractionKeyMappingTriggered event) {
        if ((event.isAttack() || event.isUseItem()) &&
                com.abovethememe.client.gui.StoryProofScreen.pick(event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (event.isUseItem() && com.abovethememe.core.conceptknife.PaperDrop.aim(Minecraft.getInstance().player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onAttackBlockWhileSelfMining(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isShiftKeyDown() || mc.player.getXRot() <= 45.0f) {
            return;
        }
        if (mc.crosshairPickEntity != null || !EntityBlockMiningHandler.canMineEntityWith(mc.player, mc.player.getMainHandItem())) {
            return;
        }
        if (SeveredCapabilityProvider.get(mc.player)
                .map(c -> c.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS)).orElse(false)) {
            event.setCanceled(true);
            event.setSwingHand(true);
        }
    }
}
