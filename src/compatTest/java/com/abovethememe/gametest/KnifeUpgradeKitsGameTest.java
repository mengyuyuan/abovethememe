package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeUpgradeKitsGameTest {
    private static final String[] COMMANDS={
        "/give @s chest{BlockEntityTag:{Items:[{Slot:0b,id:\"sentry_armor_trim_smithing_template\",Count:1b},{Slot:1b,id:\"feather\",Count:1b},{Slot:2b,id:\"netherite_chestplate\",Count:1b},{Slot:3b,id:\"diamond\",Count:1b},{Slot:4b,id:\"smithing_table\",Count:1b}]}}",
        "/give @s chest{BlockEntityTag:{Items:[{Slot:0b,id:\"cataclysm:ignitium_upgrade_smithing_template\",Count:1b},{Slot:1b,id:\"apple\",Count:1b},{Slot:2b,id:\"netherite_chestplate\",Count:1b},{Slot:3b,id:\"cataclysm:ignitium_ingot\",Count:1b}]}}",
        "/give @s chest{BlockEntityTag:{Items:[{Slot:0b,id:\"ironfurnaces:iron_furnace\",Count:1b},{Slot:1b,id:\"ironfurnaces:augment_smoking\",Count:1b},{Slot:2b,id:\"stick\",Count:1b},{Slot:3b,id:\"beef\",Count:8b},{Slot:4b,id:\"coal\",Count:1b}]}}",
        "/give @s chest{BlockEntityTag:{Items:[{Slot:0b,id:\"constructionwand:diamond_wand\",Count:1b},{Slot:1b,id:\"constructionwand:core_angel\",Count:1b},{Slot:2b,id:\"water_bucket\",Count:1b},{Slot:3b,id:\"cobblestone\",Count:32b}]}}",
        "/give @s chest{BlockEntityTag:{Items:[{Slot:0b,id:\"constructionwand:diamond_wand\",Count:1b},{Slot:1b,id:\"constructionwand:core_destruction\",Count:1b},{Slot:2b,id:\"oak_planks\",Count:1b},{Slot:3b,id:\"stone\",Count:9b}]}}",
        "/give @s chest{BlockEntityTag:{Items:[{Slot:0b,id:\"cow_spawn_egg\",Count:1b},{Slot:1b,id:\"netherite_upgrade_smithing_template\",Count:1b},{Slot:2b,id:\"apple\",Count:1b},{Slot:3b,id:\"oak_boat\",Count:1b},{Slot:4b,id:\"cobblestone\",Count:1b}]}}"
    };

    @GameTest(template="arena",batch="knife_upgrade_starter",timeoutTicks=120)
    public static void guideStarterChestsResolveIntoUsableItems(GameTestHelper h) {
        KnifeBorrowedToolGameTest.arena(h,s->{
            var player=s.miner();
            var source=player.createCommandSourceStack().withPermission(2).withSuppressedOutput();
            var commands=s.level().getServer().getCommands();
            for (String cmd:COMMANDS) {
                player.getInventory().clearContent();
                h.assertTrue(cmd.length()<=256 && commands.performPrefixedCommand(source,cmd)==1,"Starter command failed "+cmd);
                var chest=player.getInventory().items.stream().filter(st->st.is(Items.CHEST)).findFirst().orElseThrow();
                var data=BlockItem.getBlockEntityData(chest);
                h.assertTrue(data!=null,"No starter data");
                var stacks=NonNullList.withSize(27,ItemStack.EMPTY);
                ContainerHelper.loadAllItems(data,stacks);
                var expected=data.getList("Items",10);
                for (int i=0;i<expected.size();i++) {
                    var row=expected.getCompound(i);
                    var stack=stacks.get(i);
                    h.assertTrue(!stack.isEmpty() && stack.getCount()==row.getInt("Count")
                            && ForgeRegistries.ITEMS.getKey(stack.getItem()).equals(net.minecraft.resources.ResourceLocation.tryParse(row.getString("id"))),
                            "Missing starter item "+row);
                }
            }
            AboveTheMemeMod.LOGGER.info("UPGRADE_KITS_PASS commands={} slots=27",COMMANDS.length);
        });
    }
}
