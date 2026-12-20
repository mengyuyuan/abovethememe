package com.abovethememe;

import com.abovethememe.core.authorbrush.WrittenMotion;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.ModEntityDeepInspector;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.ModBlockEntities;
import com.abovethememe.registry.ModBlocks;
import com.abovethememe.registry.ModCreativeTabs;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import com.abovethememe.registry.ModRecipes;
import com.mojang.logging.LogUtils;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(AboveTheMemeMod.MOD_ID)
public class AboveTheMemeMod {
    public static final String MOD_ID = "abovethememe";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AboveTheMemeMod(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();

        var motion = net.minecraftforge.registries.DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.ATTRIBUTES, MOD_ID);
        motion.register("scale", () -> WrittenMotion.SCALE);
        motion.register("jump_strength", () -> WrittenMotion.JUMP);
        motion.register(modEventBus);
        modEventBus.addListener((net.minecraftforge.event.entity.EntityAttributeModificationEvent event) -> {
            event.add(net.minecraft.world.entity.EntityType.PLAYER, WrittenMotion.SCALE);
            event.add(net.minecraft.world.entity.EntityType.PLAYER, WrittenMotion.JUMP);
        });
        ModBlocks.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModItems.register(modEventBus);
        com.abovethememe.registry.ModEffects.EFFECTS.register(modEventBus);
        com.abovethememe.registry.ModSounds.SOUNDS.register(modEventBus);
        ModEntities.register(modEventBus);
        ModRecipes.register(modEventBus);
        ModCreativeTabs.register(modEventBus);

        context.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
        context.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);

        modEventBus.addListener(this::commonSetup);
        LOGGER.info("Above the Meme (模因之上) initialized.");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModNetwork.register();
            ModEntityDeepInspector.registerOptionalModEventBridges();
            com.abovethememe.core.conceptknife.LivingLiquefactionHandler.registerDispenserBehaviors();
        });
    }
}
