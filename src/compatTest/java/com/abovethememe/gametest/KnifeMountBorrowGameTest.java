package com.abovethememe.gametest;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ArmorInheritance;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.MountArmor;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Exercise the same source across non-mount recipients, without using a physical armor slot. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMountBorrowGameTest {
    private static final String MARK = "mount_qa_origin";
    private static final Item DIAMOND = Items.DIAMOND_HORSE_ARMOR;
    private static final Item IRON = Items.IRON_HORSE_ARMOR;

    private static String id(Item item) {
        return ForgeRegistries.ITEMS.getKey(item).toString();
    }

    private static String key(Item item) { return MountArmor.KEY + id(item); }

    private static void check(Site s, ItemStack sheet, Item item, String marker) {
        var data = sheet.getTag();
        s.h().assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1 && data!=null
                        && key(item).equals(data.getString(TAG_KEY_ID)) && id(item).equals(data.getString(TAG_SOURCE_ITEM_ID))
                        && marker.equals(data.getCompound(TAG_SOURCE_ITEM_NBT).getString(MARK)),
                "Missing or wrong mount armor paper, expected " + marker + " " + data);
    }

    private static ItemStack cut(Site s, Item item, String marker) {
        var nativeArmor = new ItemStack(item);
        nativeArmor.getOrCreateTag().putString(MARK,marker);
        var sheet = s.cut(nativeArmor,key(item));
        s.h().assertTrue(MountArmor.effective(ItemStack.of(nativeArmor.serializeNBT())).isEmpty(),
                "Original armor remained active " + key(item));
        check(s,sheet,item,marker);
        return sheet;
    }

    private static double armor(LivingEntity entity) {
        return entity.getAttributeValue(Attributes.ARMOR);
    }

    private static void expect(Site s, LivingEntity e, double value, String stage) {
        // Consecutive refreshes must never accumulate a second transient bonus.
        for (int i=0;i<2;i++) {
            ArmorInheritance.refresh(e);
            s.h().assertTrue(Math.abs(armor(e)-value)<1e-6,stage + " expected " + value + ", got " + armor(e));
        }
        for (var slot:e.getArmorSlots()) s.h().assertTrue(slot.isEmpty(),"Wrote proxy into a physical armor slot");
    }

    private static void learned(Site s, LivingEntity target, Item which, boolean expected) {
        boolean listed = SeveredCapabilityProvider.get(target)
                .map(cap -> cap.getBorrowedSkillKeys().contains(key(which))).orElse(false);
        s.h().assertTrue(listed==expected,"Unexpected mount armor entry " + key(which) + " on " + target);
    }

    private static void refuse(Site s, LivingEntity target, Item which) {
        var duplicate = cut(s,which,"duplicate");
        var copy = duplicate.copy();
        s.owner().setItemInHand(MAIN_HAND,duplicate);
        duplicate.interactLivingEntity(s.owner(),target,MAIN_HAND);
        s.h().assertTrue(ItemStack.matches(copy,duplicate) && ItemStack.matches(copy,s.owner().getMainHandItem()),
                "Second paper for the same part was consumed " + key(which));
        s.owner().setItemInHand(MAIN_HAND,ItemStack.EMPTY);
    }

    private static ItemStack recover(Site s, LivingEntity target, Item which, String marker) {
        learned(s,target,which,true);
        for (int i=0;i<2;i++)
            ConceptKnifeDispatcher.severBorrowedTrait(s.level(),s.owner(),target,"skill:"+key(which));
        var back = s.recovered();
        check(s,back,which,marker);
        learned(s,target,which,false);
        s.h().assertTrue(MountArmor.take(target,key(which)).isEmpty(),"Recovered the same paper twice");
        return back;
    }

    private static float damage(Site s, LivingEntity entity) {
        entity.invulnerableTime = 0;
        entity.setHealth(entity.getMaxHealth());
        float start = entity.getHealth();
        s.h().assertTrue(entity.hurt(entity.damageSources().cactus(),4) && entity.isAlive() && entity.getHealth()<start,
                "Missing control hit " + entity);
        return start-entity.getHealth();
    }

    @GameTest(template="arena",batch="knife_mount_borrow",timeoutTicks=140)
    public static void onePlateProtectsPlayerThenCowAndOnlyReturnsOnce(GameTestHelper h) {
        arena(h,s -> {
            var player = s.miner();
            double naked = armor(player);
            s.learn(cut(s,DIAMOND,"relay"));
            expect(s,player,naked+11,"Player learned diamond");
            var back = recover(s,player,DIAMOND,"relay");
            expect(s,player,naked,"Player after recovery");

            var cow = h.spawnWithNoFreeWill(EntityType.COW,3,4,5);
            try {
                double initial = armor(cow);
                float bare = damage(s,cow);
                s.owner().setItemInHand(MAIN_HAND,back);
                h.assertTrue(back.interactLivingEntity(s.owner(),cow,MAIN_HAND).consumesAction() && back.isEmpty(),
                        "Could not give the recovered mount armor to a cow");
                s.owner().setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                refuse(s,cow,DIAMOND);
                refuse(s,cow,IRON);
                learned(s,cow,IRON,false);
                expect(s,cow,initial+11,"Cow after duplicate attempts");
                float protectedHit = damage(s,cow);
                h.assertTrue(protectedHit<bare,"Armor did not reduce actual damage");
                recover(s,cow,DIAMOND,"relay");
                expect(s,cow,initial,"Cow after taking back armor");
                float restored = damage(s,cow);
                h.assertTrue(Math.abs(restored-bare)<1e-5,"Lost control damage after cutting armor back");
                AboveTheMemeMod.LOGGER.info("MOUNT_RELAY_PASS player=11 cow=11 duplicates=2 blocked hit={}->{}->{} paper=1",
                        bare,protectedHit,restored);
            } finally {
                cow.discard();
            }
        });
    }

    @GameTest(template="arena",batch="knife_mount_borrow",timeoutTicks=140)
    public static void heldPlateWinsOverLearnedThenPlatform(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            double initial = armor(p);
            s.paste(cut(s,DIAMOND,"floor"));
            expect(s,p,initial+11,"Floor");
            s.learn(cut(s,Items.GOLDEN_HORSE_ARMOR,"body"));
            expect(s,p,initial+7,"Learned over floor");

            var menu = p.inventoryMenu;
            p.getInventory().setItem(0,new ItemStack(Items.BOOK));
            menu.setCarried(cut(s,IRON,"hand"));
            menu.clicked(36,1,ClickType.PICKUP,p);
            var book = p.getMainHandItem();
            h.assertTrue(menu.getCarried().isEmpty() && book.is(Items.BOOK) && MountArmor.effective(book).is(IRON),
                    "Inventory graft did not leave a usable book");
            expect(s,p,initial+5,"Weaker held armor must win");
            check(s,s.cut(book,"ungraft:0"),IRON,"hand");
            expect(s,p,initial+7,"Learned after detaching held source");
            recover(s,p,Items.GOLDEN_HORSE_ARMOR,"body");
            expect(s,p,initial+11,"Floor after taking learned armor");
            check(s,s.take(id(DIAMOND)),DIAMOND,"floor");
            expect(s,p,initial,"All sources recovered");
            AboveTheMemeMod.LOGGER.info("MOUNT_PRIORITY_PASS floor=11 learned=7 held=5 restored=7->11->0 recovered=3");
        });
    }

    @GameTest(template="arena",batch="knife_mount_borrow",timeoutTicks=140)
    public static void minedPlateLeavesOneHostAndOnePaper(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            double initial = armor(p);
            s.paste(cut(s,IRON,"platform"));
            expect(s,p,initial+5,"Standing on iron");
            s.stand(s.floor().west(2));
            expect(s,p,initial,"Off platform");
            s.stand(s.floor());
            expect(s,p,initial+5,"Back on platform");
            p.setItemInHand(MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
            h.assertTrue(p.gameMode.destroyBlock(s.floor()) && s.level().isEmptyBlock(s.floor()),"Mining failed");
            expect(s,p,initial,"No platform");
            var drops = s.level().getEntitiesOfClass(ItemEntity.class,new AABB(s.floor()).inflate(1),e -> !e.isRemoved());
            var loot = drops.stream().map(e -> ItemStack.of(e.getItem().save(new CompoundTag()))).toList();
            drops.forEach(ItemEntity::discard);
            h.assertTrue(loot.size()==1 && loot.stream().anyMatch(i -> i.is(Items.POLISHED_BLACKSTONE_BRICKS)
                            && i.getCount()==1 && MountArmor.has(i)) && s.owner().getInventory().isEmpty()
                            && p.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==0,
                    "Incorrect block or paper drops " + loot);
            var recovered = ConceptItemGrafting.ungraftAt(loot.get(0),0,"mount host");
            check(s,recovered,IRON,"platform");
            s.learn(recovered);
            expect(s,p,initial+5,"Learned from recovered drop");
            recover(s,p,IRON,"platform");
            expect(s,p,initial,"Removed recovered drop");
            AboveTheMemeMod.LOGGER.info("MOUNT_PLATFORM_PASS bonus=5 left=0 returned=5 mined=0 block=1 paper=0 reused=true");
        });
    }

    @GameTest(template="arena",batch="knife_mount_borrow",timeoutTicks=140)
    public static void onlyRidersBenefitAndCuttingWhileAboardRemovesTheArmor(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var owner = s.owner();
            double initial = armor(p);
            var boat = EntityType.BOAT.create(s.level());
            boat.moveTo(p.getX(),p.getY(),p.getZ()+1);
            h.assertTrue(s.level().addFreshEntity(boat),"Boat did not spawn");
            try {
                var paper = cut(s,DIAMOND,"boat");
                owner.setShiftKeyDown(true);
                owner.setItemInHand(MAIN_HAND,paper);
                h.assertTrue(owner.interactOn(boat,MAIN_HAND).consumesAction() && paper.isEmpty()
                        && !owner.isPassenger(),"Boat rejected armor");
                owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                expect(s,p,initial,"Beside boat");
                h.assertTrue(p.startRiding(boat,true),"Cannot board boat");
                expect(s,p,initial+11,"Passenger");
                learned(s,p,DIAMOND,false);
                p.stopRiding();
                expect(s,p,initial,"After dismount");
                h.assertTrue(p.startRiding(boat,true),"Cannot reboard boat");
                expect(s,p,initial+11,"Second ride");
                owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                owner.interactOn(boat,MAIN_HAND);
                owner.interactOn(boat,MAIN_HAND);
                h.assertTrue(boat.isAlive() && p.getVehicle()==boat
                                && owner.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==1,
                        "Missing or duplicated boat armor");
                check(s,owner.getInventory().items.stream().filter(i -> i.is(ModItems.JSON_TRAIT_PAPER.get()))
                        .findFirst().orElseThrow(),DIAMOND,"boat");
                expect(s,p,initial,"After cutting back from occupied boat");
                AboveTheMemeMod.LOGGER.info("MOUNT_BOAT_PASS riding=11 dismounted=0 remounted=11 after_cut=0 recovered=1");
            } finally {
                if (p.getVehicle()==boat) p.stopRiding();
                boat.discard();
            }
        });
    }

    private static Item iaf(String path) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse("iceandfire:"+path));
        if (item==null || item==Items.AIR) throw new AssertionError("Missing Ice and Fire armor " + path);
        return item;
    }

    @GameTest(template="arena",batch="knife_mount_borrow",timeoutTicks=140)
    public static void differentSpeciesShareBodySlotButDragonHeadAndTailRemainIndependent(GameTestHelper h) {
        if (!ModList.get().isLoaded("iceandfire")) {
            h.succeed();
            return;
        }
        arena(h,s -> {
            var p = s.miner();
            double initial = armor(p);
            var body = iaf("iron_hippogryph_armor");
            var head = iaf("dragonarmor_diamond_head");
            var tail = iaf("dragonarmor_copper_tail");
            s.learn(cut(s,body,"hippogryph"));
            expect(s,p,initial+10,"Iron hippogryph armor");
            s.learn(cut(s,head,"dragon_head"));
            expect(s,p,initial+15,"Diamond dragon head");
            s.learn(cut(s,tail,"dragon_tail"));
            expect(s,p,initial+16.5,"Fractional copper tail");
            refuse(s,p,DIAMOND);
            refuse(s,p,iaf("dragonarmor_diamond_body"));
            expect(s,p,initial+16.5,"Conflicting body armor rejected");
            recover(s,p,head,"dragon_head");
            expect(s,p,initial+11.5,"Only head removed");
            recover(s,p,body,"hippogryph");
            expect(s,p,initial+1.5,"Tail alone");
            recover(s,p,tail,"dragon_tail");
            expect(s,p,initial,"All three parts cut back");
            AboveTheMemeMod.LOGGER.info("MOUNT_SPECIES_PASS hippogryph=10 head=5 tail=1.5 total=16.5 conflict=horse+dragon recovered=3");
        });
    }
}
