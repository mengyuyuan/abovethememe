package com.abovethememe.gametest;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.players.GameProfileCache;

/** The Forge 1.20.1 game-test launcher omits the player cache used by ownership-aware mods. */
public final class GameTestProfiles {
    private GameTestProfiles() {}

    public static void install(MinecraftServer server) {
        if (server.getProfileCache()!=null) return;
        if (!(server instanceof net.minecraft.gametest.framework.GameTestServer))
            throw new IllegalArgumentException("Test server required");
        try {
            var field=java.util.Arrays.stream(MinecraftServer.class.getDeclaredFields())
                    .filter(f -> f.getType()==Services.class).findFirst().orElseThrow();
            field.setAccessible(true);
            var original=(Services)field.get(server);
            var file=new java.io.File(server.getServerDirectory(),"gametest-usercache.json");
            var cache=new GameProfileCache(original.profileRepository(),file);
            field.set(server,new Services(original.sessionService(),original.servicesKeySet(),original.profileRepository(),cache));
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Unable to supply the game-test profile cache",error);
        }
    }
}
