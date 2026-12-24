package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import static com.abovethememe.core.conceptknife.PearlBlinkGameTest.player;

/** Exercise actual sever / apply / use / recover paths. The oversized fixture
 * is never sent to the player, even if an assertion fails. */
final class PaperGraftGameTestCases {
    private PaperGraftGameTestCases() {}

    static ServerPlayer survivor(GameTestHelper h) {
        var p=player(h,h.absolutePos(new BlockPos(4,4,4)));
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private static void check(boolean value,String what) {
        if (!value) throw new AssertionError(what);
    }

    static void capacity(ServerLevel level,ServerPlayer player) {
        var state=NbtUtils.writeBlockState(Blocks.CHEST.defaultBlockState());
        var data=new CompoundTag();
        data.putByteArray("payload",new byte[2*1024*1024+1]);
        var over=JsonTraitPaperItem.createBlockUiPaper("minecraft:chest","旧库存",state,true,data,
                level.dimension().location().toString(),player.blockPosition().asLong());
        var small=JsonTraitPaperItem.createBlockUiPaper("minecraft:chest","小库存",state,true,new CompoundTag(),
                level.dimension().location().toString(),player.blockPosition().asLong());
        check(MachineTransfer.fits(level,small),"normal stack rejected");
        check(!MachineTransfer.fits(level,over),"oversized stack accepted");
        check(MachineTransfer.fits(level,PaperCargo.thumbnail(over)),"oversized thumbnail");
        check(!MachineTransfer.fits(level,over),"preview changed the inventory");
        check(PaperCargo.archive(level,over)&&"machine:retrieve".equals(ConceptRules.key(over)),"ticket missing");
        var copy=over.copy();
        check(ConceptRules.apply(ConceptRules.self(player),over)&&over.isEmpty(),"receipt to body");
        check(!ConceptRules.apply(ConceptRules.self(player),copy)&&!copy.isEmpty(),"duplicate receipt");
        var stored=player.getPersistentData().getCompound(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
        check(stored.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT).equals(data),"stored inventory changed");
    }

    static void malformed(ServerLevel level,ServerPlayer player) {
        var cap=SeveredCapabilityProvider.get(player).orElseThrow();
        var hand=InteractionHand.MAIN_HAND;
        var blank=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        player.setItemInHand(hand,blank);
        blank.getItem().use(level,player,hand);
        check(!blank.isEmpty()&&!player.isNoGravity()&&!cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS),"blank paper");
        var actual=JsonTraitPaperItem.createTraitPaper(ISeveredCapability.TRAIT_PHYSICS,"重力",null);
        player.setItemInHand(hand,actual);
        actual.getItem().use(level,player,hand);
        check(actual.isEmpty()&&cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS),"real physics");
        ConceptKnifeDispatcher.severBorrowedTrait(level,player,player,"bit:"+ISeveredCapability.TRAIT_PHYSICS);
        check(!cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS),"remove physics");
        var broken=new CompoundTag();
        broken.putUUID("id",java.util.UUID.randomUUID());
        broken.putString("kind","landing");
        player.getPersistentData().put("abovethememe:held_process",broken);
        var list=ConceptRules.entries(ConceptRules.self(player));
        check(list.stream().noneMatch(e -> e.keyId().equals("process:recover")),"dangling recovery");
        check(list.stream().anyMatch(e -> e.keyId().equals("process:arrival")),"other threads missing");
    }

    static void material(ServerLevel level,ServerPlayer player) {
        var cap=SeveredCapabilityProvider.get(player).orElseThrow();
        var donor=new ItemStack(Items.OAK_PLANKS);
        var entry=ItemMechanicInspector.collectItemEntries(donor).stream()
                .filter(e -> e.keyId().startsWith("ingredient:")).findFirst().orElseThrow();
        var sheet=ItemMechanicInspector.severItemTrait(player,donor,entry.kind(),entry.traitBit(),entry.keyId());
        player.setItemInHand(InteractionHand.MAIN_HAND,sheet);
        sheet.getItem().use(level,player,InteractionHand.MAIN_HAND);
        String skill=cap.getBorrowedActiveSkills().stream().filter(PlayerMaterials::skill).findFirst().orElseThrow();
        var match=net.minecraft.world.item.crafting.Ingredient.of(Items.OAK_PLANKS);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIRT));
        check(!match.test(player.getMainHandItem())&&NativeMobMechanicEngine.castSkillSpec(level,player,skill)
                &&match.test(player.getMainHandItem()),"crafting ingredient not active");
        check(NativeMobMechanicEngine.castSkillSpec(level,player,skill)&&!match.test(player.getMainHandItem()),"erase imprint");
        ConceptKnifeDispatcher.severBorrowedTrait(level,player,player,"active_skill:"+skill);
        check(!NativeMobMechanicEngine.castSkillSpec(level,player,skill),"removed skill still active");
        boolean returned=false;
        for (int i=0;i<player.getInventory().getContainerSize();i++)
            if (entry.keyId().equals(ConceptRules.key(player.getInventory().getItem(i)))) returned=true;
        check(returned,"lost ingredient paper");
    }

    static void blockCallbacks(GameTestHelper h) {
        var level=h.getLevel();
        var player=survivor(h);
        var cow=h.spawn(net.minecraft.world.entity.EntityType.COW,new BlockPos(4,4,8));
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,cow.getEyePosition());
        var cap=SeveredCapabilityProvider.get(player).orElseThrow();
        for (var source : java.util.List.of(Items.TORCH,Items.CACTUS,Items.CRAFTING_TABLE)) {
            String prefix=source==Items.TORCH ? "native_block:ambient:" :
                    source==Items.CACTUS ? "native_block:contact:" : "block_ui";
            var before=new java.util.HashSet<>(cap.getBorrowedActiveSkills());
            var stack=new ItemStack(source);
            var entry=ItemMechanicInspector.collectItemEntries(stack).stream()
                    .filter(e -> e.keyId().startsWith(prefix)).findFirst().orElseThrow();
            var paper=ItemMechanicInspector.severItemTrait(player,stack,entry.kind(),entry.traitBit(),entry.keyId());
            check(!paper.isEmpty(),"no paper for "+prefix);
            player.setItemInHand(InteractionHand.MAIN_HAND,paper);
            paper.getItem().use(level,player,InteractionHand.MAIN_HAND);
            String key=cap.getBorrowedActiveSkills().stream().filter(s->!before.contains(s)).findFirst().orElseThrow();
            float hp=cow.getHealth();
            player.getPersistentData().remove(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
            check(paper.isEmpty() && NativeMobMechanicEngine.castSkillSpec(level,player,key),"not usable "+prefix);
            if (source==Items.CACTUS) check(cow.getHealth()<hp,"no contact damage");
            if (source==Items.CRAFTING_TABLE) {
                check(player.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu,"no crafting menu");
                player.closeContainer();
            }
        }
    }

    static void abilities(ServerLevel level,ServerPlayer player) {
        var body=ConceptRules.self(player);
        var down=ConceptRules.paper("direction:vertical","下","重力");
        check(ConceptRules.apply(body,down)&&down.isEmpty(),"matching direction");
        var cap=SeveredCapabilityProvider.get(player).orElseThrow();
        var flip=cap.getBorrowedActiveSkills().stream().filter(PlayerMeasures::skill).findFirst().orElseThrow();
        check(NativeMobMechanicEngine.castSkillSpec(level,player,flip)&&GravityAxis.state(player)==1,"reverse gravity");
        ConceptKnifeDispatcher.severBorrowedTrait(level,player,player,"active_skill:"+flip);
        check(GravityAxis.state(player)==0,"release gravity");
        var bow=new ItemStack(Items.BOW);
        check(player.getProjectile(bow).isEmpty()&&ConceptRules.apply(body,ArrowRules.innatePaper())
                &&player.getProjectile(bow).is(Items.ARROW),"generate arrow");
        player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SPECTRAL_ARROW));
        check(player.getProjectile(bow).is(Items.SPECTRAL_ARROW),"real arrow precedence");
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        ConceptKnifeDispatcher.severBorrowedTrait(level,player,player,"bio:"+ArrowRules.INNATE);
        check(player.getProjectile(bow).isEmpty(),"removed generation");
        var rain=ConceptRules.paper("process:rain","雨","余时");
        ConceptRules.write(rain).putInt("time",21);
        check(ConceptRules.apply(body,rain),"rain on player");
        PlayerProcesses.tick(player);
        check(PlayerProcesses.remaining(player)==20,"rain clock");
        var remainder=new ProcessCuts().cut(body,"rain");
        check(ConceptRules.data(remainder).getInt("time")==20&&PlayerProcesses.remaining(player)==0,"cut remaining time");
    }
}
