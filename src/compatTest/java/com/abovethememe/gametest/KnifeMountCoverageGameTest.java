package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMountCoverageGameTest {
    private static final String IAF="com.github.alexthe666.iceandfire.";
    private static final Path REPORT=Path.of("knife-mount-coverage.tsv");
    private static final String[] PARTS={"head","neck","body","tail"};
    private static void check(boolean value,String why) { if (!value) throw new AssertionError(why); }
    private static ItemStack saved(ItemStack item) { return ItemStack.of(item.serializeNBT()); }

    private record Result(double armor,String skin,ItemStack retrieved) {}
    private record TestMenu(LivingEntity mount,AbstractContainerMenu menu,int slot,FakePlayer user,Container physical) {
        static TestMenu create(FakePlayer player,String family,int index) throws Exception {
            var level=player.serverLevel();
            if (family.equals("horse")) {
                Horse horse=EntityType.HORSE.create(level);
                horse.setTamed(true);
                var field=AbstractHorse.class.getDeclaredField("inventory");
                field.setAccessible(true);
                var inv=(Container)field.get(horse);
                return new TestMenu(horse,new HorseInventoryMenu(1,player.getInventory(),inv,horse),1,player,inv);
            }
            boolean dragon=family.equals("dragon");
            String name=dragon?"Dragon":"Hippogryph";
            var type=ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse(dragon?"iceandfire:fire_dragon":"iceandfire:hippogryph"));
            var animal=(LivingEntity)type.create(level);
            Class<?> species=Class.forName(IAF+"entity.Entity"+(dragon?"DragonBase":"Hippogryph"));
            var inv=(Container)species.getField(family+"Inventory").get(animal);
            var menu=(AbstractContainerMenu)Class.forName(IAF+"inventory.Container"+name)
                    .getConstructor(int.class,Container.class,Inventory.class,species)
                    .newInstance(1,inv,player.getInventory(),animal);
            return new TestMenu(animal,menu,dragon ? 1+index : 2,player,inv);
        }
        void disabled(ItemStack item) {
            check(!menu.getSlot(slot).mayPlace(item),"cut_source_accepted");
            menu.setCarried(item.copy());
            menu.clicked(slot,0,ClickType.PICKUP,user);
            check(menu.getSlot(slot).getItem().isEmpty() && ItemStack.matches(menu.getCarried(),item),"cut_source_moved");
            menu.setCarried(ItemStack.EMPTY);
        }
        void update() {
            if (mount instanceof Horse horse) {
                horse.setNoAi(true);
                horse.setNoGravity(true);
                horse.tick();
            }
            ArmorInheritance.refresh(mount);
        }
        double value() { return mount.getAttributeValue(Attributes.ARMOR); }
        String skin(ItemStack host) throws Exception {
            if (mount instanceof Horse horse) {
                check(horse.isArmor(host) && ItemStack.matches(horse.getArmor(),host),"unmirrored_horse");
                return ((HorseArmorItem)MountArmor.effective(horse.getArmor()).getItem()).getTexture().toString();
            }
            if (slot==2 && mount.getClass().getName().endsWith("EntityHippogryph")) {
                int armor=(int)mount.getClass().getMethod("getArmor").invoke(mount);
                check(armor>0,"no_hippogryph_skin");
                return "hippogryph/"+armor;
            }
            var cls=mount.getClass();
            int ordinal=(int)cls.getMethod("getArmorOrdinal",ItemStack.class).invoke(mount,host);
            check(ordinal>0,"no_dragon_skin");
            return cls.getField("armorResLoc").get(mount)+"/"+ordinal;
        }
        Result wear(ItemStack host) throws Exception {
            var expected=host.copy();
            var target=menu.getSlot(slot);
            check(target.mayPlace(host),"wrong_slot");
            if (mount.getClass().getName().endsWith("EntityFireDragon")) {
                for (int i=1;i<=4;i++) check(menu.getSlot(i).mayPlace(host)==(slot==i),"cross_slot");
            }
            update();
            double initial=value();
            menu.setCarried(host);
            menu.clicked(slot,0,ClickType.PICKUP,user);
            check(menu.getCarried().isEmpty() && ItemStack.matches(expected,physical.getItem(slot)),"equip");
            update();
            var actual=physical.getItem(slot);
            String appearance=skin(actual);
            double diff=value()-initial;
            check(Double.isFinite(diff) && !appearance.isBlank(),"invalid_values");
            // Spore initializes its 'agent' tag lazily during the first attribute read.
            // Compare the returned item to the actual equipped snapshot, then compare
            // the complete, post-equipment source state across both paths.
            var worn=actual.copy();
            check(ItemStack.isSameItem(expected,worn) && expected.getCount()==worn.getCount(),"changed_carrier");
            menu.clicked(slot,0,ClickType.PICKUP,user);
            var retrieved=menu.getCarried();
            check(physical.getItem(slot).isEmpty() && ItemStack.matches(worn,retrieved),"retrieval_"+worn.serializeNBT()+"_"+retrieved.serializeNBT());
            menu.setCarried(ItemStack.EMPTY);
            update();
            check(Math.abs(value()-initial)<1.e-6,"residual_armor_"+initial+"_"+value());
            return new Result(diff,appearance,retrieved);
        }
    }

    private static final class Row {
        final ResourceLocation id;
        final Item item;
        String family="",slot="",reason="",status="NOT_MOUNT";
        int index=-1,passed;
        Result original,after;
        Row(ResourceLocation id) {
            this.id=id; item=ForgeRegistries.ITEMS.getValue(id);
        }
        void accept(FakePlayer player) {
            try {
                if (item instanceof HorseArmorItem) family="horse";
                else if (item.getClass().getName().equals(IAF+"item.ItemDragonArmor")) {
                    family="dragon";
                    index=item.getClass().getField("dragonSlot").getInt(item);
                } else if (id.getNamespace().equals("iceandfire") && id.getPath().endsWith("_hippogryph_armor")) family="hippogryph";
                else return;
                slot=index<0?"body":PARTS[index];
                var station=TestMenu.create(player,family,index);
                var donor=new ItemStack(item);
                original=station.wear(donor.copy());
                var key=MountArmor.KEY+id;
                var entry=ItemMechanicInspector.collectItemEntries(donor).stream()
                        .filter(e->!e.severed() && e.kind()==KIND_ITEM_SPECIAL && e.keyId().equals(key)).findFirst().orElseThrow();
                var sheet=ItemMechanicInspector.severItemTrait(donor,entry.kind(),entry.traitBit(),key);
                check(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1 && MountArmor.cut(donor),"cut");
                check(ItemMechanicInspector.severItemTrait(donor,entry.kind(),entry.traitBit(),key).isEmpty(),"duplicate_cut");
                passed++;
                station.disabled(saved(donor));
                passed++;
                var host=new ItemStack(Items.STICK);
                check(ConceptItemGrafting.graftTraitOntoItem(host,saved(sheet)) && host.getMaxStackSize()==1,"graft");
                check(!ConceptItemGrafting.graftTraitOntoItem(host,saved(sheet)),"double_graft");
                passed++;
                host=saved(host);
                check(MountArmor.effective(host).is(item),"reload");
                passed++;
                after=station.wear(host);
                check(original.skin.equals(after.skin) && original.armor==after.armor,"changed_armor_or_skin");
                check(after.retrieved.is(Items.STICK) && after.retrieved.getCount()==1,"wrong_host");
                var projected=MountArmor.effective(after.retrieved);
                check(ItemStack.matches(original.retrieved,projected),"native_state_"+original.retrieved.serializeNBT()+"_vs_"+projected.serializeNBT());
                var returned=ItemMechanicInspector.severItemTrait(after.retrieved,KIND_ITEM_SPECIAL,0,"ungraft:0");
                check(ItemStack.matches(sheet,returned) && !MountArmor.has(after.retrieved)
                        && !station.menu.getSlot(station.slot).mayPlace(after.retrieved),"cutback");
                check(ConceptItemGrafting.graftTraitOntoItem(donor,saved(returned))
                    && !MountArmor.cut(donor) && !MountArmor.has(donor),"origin_restore");
                passed++;
                check(ItemMechanicInspector.severItemTrait(after.retrieved,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),"duplicate_return");
                passed++;
                status="PASS";
            } catch (Exception | LinkageError | AssertionError e) {
                status="ERROR";
                reason=(e+" "+Objects.toString(e.getCause(),"")).replaceAll("[\\t\\n\\r]"," ").trim();
                AboveTheMemeMod.LOGGER.error("Mount coverage failed for {} stage {}",id,passed,e);
            }
        }
        String bit(int n) { return passed>=n?"1":"0"; }
        String detail() {
            return String.join("\t",id.getNamespace(),id.toString(),item.getClass().getName(),family,slot,
                    family.isEmpty()?"0":"1",bit(1),bit(2),bit(3),bit(4),original==null?"":""+original.armor,
                    after==null?"":""+after.armor,original==null?"":original.skin,after==null?"":after.skin,
                    bit(5),bit(6),status,reason);
        }
    }
    @GameTest(template="arena",batch="knife_mount_priority",timeoutTicks=100)
    public static void realMountSlotDisplacesAndRestoresTheBorrowedPiece(GameTestHelper h) throws Exception {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"[MountSlot]"));
        player.setGameMode(GameType.SURVIVAL);
        int compared=0;
        for (String source:List.of("minecraft:diamond_horse_armor","iceandfire:dragonarmor_diamond_body","iceandfire:diamond_hippogryph_armor")) {
            var id=ResourceLocation.tryParse(source);
            if (!ForgeRegistries.ITEMS.containsKey(id)) continue;
            var family=source.contains("hippogryph")?"hippogryph":source.contains("dragon")?"dragon":"horse";
            var station=TestMenu.create(player,family,2);
            var stack=new ItemStack(ForgeRegistries.ITEMS.getValue(id));
            var sample=station.wear(stack.copy());
            var entity=station.mount;
            double initial=station.value();
            String key=MountArmor.KEY+"minecraft:iron_horse_armor";
            var sheet=ItemMechanicInspector.severItemTrait(new ItemStack(Items.IRON_HORSE_ARMOR),KIND_ITEM_SPECIAL,0,key);
            check(PlayerUniversalTraitHandler.applyItemTraitToEntity(h.getLevel(),entity,sheet)!=null,"learn_"+source);
            station.update();
            check(station.value()==initial+5,"learned_"+source);
            var menu=station.menu;
            menu.setCarried(stack.copy());
            menu.clicked(station.slot,0,ClickType.PICKUP,player);
            station.update();
            check(menu.getCarried().isEmpty() && station.value()==initial+sample.armor,"duplicated_"+source+"_"+station.value());
            menu.clicked(station.slot,0,ClickType.PICKUP,player);
            station.update();
            check(station.value()==initial+5,"lost_borrowed_"+source);
            check(!MountArmor.take(entity,key).isEmpty() && station.value()==initial,"not_removed_"+source);
            compared++;
        }
        AboveTheMemeMod.LOGGER.info("MOUNT_NATIVE_SLOT_PASS species={} borrowed=5 real_first=true restored=5 removed=0",compared);
        h.succeed();
    }
    @GameTest(template="arena",batch="knife_mount_census",timeoutTicks=800)
    public static void compareEveryMountItemInItsOriginalMenu(GameTestHelper h) throws Exception {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"[MountTest]"));
        player.setGameMode(GameType.SURVIVAL);
        var ids=ForgeRegistries.ITEMS.getEntries().stream().filter(e->e.getValue()!=Items.AIR)
                .map(e->e.getKey().location()).filter(id->!id.getNamespace().equals("minecraft")
                        && !id.getNamespace().equals(AboveTheMemeMod.MOD_ID)).sorted().toList();
        var lines=new ArrayList<String>();
        var errors=new ArrayList<String>();
        var counts=new TreeMap<String,Integer>();
        lines.add("namespace\titem\titem_class\tfamily\tslot\tcandidate\tsevered\toriginal_disabled\tgrafted\treloaded\tnative_armor\tgrafted_armor\tnative_skin\tgrafted_skin\treturned\tno_duplicate_return\tstatus\treason");
        for (var armor:List.of(Items.DIAMOND_HORSE_ARMOR,Items.IRON_HORSE_ARMOR,Items.GOLDEN_HORSE_ARMOR,Items.LEATHER_HORSE_ARMOR)) {
            var row=new Row(ForgeRegistries.ITEMS.getKey(armor));
            row.accept(player);
            if (!"PASS".equals(row.status)) errors.add(row.id+" "+row.reason);
        }
        for (var id:ids) {
            var row=new Row(id);
            row.accept(player);
            lines.add(row.detail());
            if ("ERROR".equals(row.status)) errors.add(row.id+" "+row.reason);
            if ("PASS".equals(row.status)) counts.merge(row.family,1,Integer::sum);
        }
        Files.write(REPORT,lines);
        AboveTheMemeMod.LOGGER.info("MOUNT_COVERAGE scanned={} vanilla=4 passed={} errors={} report={}",ids.size(),counts,errors.size(),REPORT.toAbsolutePath());
        h.assertTrue(errors.isEmpty(),errors.isEmpty()?"ok":errors.get(0));
        h.succeed();
    }
}

