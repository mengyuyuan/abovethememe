package com.abovethememe.fabric;

import net.fabricmc.api.ModInitializer;

public final class LegacyBootstrap implements ModInitializer {
    @Override public void onInitialize() { GameAttributes.init(); }
}
