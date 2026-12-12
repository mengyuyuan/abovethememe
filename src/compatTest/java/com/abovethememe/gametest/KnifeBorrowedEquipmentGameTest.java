package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BorrowedEquipment;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.network.FriendlyByteBuf;
import io.netty.buffer.Unpooled;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeBorrowedEquipmentGameTest {
    @GameTest(template="arena",batch="knife_gear_scope")
    public static void stackAccessorsAndWritesRemainLocalDuringErrors(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(),"GearScope"));
        var second = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(),"GearControl"));
        var mob = EntityType.ZOMBIE.create(h.getLevel());
        var real = new ItemStack(Items.IRON_PICKAXE);
        var head = new ItemStack(Items.DIAMOND_HELMET);
        var hand = new ItemStack(Items.WOODEN_AXE);
        var loan = new ItemStack(Items.CARROT,3);
        var inventory = player.getInventory();
        inventory.selected = 4;
        player.setItemInHand(InteractionHand.MAIN_HAND,real);
        player.setItemSlot(EquipmentSlot.HEAD,head);
        second.getInventory().selected=4;
        second.setItemInHand(InteractionHand.MAIN_HAND,hand);
        mob.setItemInHand(InteractionHand.OFF_HAND,hand);
        try (var outer = BorrowedEquipment.open(player,4,loan)) {
            h.assertTrue(player.getMainHandItem()==loan && inventory.getSelected()==loan && inventory.getItem(4)==loan
                    && second.getMainHandItem()==hand && player.getItemBySlot(EquipmentSlot.HEAD)==head,
                    "A callback saw another player's equipment or the wrong result");
            var removed = inventory.removeItem(4,1);
            h.assertTrue(removed.is(Items.CARROT) && outer.result().getCount()==2 && inventory.items.get(4)==real,
                    "A virtual stack split touched actual gear");
            var inner = new ItemStack(Items.LEATHER_HELMET);
            try (var helmet = BorrowedEquipment.open(player,39,inner)) {
                h.assertTrue(inventory.getArmor(3)==inner && inventory.getItem(39)==inner
                                && player.getItemBySlot(EquipmentSlot.HEAD)==inner,"Missing virtual armor");
                player.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
                h.assertTrue(helmet.result().isEmpty() && inventory.armor.get(3)==head,"Helmet was overwritten");
                throw new IllegalStateException("intentional callback failure");
            } catch (IllegalStateException expected) {
                h.assertTrue("intentional callback failure".equals(expected.getMessage()),"Wrong callback failure");
            }
            h.assertTrue(player.getMainHandItem()==loan && player.getItemBySlot(EquipmentSlot.HEAD)==head,
                    "Failure leaked its view");
            var next = new ItemStack(Items.BOWL);
            inventory.setItem(4,next);
            h.assertTrue(outer.result()==next && inventory.removeItemNoUpdate(4)==next && outer.result().isEmpty(),
                    "Virtual replacement or remove was lost");
        }
        try (var offhand=BorrowedEquipment.open(player,40,loan)) {
            h.assertTrue(inventory.getItem(40)==loan && player.getOffhandItem()==loan
                    && inventory.getItem(0)!=loan && player.getMainHandItem()==real,"Slot 40 was aliased to slot 0");
        }
        try (var view=BorrowedEquipment.open(mob,40,loan)) {
            h.assertTrue(mob.getOffhandItem()==loan,"Mob did not see offhand");
            mob.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            h.assertTrue(view.result().isEmpty(),"Mob could not consume its loan");
        }
        h.assertTrue(player.getMainHandItem()==real && inventory.getSelected()==real && real.getDamageValue()==0
                && player.getItemBySlot(EquipmentSlot.HEAD)==head && mob.getOffhandItem()==hand,
                "Equipment was changed by a temporary callback");
        mob.discard();
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_gear_scope")
    public static void largeMenusPreserveLastItemAndCutIdentity(GameTestHelper h) {
        var list = new java.util.ArrayList<OpenTraitSeverScreenPacket.TraitEntry>();
        for (int i=0; i<512; ++i) {
            list.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT,i,
                    "block_ability:"+UUID.randomUUID(),"[物品特性] 九头蛇心脏","站上借用 · 随身被动",false,"iceandfire:hydra_heart"));
        }
        var msg = new OpenTraitSeverScreenPacket(15,"test","minecraft",10,20,0,0,list);
        var payload = new FriendlyByteBuf(Unpooled.buffer());
        try {
            OpenTraitSeverScreenPacket.encode(msg,payload);
            var decoded = OpenTraitSeverScreenPacket.decode(payload);
            h.assertTrue(list.equals(decoded.entries()) && !payload.isReadable(),
                    "A late borrowed item, action ID or icon was lost during screen sync");
        } finally { payload.release(); }
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_gear_scope")
    public static void learnedArmorHasNoEquipActionOrDuplicatedItem(GameTestHelper h) {
        var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(),"ArmorOwner"));
        String id = "iceandfire:blindfold";
        var source = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id)));
        var entry = ItemMechanicInspector.collectItemEntries(source).stream()
                .filter(row -> ("item_power:"+id).equals(row.keyId())).findFirst().orElseThrow();
        var paper = ItemMechanicInspector.severItemTrait(source,entry.kind(),entry.traitBit(),entry.keyId());
        var armor = new ItemStack(Items.IRON_HELMET);
        p.setItemSlot(EquipmentSlot.HEAD,armor);
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(),p,paper)!=null
                && NativeMobMechanicEngine.collectAllAvailableActiveSkills(p).stream()
                .noneMatch(s -> s.startsWith("item_power_cast|"+id+"|")), "Equipment-only action was offered as a cast");
        h.assertTrue(!NativeMobMechanicEngine.castSkillFromHost(h.getLevel(),p,null,"item_power_cast|"+id+"|test")
                && p.getItemBySlot(EquipmentSlot.HEAD)==armor && p.getMainHandItem().isEmpty(),
                "Default equip action replaced or materialized armor");
        h.succeed();
    }
}
