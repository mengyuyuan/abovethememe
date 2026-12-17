package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.mojang.authlib.GameProfile;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import static com.abovethememe.core.conceptknife.PlayerTraitRespawnGameTest.*;

final class PlayerTraitRespawnGameTestCases {
    private static ServerPlayer subject(GameTestHelper h) {
        var p = player(h, new GameProfile(UUID.randomUUID(), "TraitQA"));
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private static ISeveredCapability traits(ServerPlayer p) {
        return SeveredCapabilityProvider.get(p).orElseThrow();
    }

    static void death(GameTestHelper h) {
        var p = subject(h);
        var before = traits(p);
        for (var key : new String[]{EntityConceptRulesHandler.BIO_VOICE, EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS,
                EntityConceptRulesHandler.BIO_SCALE}) {
            h.assertTrue(ModMechanicInspector.severBioPassive(h.getLevel(), p, before, key, p), "Could not cut " + key);
        }
        h.assertTrue(p.isSilent() && before.getCustomScaleFactor() != 1f, "No voice/scale cut");
        before.addSeveredKey(HudConceptHandler.PREFIX_SLOT + 3);
        before.addSeveredKey(HudConceptHandler.KEY_HUD_BACKPACK);
        before.addSeveredKey("body_surface_cut/" + UUID.randomUUID());
        before.addSeveredTrait(ISeveredCapability.TRAIT_PHYSICS);
        before.addBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS, 456);
        before.addBorrowedBioPassive(NativeMobMechanicEngine.BIO_FLIGHT);
        before.setGraftedSoundId("minecraft:entity.cat.ambient");
        var layer = "held_appearance/00000000/surface/" + UUID.randomUUID() + "/NONE/minecraft:stone";
        before.addSeveredKey(layer);
        SeveredCapabilityProvider.syncToPersistentData(p, before);

        var next = replace(h, p, false);
        var after = traits(next);
        h.assertTrue(!next.isSilent() && after.getCustomScaleFactor() == 1f, "Native voice/scale not restored");
        h.assertTrue(after.getSeveredJsonMask() == 0 && after.getSeveredKeys().equals(Set.of(layer)),
                "Cut survived or grafted layer lost: " + after.getSeveredKeys());
        h.assertTrue(!HudConceptHandler.isBackpackSevered(next) && !HudConceptHandler.isSlotSevered(after, 3),
                "Inventory still locked");
        h.assertTrue(after.getBorrowedTraits().getOrDefault(ISeveredCapability.TRAIT_PHYSICS, 0) == 456
                && after.getBorrowedBioPassives().contains(NativeMobMechanicEngine.BIO_FLIGHT)
                && after.getGraftedSoundId().equals("minecraft:entity.cat.ambient"), "Graft lost or duration changed");
        h.assertTrue(next.getPersistentData().getCompound("abovethememe:severed").equals(after.serializeNBT()),
                "Stored data differs from respawned traits");
        h.succeed();
    }

    static void endReturn(GameTestHelper h) {
        var p = subject(h);
        traits(p).addSeveredKey("bio:" + EntityConceptRulesHandler.BIO_VOICE);
        traits(p).addSeveredKey(HudConceptHandler.KEY_HUD_BACKPACK);
        var next = replace(h, p, true);
        h.assertTrue(next.isSilent() && HudConceptHandler.isBackpackSevered(next), "End return removed cuts");
        var clean = replace(h, next, false);
        h.assertTrue(!clean.isSilent() && traits(clean).getSeveredKeys().isEmpty()
                && !clean.getPersistentData().getCompound("abovethememe:severed").contains("severedKeys"),
                "A later death did not clear the final cuts");
        h.succeed();
    }

    static void mode(GameTestHelper h) {
        for (var mode : new GameType[]{GameType.CREATIVE, GameType.SURVIVAL}) {
            var p = subject(h);
            p.setGameMode(mode);
            traits(p).setCustomScaleFactor(1.6f);
            var card = HudConceptHandler.severHudTrait(h.getLevel(), p, traits(p), HudConceptHandler.KEY_HUD_GAMEMODE);
            h.assertTrue(!card.isEmpty() && p.gameMode.getGameModeForPlayer() != mode, "Mode unchanged by cut");
            var next = replace(h, p, false);
            h.assertTrue(next.gameMode.getGameModeForPlayer() == mode && !HudConceptHandler.isGameModeSevered(next),
                    "Did not restore " + mode);
            var saved = next.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
            h.assertTrue(!saved.contains(PlayerTraitRespawn.CUT_MODE) && !saved.contains(HudConceptHandler.CUT_CREATIVE),
                    "Stale mode metadata");
            h.assertTrue(traits(next).getCustomScaleFactor() == 1.6f, "Grafted scale lost");
        }
        h.succeed();
    }
}
