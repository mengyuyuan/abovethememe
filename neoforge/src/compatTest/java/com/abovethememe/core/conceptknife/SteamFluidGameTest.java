package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.WaterFluid;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.common.NeoForgeMod;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID, bus=EventBusSubscriber.Bus.MOD)
/** Two otherwise identical, bucketable source fluids. Only one is in the water tag. */
public final class SteamFluidGameTest {
    static final Fixture TAGGED = new Fixture("qa_tagged");
    static final Fixture CONTROL = new Fixture("qa_water_lookalike");

    static final class Fixture {
        final ResourceLocation id;
        LiquidBlock block;
        BucketItem bucket;
        WaterFluid.Source source;

        Fixture(String path) {
            id=ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,path);
        }

        void register(RegisterEvent event) {
            event.register(Registries.FLUID,id,()->source=new WaterFluid.Source() {
                @Override public Fluid getSource() { return this; }
                @Override public Item getBucket() { return bucket; }
                @Override public BlockState createLegacyBlock(FluidState s) { return block.defaultBlockState(); }
                @Override public FluidType getFluidType() { return NeoForgeMod.WATER_TYPE.value(); }
            });
            event.register(Registries.BLOCK,id,()->block=new LiquidBlock(source,BlockBehaviour.Properties.of().noCollission().liquid()) {});
            event.register(Registries.ITEM,id.withSuffix("_bucket"),()->bucket=new BucketItem(source,new Item.Properties().stacksTo(1)));
        }
    }

    @SubscribeEvent public static void register(RegisterEvent event) {
        TAGGED.register(event);
        CONTROL.register(event);
    }
}
