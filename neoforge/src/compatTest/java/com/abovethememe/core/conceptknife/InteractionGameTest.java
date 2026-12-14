package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class InteractionGameTest {
    private static ServerPlayer player(GameTestHelper h,BlockPos at) {
        var p=com.abovethememe.gametest.PortFixtures.rider(h.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"MenuQA"));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        p.setYHeadRot(0);
        return p;
    }

    private static boolean moving(GameTestHelper h,BlockPos from,net.minecraft.world.level.block.Block block) {
        return h.getLevel().isEmptyBlock(from)
                && h.getLevel().getBlockEntity(from.south()) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity piston
                && piston.getMovedState().is(block);
    }

    private static ItemStack chest() {
        return JsonTraitPaperItem.createBlockUiPaper("minecraft:chest","箱子",null,false,null,"",0L);
    }

    private static ItemStack carrier(GameTestHelper h,ItemStack paper) {
        var stack=new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stack,paper),"Cannot install menu");
        return stack;
    }

    private static void use(GameTestHelper h,ServerPlayer p) {
        h.assertTrue(p.gameMode.useItem(p,p.serverLevel(),p.getMainHandItem(),MAIN_HAND).consumesAction(),
                "Click not consumed");
    }

    private static ChestMenu open(GameTestHelper h,ServerPlayer p) {
        use(h,p);
        h.assertTrue(p.containerMenu instanceof ChestMenu,"Missing chest");
        return (ChestMenu)p.containerMenu;
    }

    private static void choose(ServerPlayer p,String token,int mode) {
        ConceptKnifeDispatcher.handleTraitSeverRequest(p,new SeverTraitRequestPacket(MODE_CLICK_CHOICE,
                p.containerMenu.containerId,BlockPos.ZERO,KIND_RULE,mode,token,0));
    }

    private static String preview(GameTestHelper h,ServerPlayer p,ItemStack paper) {
        var menu=p.inventoryMenu;
        var before=p.getMainHandItem().copy();
        menu.setCarried(paper);
        menu.clicked(36,1,ClickType.PICKUP,p);
        String token=RightClickChoices.pending(p);
        h.assertTrue(!token.isEmpty() && ItemStack.matches(before,p.getMainHandItem())
                && !menu.getCarried().isEmpty(),"Preview consumed something");
        return token;
    }

    @GameTest(template="arena",batch="interactions",timeoutTicks=90)
    public static void previewDoesNotConsumeOrReplay(GameTestHelper h) {
        var at=h.absolutePos(new BlockPos(4,3,2));
        var p=player(h,at);
        var q=player(h,at.east());
        var host=carrier(h,chest());
        p.setItemInHand(MAIN_HAND,host);
        var paper=PistonParts.Part.PUSH.sheet();
        String cancel=preview(h,p,paper);
        choose(p,cancel,0);
        choose(p,cancel,3);
        h.assertTrue(ConceptRules.stroke(host)==0 && !paper.isEmpty(),"Cancel lost paper");
        String stale=preview(h,p,paper);
        var other=carrier(h,chest());
        ConceptRules.write(other).putInt("revision",2);
        p.setItemInHand(MAIN_HAND,other);
        choose(p,stale,2);
        h.assertTrue(ConceptRules.stroke(other)==0 && !paper.isEmpty(),"Replaced target changed");
        p.setItemInHand(MAIN_HAND,host);
        String token=preview(h,p,paper);
        choose(q,token,3);
        h.assertTrue(ConceptRules.stroke(host)==0 && !paper.isEmpty(),"Another player accepted");
        choose(p,token,1);
        choose(p,token,3);
        h.assertTrue(p.inventoryMenu.getCarried().isEmpty() && ConceptRules.stroke(host)==PistonParts.NO_PUSH,"No binding");
        var block=at.above().south(2);
        h.getLevel().setBlockAndUpdate(block,Blocks.GOLD_BLOCK.defaultBlockState());
        open(h,p);
        p.closeContainer();
        h.assertTrue(h.getLevel().getBlockState(block).is(Blocks.GOLD_BLOCK),"Key action ran on menu click");
        var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(p).stream()
                .filter(RightClickBinding::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(p.serverLevel(),p,skill)
                && moving(h,block,Blocks.GOLD_BLOCK),"Skill did not push");
        h.assertTrue(!new PistonParts().cut(held(p,host),"push").isEmpty()
                && !NativeMobMechanicEngine.castSkillSpec(p.serverLevel(),p,skill),"Stale key still active");
        open(h,p);
        p.closeContainer();
        System.out.println("CONFLICT_KEY_OK cancel stale player replay click=menu skill=push cut=menu");
        h.succeed();
    }

    @GameTest(template="arena",batch="interactions",timeoutTicks=90)
    public static void moveOneBlockOnceAndPassTheChest(GameTestHelper h) {
        var at=h.absolutePos(new BlockPos(4,3,2));
        var p=player(h,at);
        var q=player(h,at.east());
        var host=carrier(h,chest());
        p.setItemInHand(MAIN_HAND,host);
        var paper=PistonParts.Part.PUSH.sheet();
        edit(h,held(p,paper),0);
        choose(p,preview(h,p,paper),3);
        var block=at.above().south(2);
        h.getLevel().setBlockAndUpdate(block,Blocks.GOLD_BLOCK.defaultBlockState());
        var first=open(h,p);
        h.assertTrue(moving(h,block,Blocks.GOLD_BLOCK),"Must push exactly one cell");
        first.getContainer().setItem(3,new ItemStack(Items.DIAMOND,7));
        h.assertTrue(ConceptItemGrafting.ungraftAt(host,0,"busy").isEmpty(),"Open core removed");
        p.closeContainer();
        p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        q.setItemInHand(MAIN_HAND,host);
        h.getLevel().setBlockAndUpdate(block.east(),Blocks.IRON_BLOCK.defaultBlockState());
        var second=open(h,q).getContainer();
        h.assertTrue(moving(h,block.east(),Blocks.IRON_BLOCK)
                && moving(h,block,Blocks.GOLD_BLOCK),"Wrong owner's aim");
        var taken=second.removeItem(3,2);
        h.assertTrue(taken.is(Items.DIAMOND) && taken.getCount()==2,"Second player lost contents");
        q.closeContainer();
        var core=ConceptItemGrafting.ungraftAt(host,0,"chest");
        h.assertTrue(!core.isEmpty() && ConceptItemGrafting.ungraftAt(host,0,"duplicate").isEmpty(),"Duplicate core");
        var next=carrier(h,core);
        p.setItemInHand(MAIN_HAND,next);
        var back=open(h,p).getContainer();
        h.assertTrue(back.countItem(Items.DIAMOND)==5 && !RightClickBinding.menu(host),"Wrong balance");
        p.closeContainer();
        h.runAfterDelay(5,()->{
            h.assertTrue(h.getLevel().getBlockState(block.south()).is(Blocks.GOLD_BLOCK)
                    && h.getLevel().getBlockState(block.east().south()).is(Blocks.IRON_BLOCK),"Blocks did not settle");
            System.out.println("CONFLICT_BOTH_OK two players two clicks each=1 push chest=7-2=5 detach once");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="interactions",timeoutTicks=90)
    public static void replacementKeepsOriginalStorageAndPersonalChest(GameTestHelper h) {
        var at=h.absolutePos(new BlockPos(4,3,2));
        var p=player(h,at);
        var host=new ItemStack(Items.STICK);
        h.assertTrue(ConceptRules.apply(held(p,host),PistonParts.Part.PUSH.sheet()),"Initial action");
        p.setItemInHand(MAIN_HAND,host);
        choose(p,preview(h,p,chest()),2);
        var block=at.above().south(2);
        h.getLevel().setBlockAndUpdate(block,Blocks.GOLD_BLOCK.defaultBlockState());
        use(h,p);
        h.assertTrue(p.containerMenu==p.inventoryMenu && moving(h,block,Blocks.GOLD_BLOCK),
                "Replacement lost action");
        var open=NativeMobMechanicEngine.collectAllAvailableActiveSkills(p).stream()
                .filter(s->s.startsWith(MachineActivation.OPEN+"|")).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(p.serverLevel(),p,open)
                && p.containerMenu instanceof ChestMenu,"Old menu skill lost");
        ((ChestMenu)p.containerMenu).getContainer().setItem(2,new ItemStack(Items.EMERALD,2));
        p.closeContainer();
        var personal=JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL,"chest","Chest");
        p.setItemInHand(MAIN_HAND,carrier(h,personal));
        open(h,p).getContainer().setItem(0,new ItemStack(Items.COAL,4));
        p.closeContainer();
        p.setItemInHand(MAIN_HAND,carrier(h,personal));
        var another=open(h,p).getContainer();
        h.assertTrue(another.countItem(Items.COAL)==4 && another.countItem(Items.EMERALD)==0,"Personal chest mixed");
        p.closeContainer();
        System.out.println("CONFLICT_REPLACE_OK action first menu second right=push key=chest personal=4 ui=2");
        h.succeed();
    }

    @GameTest(template="arena",batch="interactions",timeoutTicks=90)
    public static void handsAndOppositeCursor(GameTestHelper h) {
        var p=player(h,h.absolutePos(new BlockPos(4,3,2)));
        var item=carrier(h,chest());
        p.setItemInHand(MAIN_HAND,PistonParts.Part.PULL.sheet());
        p.setItemInHand(OFF_HAND,item);
        p.setShiftKeyDown(true);
        ConceptRules.use(p,MAIN_HAND);
        p.setShiftKeyDown(false);
        choose(p,RightClickChoices.pending(p),3);
        h.assertTrue(p.getMainHandItem().isEmpty() && ConceptRules.stroke(item)==PistonParts.CHANGE_PULL,"Hands failed");
        var other=carrier(h,chest());
        p.setItemInHand(MAIN_HAND,JsonTraitPaperItem.createItemSpecialPaper("pearl:teleport","Throw","Pearl"));
        p.inventoryMenu.setCarried(other);
        p.inventoryMenu.clicked(36,1,ClickType.PICKUP,p);
        choose(p,RightClickChoices.pending(p),3);
        var bound=p.inventoryMenu.getCarried();
        h.assertTrue(!bound.isEmpty() && p.getMainHandItem().isEmpty()
                && ConceptItemGrafting.hasGraftedSkill(bound,"pearl:teleport"),"Reverse cursor failed");
        p.inventoryMenu.setCarried(ItemStack.EMPTY);
        p.setItemInHand(MAIN_HAND,bound);
        open(h,p);
        var pearls=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.ThrownEnderpearl.class,
                p.getBoundingBox().inflate(5),e->e.getOwner()==p);
        h.assertTrue(pearls.size()==1,"Pearls launched "+pearls.size());
        p.closeContainer();
        System.out.println("CONFLICT_HAND_OK offhand pull reverse cursor pearl=1");
        h.succeed();
    }
}
