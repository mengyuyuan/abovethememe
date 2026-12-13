package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityImpl;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import static com.abovethememe.core.conceptknife.LivingLiquefactionHandler.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SteamGameTest {
    private static final class Trial {
        final GameTestHelper h;
        final FakePlayer p;
        final ISeveredCapability cap;
        final BlockPos base;

        Trial(GameTestHelper helper) {
            this(helper,"fluid_flow_water");
        }

        Trial(GameTestHelper helper, String source) {
            h=helper;
            var level=h.getLevel();
            base=h.absolutePos(new BlockPos(5,3,5));
            level.setBlock(base.below(),Blocks.MAGMA_BLOCK.defaultBlockState(),18);
            p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"SteamQA"));
            p.setGameMode(GameType.SURVIVAL);
            p.setPos(Vec3.atBottomCenterOf(base));
            p.setOnGround(true);
            cap=SeveredCapabilityProvider.get(p).orElseThrow(AssertionError::new);
            var paper=JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL,
                    source,"Test",source.startsWith("fluid_body:") ? source.substring(11) : "minecraft:water",0,0);
            JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,p,paper);
            h.assertTrue(isActivelyLiquefied(p),"No liquid body for "+source);
        }

        void tick(int n) {
            for(int i=0;i<n;i++) {
                p.tickCount++;
                LiquidReactions.tick(h.getLevel(),p,cap,getLiquidForm(cap));
            }
        }

        void lift(int n) {
            for(int i=0;i<n;i++) {
                tick(1);
                p.move(MoverType.SELF,p.getDeltaMovement());
            }
        }

        void boil() {
            tick(19);
            h.assertTrue(cap.getSteamTicks()==19 && !SteamPhase.active(cap),"Began before sustained heat");
            tick(1);
            h.assertTrue(SteamPhase.active(cap),"No evaporation after 20 ticks");
        }
    }

    @GameTest(template="arena",batch="steam")
    public static void strongHeatAndBoundedRise(GameTestHelper h) {
        var t=new Trial(h);
        var level=h.getLevel();
        level.setBlock(t.base.below(),Blocks.TORCH.defaultBlockState(),18);
        t.tick(26);
        h.assertTrue(t.cap.getSteamTicks()==0,"Torch must not evaporate water");
        level.setBlock(t.base.below(),Blocks.MAGMA_BLOCK.defaultBlockState(),18);
        t.tick(18);
        level.setBlock(t.base.below(),Blocks.STONE.defaultBlockState(),18);
        t.tick(1);
        h.assertTrue(t.cap.getSteamTicks()==0,"Retained interrupted heat");
        level.setBlock(t.base.below(),Blocks.MAGMA_BLOCK.defaultBlockState(),18);
        t.boil();
        level.setBlock(t.base.below(),Blocks.STONE.defaultBlockState(),18);
        t.lift(50);
        h.assertTrue(Math.abs(t.p.getY()-t.base.getY()-5)<.02,"Side opening missed at 50 ticks");
        t.lift(30);
        h.assertTrue(!SteamPhase.active(t.cap) && t.p.getDeltaMovement().y<=0 && t.p.getY()-t.base.getY()<=8.01,"Unbounded lift");
        h.succeed();
    }

    @GameTest(template="arena",batch="steam")
    public static void iceContactThenRecovery(GameTestHelper h) {
        var t=new Trial(h);
        t.cap.setPigment(0x2389CE,0);
        t.boil();
        h.getLevel().setBlock(t.base.above(2),Blocks.ICE.defaultBlockState(),18);
        t.lift(22);
        h.assertTrue(t.cap.getSteamTicks()<0 && t.cap.getLiquidSolidifyTicks()==0
                && t.cap.getPigment()==0x2389CE && t.p.getY() < t.base.getY()+2,"Ice phase order or lost color");
        t.p.setPos(Vec3.atBottomCenterOf(t.base));
        t.p.setOnGround(true);
        int remaining=-t.cap.getSteamTicks();
        t.tick(remaining);
        h.assertTrue(t.cap.getSteamTicks()==0,"Condensation recovery bypassed");
        t.boil();
        h.succeed();
    }

    @GameTest(template="arena",batch="steam")
    public static void sideDoorDoesNotCondenseSteam(GameTestHelper h) {
        var t=new Trial(h);
        for (int y=0;y<9;y++) if (y!=5 && y!=6)
            h.getLevel().setBlock(t.base.offset(0,y,-2),Blocks.STONE_BRICKS.defaultBlockState(),18);
        for (int z=-5;z<=-3;z++)
            h.getLevel().setBlock(t.base.offset(0,4,z),Blocks.STONE_BRICKS.defaultBlockState(),18);
        t.boil();
        for (int i=0; i<62; i++) {
            t.tick(1);
            t.p.move(MoverType.SELF,new Vec3(0,t.p.getDeltaMovement().y,i<32?0:-.16));
        }
        h.assertTrue(t.p.getZ()<t.base.getZ()-1.9 && SteamPhase.active(t.cap),"Stuck against door lip "+t.p.position());
        t.p.setShiftKeyDown(true);
        t.tick(1);
        t.p.move(MoverType.SELF,new Vec3(0,-3,0));
        h.assertTrue(Math.abs(t.p.getY()-t.base.getY()-5)<.005 && t.cap.getSteamTicks()<0,"Missed landing");
        h.succeed();
    }

    @GameTest(template="arena",batch="steam_weather")
    public static void rainCondensesOutdoors(GameTestHelper h) {
        var t=new Trial(h);
        var level=h.getLevel();
        h.setBiome(net.minecraft.world.level.biome.Biomes.PLAINS);
        float old=level.getRainLevel(1);
        try {
            level.setRainLevel(0);
            t.boil();
            level.setRainLevel(1);
            // Modern GameTest can put a transparent, motion-blocking roof over the plot.
            var top=level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,t.base);
            if (top.getY()>t.base.getY()) {
                t.tick(1);
                h.assertTrue(SteamPhase.active(t.cap),"Rain penetrated the roof");
                t.p.setPos(Vec3.atBottomCenterOf(top));
            }
            h.assertTrue(level.isRainingAt(t.p.blockPosition()),"Rain fixture "+level.canSeeSky(t.base)+" wet="+level.isRaining()+" biome="+level.getBiome(t.base).unwrapKey());
            t.tick(1);
            h.assertTrue(t.cap.getSteamTicks()==-20 && isActivelyLiquefied(t.p),"Rain did not condense vapor");
        } finally { level.setRainLevel(old); }
        h.succeed();
    }

    @GameTest(template="arena",batch="steam")
    public static void taggedAndUntaggedRealFluids(GameTestHelper h) {
        var tagged=SteamFluidGameTest.TAGGED.source;
        var control=SteamFluidGameTest.CONTROL.source;
        h.assertTrue(tagged.is(FluidTags.WATER) && !control.is(FluidTags.WATER),"Invalid fluid tag fixtures");
        var a=new Trial(h,FluidBody.key(tagged));
        var b=new Trial(h,FluidBody.key(control));
        a.boil();
        b.tick(41);
        h.assertTrue(getLiquidForm(b.cap)==LIQUID_MODDED && !SteamPhase.active(b.cap),"Name-based false positive");
        h.succeed();
    }

    @GameTest(template="arena",batch="steam")
    public static void orderDoesNotChangeHeavyColoredMist(GameTestHelper h) {
        var a=new Trial(h);
        var b=new Trial(h);
        a.cap.setPigment(0x2487FF,0);
        a.cap.addBorrowedBlockSpecial("anvil","minecraft:anvil");
        b.cap.addBorrowedBlockSpecial("anvil","minecraft:anvil");
        b.cap.setPigment(0x2487FF,0);
        for (var t : new Trial[]{a,b}) {
            t.boil();
            h.assertTrue(t.cap.isHeavySteam() && t.p.getDeltaMovement().y==0 && t.p.fallDistance==0
                    && t.cap.getPigment()==0x2487FF,"Composition order changed effect");
            t.cap.removeBorrowedBlockSpecial("anvil");
            t.tick(1);
            h.assertTrue(t.p.getDeltaMovement().y>0 && !t.cap.isHeavySteam(),"Stale gravity");
            t.p.setShiftKeyDown(true);
            t.tick(1);
            h.assertTrue(!SteamPhase.active(t.cap) && t.cap.getPigment()==0x2487FF,"Manual condensation");
        }
        h.succeed();
    }

    @GameTest(template="arena",batch="steam")
    public static void obstructionFreezeScoopAndCut(GameTestHelper h) {
        var t=new Trial(h);
        var other=new Trial(h);
        other.p.setPos(Vec3.atBottomCenterOf(t.base.east()));
        t.boil();
        t.cap.setTimeFreezeTicks(40);
        t.tick(12);
        h.assertTrue(t.cap.getSteamTicks()==20 && !canScoopEntity(t.p,other.p),"Time advanced or bucket accepted");
        t.cap.setTimeFreezeTicks(0);
        h.getLevel().setBlock(t.base.above(),Blocks.STONE.defaultBlockState(),18);
        t.lift(14);
        h.assertTrue(t.p.getBoundingBox().maxY<=t.base.getY()+1.001 && !SteamPhase.canStand(h.getLevel(),t.p),"Wall penetration");
        ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(),t.p,t.p,"block_sp:fluid_flow_water");
        h.assertTrue(SteamPhase.active(t.cap),"Unfolded through ceiling");
        h.getLevel().setBlock(t.base.above(),Blocks.AIR.defaultBlockState(),18);
        ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(),t.p,t.p,"block_sp:fluid_flow_water");
        h.assertTrue(t.cap.getSteamTicks()==0 && getLiquidForm(t.cap)==LIQUID_NONE
                && t.p.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Body or paper lost");
        h.succeed();
    }

    @GameTest(template="arena",batch="steam")
    public static void containmentAndRejoin(GameTestHelper h) {
        var t=new Trial(h);
        t.boil();
        var saved=new SeveredCapabilityImpl();
        saved.deserializeNBT(t.cap.serializeNBT());
        h.assertTrue(SteamPhase.active(saved),"State not synchronized");
        SteamPhase.reset(t.p);
        h.assertTrue(t.cap.getSteamTicks()==0 && isActivelyLiquefied(t.p),"Liquid lost on exit");
        t.boil();
        try {
            h.assertTrue(VoidPrisonManager.imprison(h.getLevel(),null,t.p,345L),"Prison fixture");
            t.tick(32);
            h.assertTrue(!SteamPhase.active(t.cap) && VoidPrisonManager.isImprisoned(t.p.getUUID()),"Prison bypass");
        } finally {
            VoidPrisonManager.release(h.getLevel().getServer(),t.p.getUUID());
        }
        h.succeed();
    }

    @GameTest(template="arena",batch="steam")
    public static void inspectionFollowsInventory(GameTestHelper h) {
        var a=new Trial(h); var b=new Trial(h);
        a.boil();
        var knife=new ItemStack(ModItems.CONCEPT_KNIFE.get());
        a.p.getInventory().setItem(16,knife);
        h.assertTrue(ConceptSight.canSee(a.p) && !ConceptSight.canSee(b.p),"Inspection leaked");
        a.p.getInventory().setItem(16,ItemStack.EMPTY);
        b.p.getInventory().setItem(16,knife);
        h.assertTrue(!ConceptSight.canSee(a.p) && ConceptSight.canSee(b.p) && SteamPhase.active(a.cap),"Inventory exchange");
        h.succeed();
    }
}
