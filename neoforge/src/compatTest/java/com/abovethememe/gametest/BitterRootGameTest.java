package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import com.abovethememe.core.conceptknife.WorldContagionRuleHandler;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.BitterPotatoWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.world.BitterPotatoWorldData.PotatoState.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BitterRootGameTest {
    private static final String STORAGE="abovethememe_bitter_potato";

    private static final class Field implements AutoCloseable {
        final ServerLevel level;
        final ServerPlayer actor;
        final BitterPotatoWorldData before;
        final BitterPotatoWorldData data=new BitterPotatoWorldData();
        final BlockPos root;
        final String dim;
        Field(GameTestHelper h) {
            level=h.getLevel();
            actor=KnifeRuleGameTest.actor(h);
            dim=level.dimension().location().toString();
            root=h.absolutePos(new BlockPos(5,2,5));
            for(int x=-1; x<=3; x++) {
                level.setBlockAndUpdate(root.offset(x,-1,0),Blocks.FARMLAND.defaultBlockState());
                level.setBlockAndUpdate(root.offset(x,0,0),Blocks.POTATOES.defaultBlockState());
            }
            before=BitterPotatoWorldData.get(level.getServer());
            level.getServer().overworld().getDataStorage().set(STORAGE,data);
        }

        void harvest(BlockPos pos) {
            BitterPotatoManager.onBlockBreak(new BlockEvent.BreakEvent(level,pos,level.getBlockState(pos),actor));
        }

        public void close() {
            level.getServer().overworld().getDataStorage().set(STORAGE,before);
        }
    }

    @GameTest(template="arena", batch="bitter_root")
    public static void eatenUnderSuspendedContagionRegrowsAtOriginalField(GameTestHelper h) {
        try(var f=new Field(h)) {
            var laws=WorldConceptSavedData.get(f.level.getServer());
            String key=WorldContagionRuleHandler.KEY_MEME_CONTAGION;
            boolean original=laws.isContagionLawSevered(key);
            var pig=h.spawnWithNoFreeWill(EntityType.PIG,5,2,5);
            try {
                f.data.setActiveItem();
                laws.setContagionLawSevered(key,true);
                BitterPotatoManager.onEatenBy(f.level,pig,1);
                var back=BitterPotatoWorldData.load(f.data.save(new CompoundTag(),com.abovethememe.port.Port.registries()));
                h.assertTrue(back.getState()==SEEKING_ROOTS && pig.blockPosition().equals(back.getSearchOrigin())
                        && back.getDimensionId().equals(f.dim),"Lost the dormant tuber or its location");
                f.data.seekFrom(f.level,f.root,0L);
                BitterPotatoManager.tendRoots(f.level.getServer());
                h.assertTrue(f.data.getState()==SEEKING_ROOTS,"Disabled spread still germinated");
                laws.setContagionLawSevered(key,false);
                BitterPotatoManager.tendRoots(f.level.getServer());
                h.assertTrue(f.data.getState()==INFESTED_ROOT && f.data.getRootPos().equals(f.root),"Failed to resume at origin");
            } finally {
                laws.setContagionLawSevered(key,original);
                pig.discard();
            }
        }
        h.succeed();
    }

    @GameTest(template="arena", batch="bitter_root")
    public static void randomHarvestCannotStealPendingOrOtherDimensionRoot(GameTestHelper h) {
        try(var f=new Field(h)) {
            f.data.seekFrom(f.level,f.root,200);
            f.harvest(f.root);
            h.assertTrue(f.data.getState()==SEEKING_ROOTS,"An unrelated harvest stole a pending root");
            f.data.setInfestedRoot("abovethememe:other",f.root);
            f.harvest(f.root);
            h.assertTrue(f.data.getState()==INFESTED_ROOT,"A different dimension stole the root");
            var box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
            f.actor.setItemInHand(InteractionHand.OFF_HAND,box);
            f.data.setInfestedRoot(f.dim,f.root);
            f.harvest(f.root);
            h.assertTrue(f.data.getState()==CONTAINED && ContainmentBoxItem.SEALED_BITTER_POTATO.equals(
                    ContainmentBoxItem.getSealedType(box)),"Offhand box missed the actual tuber");
        }
        h.succeed();
    }

    @GameTest(template="arena", batch="bitter_root")
    public static void irrigationPinsTheRootAndDryPlantsEscapeOnlyOnce(GameTestHelper h) {
        try(var f=new Field(h)) {
            f.data.setInfestedRoot(f.dim,f.root);
            f.level.setBlockAndUpdate(f.root.below(),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));
            f.harvest(f.root.west());
            h.assertTrue(!f.data.hasRetreated(),"Irrigation did not anchor the tuber");
            f.level.setBlockAndUpdate(f.root.below(),Blocks.FARMLAND.defaultBlockState());
            f.level.setBlockAndUpdate(f.root.above(2),Blocks.STONE.defaultBlockState());
            f.harvest(f.root.west());
            var saved=BitterPotatoWorldData.load(f.data.save(new CompoundTag(),com.abovethememe.port.Port.registries()));
            h.assertTrue(saved.hasRetreated() && saved.getRootPos().equals(f.root.east(3)),"Dry row did not transmit one retreat");
            f.harvest(f.root.east(2));
            h.assertTrue(f.data.getRootPos().equals(f.root.east(3)),"Root moved twice");
        }
        h.succeed();
    }

    @GameTest(template="arena", batch="bitter_root")
    public static void sealedPulseIsFasterNearAnAfflictedTeammate(GameTestHelper h) {
        var p=KnifeRuleGameTest.actor(h);
        var q=KnifeRuleGameTest.actor(h);
        var cap=BitterMelancholyCapabilityProvider.get(q).orElseThrow(AssertionError::new);
        h.getLevel().players().add(q);
        try {
            cap.setAfflicted(true);
            cap.setProgress(40);
            q.moveTo(p.position().add(20,0,0));
            h.assertTrue(BitterPotatoManager.heartbeatPeriod(p)==80,"Distant heartbeat");
            q.moveTo(p.position().add(3,0,0));
            h.assertTrue(BitterPotatoManager.heartbeatPeriod(p)==20,"Close heartbeat");
            cap.setAfflicted(false);
            cap.setProgress(0);
            h.assertTrue(BitterPotatoManager.heartbeatPeriod(p)==240,"Cured patient still detected");
        } finally {
            h.getLevel().players().remove(q);
        }
        h.succeed();
    }
}
