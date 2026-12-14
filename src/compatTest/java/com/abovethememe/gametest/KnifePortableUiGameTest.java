package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

import static net.minecraft.world.InteractionHand.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePortableUiGameTest {
    private static ServerPlayer player(GameTestHelper h) {
        var p = new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PortableUI"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4,3,4))));
        p.getFoodData().setFoodLevel(10);
        return p;
    }

    private static void use(GameTestHelper h, ServerPlayer p, InteractionHand hand) {
        var held = p.getItemInHand(hand);
        h.assertTrue(!p.isShiftKeyDown() && p.gameMode.useItem(p,h.getLevel(),held,hand).consumesAction()
                && !p.isUsingItem() && held.getCount()==1,"Lost air click to host item");
    }

    private static ChestMenu open(GameTestHelper h, ServerPlayer p, InteractionHand hand) {
        use(h,p,hand);
        h.assertTrue(p.containerMenu instanceof ChestMenu,"No chest menu");
        return (ChestMenu)p.containerMenu;
    }

    @GameTest(template="arena",batch="portable_ui",timeoutTicks=60)
    public static void rightClickChestCoreBeatsFoodAndKeepsSeparateInventories(GameTestHelper h) {
        var p=player(h);
        var first=new ItemStack(Items.STICK);
        var core=ItemMechanicInspector.severItemTrait(new ItemStack(Items.CHEST),
                OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"block_ui");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(first,JsonTraitPaperItem.createItemFoodPaper(3,.2f,null,"Bread"))
                && ConceptItemGrafting.graftTraitOntoItem(first,core),"Cannot attach food and chest to same item");
        p.setItemInHand(MAIN_HAND,first);
        var menu=open(h,p,MAIN_HAND);
        h.assertTrue(BlockUiGraftManager.isProxiedAnchorValid(p),"Lost portable chest anchor");
        menu.getContainer().setItem(3,new ItemStack(Items.DIAMOND,7));
        p.closeContainer();
        h.assertTrue(!BlockUiGraftManager.isPortableOpen(first),"Closed chest still busy");
        p.setItemInHand(MAIN_HAND,ItemStack.of(first.save(new CompoundTag())));

        var second=new ItemStack(Items.SNOWBALL);
        var old=JsonTraitPaperItem.createBlockUiPaper("minecraft:chest","Chest",null,false,null,"",0L);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(second,old),"Legacy chest core not accepted");
        p.setItemInHand(OFF_HAND,second);
        var other=open(h,p,OFF_HAND);
        h.assertTrue(other.getContainer().isEmpty() && BlockUiGraftManager.isProxiedAnchorValid(p),
                "Legacy chest opened another inventory");
        other.getContainer().setItem(3,new ItemStack(Items.EMERALD,2));
        p.closeContainer();

        var a=open(h,p,MAIN_HAND).getContainer();
        h.assertTrue(a.countItem(Items.DIAMOND)==7 && a.countItem(Items.EMERALD)==0,"Main hand lost its contents");
        p.closeContainer();
        var b=open(h,p,OFF_HAND).getContainer();
        h.assertTrue(b.countItem(Items.EMERALD)==2 && b.countItem(Items.DIAMOND)==0,"Offhand lost its contents");
        p.closeContainer();
        h.succeed();
    }

    @GameTest(template="arena",batch="portable_ui",timeoutTicks=60)
    public static void rightClickBlockTraitsAlsoOpensTheirMenus(GameTestHelper h) {
        var p=player(h);
        var first=new ItemStack(Items.APPLE);
        var table=new ItemStack(Items.SNOWBALL);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(first,JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL,"chest","Chest"))
                && ConceptItemGrafting.graftTraitOntoItem(table,JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL,"crafting_table","Table")),"Cannot attach block traits");
        p.setItemInHand(MAIN_HAND,first);
        open(h,p,MAIN_HAND).getContainer().setItem(1,new ItemStack(Items.GOLD_INGOT,4));
        p.closeContainer();
        h.assertTrue(open(h,p,MAIN_HAND).getContainer().countItem(Items.GOLD_INGOT)==4,"Lost personal chest");
        p.closeContainer();
        p.setItemInHand(MAIN_HAND,table);
        use(h,p,MAIN_HAND);
        h.assertTrue(p.containerMenu instanceof CraftingMenu,"Missing crafting table");
        p.closeContainer();
        h.succeed();
    }
}
