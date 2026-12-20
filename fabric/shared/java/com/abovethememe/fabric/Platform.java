package com.abovethememe.fabric;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.server.MinecraftServer;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Supplier;

public final class Platform {
    private static final Platform INSTANCE=new Platform();
    public static final Bus EVENT_BUS=new Bus();
    public enum Dist { CLIENT, DEDICATED_SERVER;
        public boolean isClient() { return this==CLIENT; }
    }
    public enum Paths {
        CONFIGDIR, GAMEDIR;
        public Path get() { return this==CONFIGDIR?FabricLoader.getInstance().getConfigDir():FabricLoader.getInstance().getGameDir(); }
    }
    public static final Dist dist=FabricLoader.getInstance().getEnvironmentType()==EnvType.CLIENT?Dist.CLIENT:Dist.DEDICATED_SERVER;
    static volatile MinecraftServer server;
    private Platform() {}
    public static Platform get() { return INSTANCE; }
    public static MinecraftServer getCurrentServer() { return server; }
    public boolean isLoaded(String id) { return FabricLoader.getInstance().isModLoaded(id); }
    public Optional<ModContainer> getModContainerById(String id) { return FabricLoader.getInstance().getModContainer(id); }
    public static void unsafeRunWhenOn(Dist side,Supplier<Runnable> task) { if(side==dist) task.get().run(); }
}
