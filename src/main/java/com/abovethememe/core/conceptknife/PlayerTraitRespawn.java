package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;

/** Runs on the copied capability only for a death, never for a return from the End. */
public final class PlayerTraitRespawn {
    static final String CUT_MODE = "abovethememe:cut_original_mode";
    private static final String RESTORE_MODE = "abovethememe:respawn_mode";

    private PlayerTraitRespawn() {}

    public static void restore(Player old, Player fresh, ISeveredCapability cap) {
        if (cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_VOICE)) {
            fresh.setSilent(false);
        }
        // A pasted scale uses the same field, but applying it removes the cut marker.
        if (cap.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_SCALE)) {
            cap.setCustomScaleFactor(1.0f);
        }
        if (cap.hasSeveredKey(HudConceptHandler.KEY_HUD_GAMEMODE) && old instanceof ServerPlayer source) {
            var mode = originalMode(source);
            fresh.getPersistentData().putString(RESTORE_MODE, mode == null ? "" : mode.getName());
        }
        EntityReturn.forget(fresh);
        fresh.getPersistentData().remove("abovethememe:severed_flight");

        // ItemLooks stores attached appearance layers alongside the negative keys.
        cap.getSeveredKeys().removeIf(key -> !ItemLooks.isGraftedAppearance(key));
        cap.setSeveredJsonMask(0);
        cap.setDesktopWalkTicks(0);
        cap.setPhaseWalkTicks(0);
        cap.setLiquidSolidifyTicks(0);
        cap.setEntityMineProgress(0.0f);
        cap.setStarvationDrainTicks(0);
        cap.setDrySuffocateTicks(0);
    }

    private static GameType originalMode(ServerPlayer source) {
        var saved = source.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (saved.contains(CUT_MODE)) return GameType.byName(saved.getString(CUT_MODE), null);
        // Older saves stored only the fallback policy. A migrated unknown cut can also
        // have cut_creative=true, so never infer privileged modes from this flag alone.
        var previous = source.gameMode.getPreviousGameModeForPlayer();
        if (source.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                && previous == GameType.CREATIVE && saved.getBoolean(HudConceptHandler.CUT_CREATIVE)) {
            return GameType.CREATIVE;
        }
        return previous == GameType.SURVIVAL ? GameType.SURVIVAL : null;
    }

    /** Vanilla installs the connection and copies its fallback mode after the clone event. */
    public static void finishModeRestore(ServerPlayer player) {
        var data = player.getPersistentData();
        if (!data.contains(RESTORE_MODE)) return;
        var original = GameType.byName(data.getString(RESTORE_MODE), null);
        data.remove(RESTORE_MODE);
        HudConceptHandler.forgetModeCut(player);
        if (original != null) player.setGameMode(original);
    }
}
