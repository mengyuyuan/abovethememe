package com.abovethememe.fabric;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

public record Reload(ResourceLocation getFabricId,PreparableReloadListener target) implements IdentifiableResourceReloadListener {
    public static void register(PackType type,PreparableReloadListener listener) {
        String path="reload/"+listener.getClass().getName().replace('.','/').replace('$','_').toLowerCase(java.util.Locale.ROOT);
        ResourceManagerHelper.get(type).registerReloadListener(new Reload(ResourceLocation.tryBuild("abovethememe",path),listener));
    }
    @Override public CompletableFuture<Void> reload(PreparationBarrier barrier,ResourceManager manager,
            ProfilerFiller prepareProfiler,ProfilerFiller applyProfiler,Executor worker,Executor game) {
        return target.reload(barrier,manager,prepareProfiler,applyProfiler,worker,game);
    }
}
