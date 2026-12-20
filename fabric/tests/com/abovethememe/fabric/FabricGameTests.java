package com.abovethememe.fabric;

import com.abovethememe.registry.ModItems;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockSurfaces;
import com.abovethememe.core.conceptknife.ItemLooks;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.ToolRatings;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemCallbacks;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static net.minecraft.world.InteractionHand.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;

public final class FabricGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE)
    public void knifeToolHooksAndReturn(GameTestHelper h) {
        h.assertTrue(ItemCallbacks.hookNames(Items.BOW).containsAll(java.util.List.of("USE","RELEASE")),
                "Missing use/release in runtime namespace");
        h.assertTrue(ItemCallbacks.hookNames(Items.SHEARS).containsAll(java.util.List.of("MINE","USE_ON")),
                "Missing break/block interaction");
        var source=new ItemStack(Items.SNOWBALL);
        var row=ItemMechanicInspector.collectItemEntries(source).stream()
                .filter(r->r.keyId().equals("item_power:minecraft:snowball") && !r.severed()).findFirst().orElseThrow();
        var paper=ItemMechanicInspector.severItemTrait(source,row.kind(),row.traitBit(),row.keyId());
        var host=new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,paper),"Power not transferable");
        var back=ItemMechanicInspector.severItemTrait(host,row.kind(),0,"ungraft:0");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(source,back)
                && !ItemMechanicInspector.isSpecialSevered(source)
                && !ConceptItemGrafting.hasGraftedItemPower(source)
                && !ConceptItemGrafting.hasGraftedItemPower(host),"Original became a graft");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void storedTraits(GameTestHelper h) {
        var level=h.getLevel();
        var sheep=EntityType.SHEEP.create(level);
        sheep.oob$tag().putString("abovethememe:probe","test");
        var loaded=EntityType.SHEEP.create(level);
        loaded.load(sheep.saveWithoutId(new CompoundTag()));
        h.assertTrue("test".equals(loaded.oob$tag().getString("abovethememe:probe")),"lost entity tag");
        h.assertTrue(BuiltInRegistries.ITEM.getKey(ModItems.DRAGON_SPINE.get()).getNamespace().equals("abovethememe"),"missing dragon spine");
        h.succeed();
    }

    private static net.minecraft.server.level.ServerPlayer actor(GameTestHelper h) {
        var p=net.fabricmc.fabric.api.entity.FakePlayer.get(h.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"FabricCutter"));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.getAbilities().mayBuild=true;
        var at=h.absolutePos(new BlockPos(3,3,3));
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        return p;
    }

    private static void move(GameTestHelper h,net.minecraft.server.level.ServerPlayer p,ItemStack from,ItemStack to,String part) {
        var src=ConceptRules.item(p,MODE_OFFHAND_ITEM,from);
        var layer=new ToolRatings();
        String prefix=layer.prefix()+part+"/";
        var row=ConceptRules.entries(src).stream().filter(e->e.keyId().startsWith(prefix) && !e.severed()).findFirst()
                .orElseThrow(()->new AssertionError("Missing part "+part));
        String key=row.keyId().substring(layer.prefix().length());
        var paper=layer.cut(src,key);
        h.assertTrue(!paper.isEmpty() && layer.cut(src,key).isEmpty(),"Empty/duplicated "+part);
        h.assertTrue(ConceptRules.apply(ConceptRules.item(p,MODE_OFFHAND_ITEM,to),paper) && paper.isEmpty(),"Did not move "+part);
    }

    @GameTest(template="abovethememe:arena",batch="fabric_tools")
    public void glassAndSkinReturn(GameTestHelper h) {
        var p = actor(h);
        var level = h.getLevel();
        var pos = p.blockPosition().south(2);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState());
        var texture = new ItemLooks().cut(ConceptRules.block(p, pos), "block/surface/minecraft:glass");
        h.assertTrue(!texture.isEmpty() && BlockSurfaces.view(level, pos) != null, "No missing surface");
        int flag = BlockMechanicManager.BLOCK_TRANSPARENCY;
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, pos, flag, "block_transparency", p), "No glass cut");
        var sheet = p.getInventory().getItem(0);
        h.assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && BlockMechanicManager.hasFlag(level, pos, flag), "No light sheet");
        p.gameMode.useItemOn(p, level, sheet, MAIN_HAND, hit);
        h.assertTrue(sheet.isEmpty() && BlockMechanicManager.getMask(level, pos) == 0
                && BlockMechanicManager.getGraftMask(level, pos) == 0 && BlockSurfaces.view(level, pos) != null,
                "Light became a graft or changed the independent surface");
        p.setItemInHand(MAIN_HAND, texture);
        p.gameMode.useItemOn(p, level, texture, MAIN_HAND, hit);
        h.assertTrue(texture.isEmpty() && BlockSurfaces.view(level, pos) == null, "Residual surface");
        var coat = new ItemLooks().cut(ConceptRules.self(p), "living/" + p.getUUID());
        h.assertTrue("".equals(ItemLooks.body(p)), "Missing self cut");
        h.assertTrue(ConceptRules.apply(ConceptRules.self(p), coat) && ItemLooks.body(p) == null, "Residual body layer");
        h.succeed();
    }

    @GameTest(template="abovethememe:arena",batch="fabric_tools")
    public void separateWoodAndTillage(GameTestHelper h) {
        var p=actor(h);
        var pos=p.blockPosition().south(2);
        var level=h.getLevel();
        var log=Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
        var axe=new ItemStack(Items.IRON_AXE);
        var apple=new ItemStack(Items.APPLE);
        p.setItemInHand(MAIN_HAND,axe);
        p.setItemInHand(OFF_HAND,apple);
        level.setBlockAndUpdate(pos,log);
        move(h,p,axe,apple,"axe_strip");
        p.gameMode.useItemOn(p,level,axe,MAIN_HAND,hit);
        h.assertTrue(level.getBlockState(pos).equals(log),"Donor retained strip");
        p.gameMode.useItemOn(p,level,apple,OFF_HAND,hit);
        var after=level.getBlockState(pos);
        h.assertTrue(after.is(Blocks.STRIPPED_OAK_LOG) && after.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.X,
                "Grafted apple did not strip horizontal log");
        var hoe=new ItemStack(Items.IRON_HOE);
        p.setItemInHand(MAIN_HAND,hoe);
        level.setBlockAndUpdate(pos.above(),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos,Blocks.DIRT.defaultBlockState());
        move(h,p,hoe,apple,"till");
        p.gameMode.useItemOn(p,level,hoe,MAIN_HAND,hit);
        h.assertTrue(level.getBlockState(pos).is(Blocks.DIRT),"Donor retained till");
        p.gameMode.useItemOn(p,level,apple,OFF_HAND,hit);
        h.assertTrue(level.getBlockState(pos).is(Blocks.FARMLAND),"Grafted apple did not till");
        h.succeed();
    }

    @GameTest(template="abovethememe:arena",batch="fabric_wear")
    public void snowWithoutWarmth(GameTestHelper h) {
        var p=actor(h);
        var boots=new ItemStack(Items.LEATHER_BOOTS);
        var apple=new ItemStack(Items.APPLE);
        p.setItemSlot(EquipmentSlot.FEET,boots);
        h.assertTrue(PowderSnowBlock.canEntityWalkOnPowderSnow(p) && !p.canFreeze(),"Invalid boot control");
        move(h,p,boots,apple,"snow_walk/item");
        h.assertTrue(!PowderSnowBlock.canEntityWalkOnPowderSnow(p) && !p.canFreeze(),"Snow or warmth incorrectly retained");
        p.setItemSlot(EquipmentSlot.FEET,ItemStack.EMPTY);
        p.setItemInHand(OFF_HAND,apple);
        h.assertTrue(PowderSnowBlock.canEntityWalkOnPowderSnow(p) && p.canFreeze(),"Grafted apple also moved warmth");
        h.succeed();
    }
}
