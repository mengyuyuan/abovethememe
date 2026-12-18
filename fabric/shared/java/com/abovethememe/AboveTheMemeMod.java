package com.abovethememe;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.ModEntityDeepInspector;
import com.abovethememe.fabric.*;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.*;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;

public final class AboveTheMemeMod implements ModInitializer {
    public static final String MOD_ID="abovethememe";
    public static final Logger LOGGER=LogUtils.getLogger();

    @Override public void onInitialize() {
        var bus=Platform.EVENT_BUS;
        ModBlocks.register(bus);
        ModBlockEntities.register(bus);
        ModEffects.EFFECTS.register(bus);
        ModSounds.SOUNDS.register(bus);
        ModEntities.register(bus);
        ModItems.register(bus);
        ModRecipes.register(bus);
        ModCreativeTabs.register(bus);

        ServerConfig.SPEC.load(Platform.Paths.CONFIGDIR.get().resolve("abovethememe-server.json"));
        bus.install("common");
        bus.post(new Events.EntityAttributeCreationEvent());
        ModNetwork.register();
        CommonInit.install();
        ModEntityDeepInspector.registerOptionalModEventBridges();
        LivingLiquefactionHandler.registerDispenserBehaviors();
        LOGGER.info("Above the Meme initialized on Fabric");
    }
}
