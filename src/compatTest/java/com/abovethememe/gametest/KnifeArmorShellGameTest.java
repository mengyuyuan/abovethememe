package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ArmorShell;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;
import java.util.function.Consumer;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.entity.EquipmentSlot.*;

/** Compare a real armor slot with the same piece moved via inspection, paper and survival inventory. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeArmorShellGameTest {
    private static final String CHEST_ID = "minecraft:diamond_chestplate";
    private static final String OTHER_ID = "minecraft:iron_chestplate";
    private static final String BOOTS_ID = "minecraft:netherite_boots";
    private static final String PREFIX = "armor_shell:";
    private static final int SLOT = 11;

    private static final class Wearer extends FakePlayer {
        Wearer(ServerLevel level) {
            super(level,new GameProfile(UUID.randomUUID(),"ArmorQA"));
            setGameMode(GameType.SURVIVAL);
            // FakePlayer.tick() is inert and never counts down the initial 60 ticks of immunity.
            try {
                var spawn = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
                spawn.setAccessible(true);
                spawn.setInt(this,0);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }
    }

    private static void run(GameTestHelper h, Consumer<Site> scenario) {
        arena(h,base -> {
            var s = new Site(h,base.level(),base.floor(),base.target(),base.owner(),new Wearer(base.level()));
            s.stand(s.floor());
            update(s.miner());
            scenario.accept(s);
        });
    }

    private static void update(LivingEntity entity) {
        for (int i=0;i<2;i++) {
            ++entity.tickCount;
            if (entity instanceof ServerPlayer player) player.doTick();
            else entity.tick();
        }
    }

    private static void equip(ServerPlayer player, EquipmentSlot slot, ItemStack stack) {
        player.setItemSlot(slot,stack);
        update(player);
    }

    private static ItemStack saved(ItemStack stack) {
        return ItemStack.of(stack.serializeNBT());
    }

    private static ItemStack cut(Site s, ItemStack donor, String key) {
        var row = ItemMechanicInspector.collectItemEntries(donor).stream()
                .filter(e -> !e.severed() && e.kind()==KIND_ITEM_SPECIAL && key.equals(e.keyId())).findFirst()
                .orElseThrow(() -> new AssertionError("Missing armor menu entry " + key + " on " + donor));
        var maker = s.owner();
        var inv = maker.getInventory();
        inv.setItem(0,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        inv.setItem(SLOT,donor);
        var request = new SeverTraitRequestPacket(OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT,100000+SLOT,
                BlockPos.ZERO,row.kind(),row.traitBit(),key,0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(maker,request);
        ConceptKnifeDispatcher.handleTraitSeverRequest(maker,request);
        var sheet = inv.removeItemNoUpdate(1);
        s.h().assertTrue(inv.removeItemNoUpdate(SLOT)==donor && donor.getCount()==1
                        && inv.removeItemNoUpdate(0).is(ModItems.CONCEPT_KNIFE.get()) && inv.isEmpty()
                        && sheet.getCount()==1 && sheet.getItem() instanceof JsonTraitPaperItem,
                "Menu replay lost a host or did not yield exactly one paper " + key + " " + sheet);
        return saved(sheet);
    }

    private static ItemStack attach(Site s, Item host, ItemStack paper) {
        var maker = s.owner();
        maker.getInventory().setItem(SLOT,new ItemStack(host));
        var menu = maker.inventoryMenu;
        menu.setCarried(paper);
        menu.clicked(SLOT,1,ClickType.PICKUP,maker);
        var loaded = saved(maker.getInventory().removeItemNoUpdate(SLOT));
        s.h().assertTrue(paper.isEmpty() && menu.getCarried().isEmpty() && ConceptItemGrafting.hasAnyGraft(loaded)
                        && loaded.getCount()==1 && loaded.is(host),"Armor paper rejected on " + host);
        return loaded;
    }

    private static ItemStack graft(Site s, String id, Item host) {
        return attach(s,host,cut(s,tool(id,11),PREFIX+id));
    }

    private static void wear(Site s, ItemStack carrier, String id, int expected) {
        var copy = ArmorShell.preview(carrier);
        s.h().assertTrue(copy.is(tool(id,0).getItem()) && copy.getCount()==1 && copy.getDamageValue()==expected,
                "Expected " + id + " damage=" + expected + " on " + carrier + " got " + copy + " " + copy.getTag());
        copy.setDamageValue(1);
        s.h().assertTrue(ArmorShell.preview(carrier).getDamageValue()==expected,"Preview leaked a live armor reference");
    }

    private record Defense(double armor, double toughness, double knockback) {
        static Defense of(LivingEntity e) {
            return new Defense(e.getAttributeValue(Attributes.ARMOR),e.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
                    e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        }

        void check(Site s, LivingEntity e, String stage) {
            var actual = of(e);
            s.h().assertTrue(equals(actual),stage + " expected " + this + " got " + actual);
        }
    }

    private static float hurt(Site s, LivingEntity entity, boolean magic) {
        entity.invulnerableTime = 0;
        entity.setHealth(entity.getMaxHealth());
        float start = entity.getHealth();
        // The 1.20.1 generic source also bypasses armor. Cactus exercises ordinary non-fire wear.
        var source = magic ? entity.damageSources().magic() : entity.damageSources().cactus();
        s.h().assertTrue(source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)==magic,
                "Unexpected armor bypass tag for " + source);
        s.h().assertTrue(entity.hurt(source,8) && entity.isAlive() && entity.getHealth()<start,
                "No measurable damage to " + entity + " from " + source);
        return start-entity.getHealth();
    }

    private static void damage(Site s, LivingEntity e, float expected) {
        float actual = hurt(s,e,false);
        s.h().assertTrue(Math.abs(actual-expected)<.0001f,"Expected damage " + expected + " got " + actual);
    }

    private static void compare(GameTestHelper h, String id) {
        var mod = id.substring(0,id.indexOf(':'));
        if (!"minecraft".equals(mod) && !ModList.get().isLoaded(mod)) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=armor_shell missing={}",mod);
            h.succeed();
            return;
        }
        run(h,s -> {
            var p = s.miner();
            var naked = Defense.of(p);
            float bare = hurt(s,p,false);
            var donor = tool(id,11);
            var original = donor.copy();
            equip(p,CHEST,original);
            var full = Defense.of(p);
            float reduced = hurt(s,p,false);
            h.assertTrue(full.armor()>naked.armor() && reduced<bare && original.getDamageValue()==13,
                    "Native armor control failed " + id + " " + full + " damage=" + reduced + " wear=" + original.getDamageValue());
            equip(p,CHEST,ItemStack.EMPTY);
            var paper = cut(s,donor,PREFIX+id);
            s.wear(paper,id,11,11);
            equip(p,CHEST,saved(donor));
            naked.check(s,p,"Severed original " + id);
            damage(s,p,bare);
            h.assertTrue(p.getItemBySlot(CHEST).getDamageValue()==11,"Severed original still wore down " + id);
            equip(p,CHEST,ItemStack.EMPTY);

            var stick = attach(s,Items.STICK,paper);
            equip(p,MAINHAND,stick);
            full.check(s,p,"Grafted " + id);
            wear(s,stick,id,11);
            damage(s,p,reduced);
            wear(s,stick,id,13);
            h.assertTrue(p.getItemBySlot(CHEST).isEmpty() && p.getMainHandItem()==stick && stick.is(Items.STICK),
                    "Borrowing replaced a real item " + id);
            equip(p,MAINHAND,ItemStack.EMPTY);
            naked.check(s,p,"Unequipped " + id);
            var returned = cut(s,stick,"ungraft:0");
            s.wear(returned,id,11,13);
            h.assertTrue(ArmorShell.preview(stick).isEmpty() && !ConceptItemGrafting.hasAnyGraft(stick),
                    "Removed armor still on stick");
            var apple = attach(s,Items.APPLE,returned);
            equip(p,OFFHAND,apple);
            full.check(s,p,"Reinstalled " + id);
            damage(s,p,reduced);
            wear(s,apple,id,15);
            AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_NATIVE_PASS id={} defense={} damage={}/{} wear=11->13->15",id,full,bare,reduced);
        });
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void diamondShellRetainsWearAcrossHands(GameTestHelper h) {
        compare(h,CHEST_ID);
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void alexsMobsShellMatchesOriginal(GameTestHelper h) {
        compare(h,"alexsmobs:crocodile_chestplate");
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void iceAndFireShellMatchesOriginal(GameTestHelper h) {
        compare(h,"iceandfire:armor_red_chestplate");
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void realChestThenMainThenOffhandOnlyOneWearerPerSlot(GameTestHelper h) {
        run(h,s -> {
            var p = s.miner();
            var chest = new ItemStack(Items.LEATHER_CHESTPLATE);
            equip(p,CHEST,chest);
            var leather = Defense.of(p);
            float leatherLoss = hurt(s,p,false);
            equip(p,CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
            var diamond = Defense.of(p);
            float diamondLoss = hurt(s,p,false);
            equip(p,CHEST,new ItemStack(Items.IRON_CHESTPLATE));
            var iron = Defense.of(p);
            float ironLoss = hurt(s,p,false);
            var main = graft(s,CHEST_ID,Items.STICK);
            var other = graft(s,OTHER_ID,Items.APPLE);
            equip(p,CHEST,chest);
            equip(p,OFFHAND,other);
            equip(p,MAINHAND,main);
            leather.check(s,p,"Physical chest must win");
            damage(s,p,leatherLoss);
            h.assertTrue(p.getItemBySlot(CHEST)==chest && chest.getDamageValue()==4,"Real armor replaced or wear incorrect");
            wear(s,main,CHEST_ID,11);
            wear(s,other,OTHER_ID,11);
            equip(p,CHEST,ItemStack.EMPTY);
            diamond.check(s,p,"Main hand must win");
            damage(s,p,diamondLoss);
            wear(s,main,CHEST_ID,13);
            wear(s,other,OTHER_ID,11);
            equip(p,MAINHAND,ItemStack.EMPTY);
            iron.check(s,p,"Offhand did not take over");
            damage(s,p,ironLoss);
            wear(s,main,CHEST_ID,13);
            wear(s,other,OTHER_ID,13);
            AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_PRIORITY_PASS real=leather main=diamond off=iron");
        });
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void breakingRealChestDoesNotChargeBackupForSameHit(GameTestHelper h) {
        run(h,s -> {
            var p = s.miner();
            var chest = new ItemStack(Items.LEATHER_CHESTPLATE);
            chest.setDamageValue(chest.getMaxDamage()-1);
            equip(p,CHEST,chest.copy());
            float leatherLoss = hurt(s,p,false);
            h.assertTrue(p.getItemBySlot(CHEST).isEmpty(),"Control leather armor did not break");
            equip(p,CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
            var diamond = Defense.of(p);
            float diamondLoss = hurt(s,p,false);

            var backup = graft(s,CHEST_ID,Items.STICK);
            equip(p,CHEST,chest);
            equip(p,MAINHAND,backup);
            damage(s,p,leatherLoss);
            h.assertTrue(p.getItemBySlot(CHEST).isEmpty(),"Backup prevented the real chest from breaking");
            wear(s,backup,CHEST_ID,11);
            update(p);
            diamond.check(s,p,"Backup after real chest broke");
            damage(s,p,diamondLoss);
            wear(s,backup,CHEST_ID,13);
            AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_HANDOVER_PASS first={} second={}",leatherLoss,diamondLoss);
        });
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void separateSlotsStackButArmorBypassWearsNeither(GameTestHelper h) {
        run(h,s -> {
            var p = s.miner();
            float bypass = hurt(s,p,true);
            equip(p,CHEST,tool(CHEST_ID,0));
            equip(p,FEET,tool(BOOTS_ID,0));
            var both = Defense.of(p);
            float reduced = hurt(s,p,false);
            h.assertTrue(both.knockback()>0 && both.toughness()>0 && both.armor()>8,"Invalid two-slot armor control");
            equip(p,CHEST,ItemStack.EMPTY);
            equip(p,FEET,ItemStack.EMPTY);
            var main = graft(s,CHEST_ID,Items.APPLE);
            var boots = graft(s,BOOTS_ID,Items.BOOK);
            equip(p,MAINHAND,main);
            equip(p,OFFHAND,boots);
            both.check(s,p,"Different armor slots");
            h.assertTrue(Math.abs(hurt(s,p,true)-bypass)<.0001f,"Shell reduced magic damage");
            wear(s,main,CHEST_ID,11);
            wear(s,boots,BOOTS_ID,11);
            damage(s,p,reduced);
            wear(s,main,CHEST_ID,13);
            wear(s,boots,BOOTS_ID,13);
            AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_SLOTS_PASS defense={} magic={} cactus={}",both,bypass,reduced);
        });
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void lastPointProtectsOnceAndDoesNotBreakHost(GameTestHelper h) {
        run(h,s -> {
            var p = s.miner();
            var naked = Defense.of(p);
            float bare = hurt(s,p,false);
            var donor = tool(CHEST_ID,0);
            donor.setDamageValue(donor.getMaxDamage()-1);
            equip(p,CHEST,donor.copy());
            var full = Defense.of(p);
            float last = hurt(s,p,false);
            h.assertTrue(last<bare && p.getItemBySlot(CHEST).isEmpty(),"Real last-use control failed");
            update(p);
            var host = attach(s,Items.APPLE,cut(s,donor,PREFIX+CHEST_ID));
            equip(p,MAINHAND,host);
            full.check(s,p,"Last point");
            damage(s,p,last);
            update(p);
            naked.check(s,p,"Broken shell");
            h.assertTrue(p.getMainHandItem()==host && host.is(Items.APPLE) && host.getCount()==1
                            && ArmorShell.preview(host).isEmpty() && !ConceptItemGrafting.hasAnyGraft(host)
                            && ItemMechanicInspector.severItemTrait(host,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),
                    "Broken shell recoverable or host lost " + host.getTag());
            damage(s,p,bare);
            AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_BREAK_PASS last={} next={}",last,bare);
        });
    }

    private static ItemStack roundTrip(Site s, LivingEntity target, ItemStack sheet,
                                       Defense full, float reduced, int end) {
        var before = Defense.of(target);
        float bare = hurt(s,target,false);
        s.h().assertTrue(PlayerUniversalTraitHandler.applyItemTraitToEntity(s.level(),target,sheet)!=null,
                "Did not learn shell " + target);
        sheet.shrink(1);
        update(target);
        full.check(s,target,"Learned shell");
        s.h().assertTrue(target.getItemBySlot(CHEST).isEmpty(),"Learned armor filled physical slot");
        damage(s,target,reduced);
        for (int i=0;i<2;i++) ConceptKnifeDispatcher.severBorrowedTrait(s.level(),s.owner(),target,"skill:"+PREFIX+CHEST_ID);
        var returned = s.recovered();
        s.wear(returned,CHEST_ID,11,end);
        update(target);
        before.check(s,target,"After cutting from entity");
        damage(s,target,bare);
        return returned;
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void oneShellMovesFromPlayerToCowToGround(GameTestHelper h) {
        run(h,s -> {
            var p = s.miner();
            var naked = Defense.of(p);
            float bare = hurt(s,p,false);
            equip(p,CHEST,tool(CHEST_ID,0));
            var full = Defense.of(p);
            float reduced = hurt(s,p,false);
            equip(p,CHEST,ItemStack.EMPTY);
            var paper = cut(s,tool(CHEST_ID,11),PREFIX+CHEST_ID);
            var afterPlayer = roundTrip(s,p,paper,full,reduced,13);
            var cow = h.spawnWithNoFreeWill(EntityType.COW,3,4,5);
            ItemStack afterCow;
            try {
                afterCow = roundTrip(s,cow,afterPlayer,full,reduced,15);
            } finally {
                cow.discard();
            }
            s.paste(afterCow);
            update(p);
            full.check(s,p,"Standing on shell");
            damage(s,p,reduced);
            s.stand(s.floor().west(2));
            update(p);
            naked.check(s,p,"Left armor platform");
            damage(s,p,bare);
            s.stand(s.floor());
            update(p);
            full.check(s,p,"Returned to platform");
            var returned = s.take(CHEST_ID);
            s.wear(returned,CHEST_ID,11,17);
            update(p);
            naked.check(s,p,"Removed platform power");
            damage(s,p,bare);
            AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_TRANSFER_PASS player=13 cow=15 floor=17");
        });
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void invalidArmorCannotBeInstalledActivatedOrRecovered(GameTestHelper h) {
        run(h,s -> {
            var p = s.miner();
            var naked = Defense.of(p);
            float bare = hurt(s,p,false);
            var donor = tool(CHEST_ID,11);
            var before = donor.copy();
            h.assertTrue(ItemMechanicInspector.severItemTrait(donor,KIND_ITEM_SPECIAL,0,PREFIX+OTHER_ID).isEmpty()
                    && ItemStack.matches(donor,before),"Wrong registry id cut an unrelated piece");
            var sheet = cut(s,donor,PREFIX+CHEST_ID);
            for (int mutation=0;mutation<5;mutation++) {
                var edit = sheet.copy();
                var tag = edit.getOrCreateTag();
                var nbt = tag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT);
                if (mutation==0) tag.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+OTHER_ID);
                if (mutation==1) tag.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,OTHER_ID);
                if (mutation==2) {
                    tag.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+"minecraft:stick");
                    tag.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,"minecraft:stick");
                }
                if (mutation==3) nbt.putInt("Damage",-1);
                if (mutation==4) nbt.putBoolean("Unbreakable",true);
                var stick = new ItemStack(Items.STICK);
                h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(stick,saved(edit))
                                && !ConceptItemGrafting.hasAnyGraft(stick)
                                && PlayerUniversalTraitHandler.applyItemTraitToEntity(s.level(),p,saved(edit))==null,
                        "Invalid armor paper accepted mutation=" + mutation);
            }
            var host = attach(s,Items.STICK,sheet);
            var other = cut(s,tool(OTHER_ID,11),PREFIX+OTHER_ID);
            h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(host,other)
                    && ConceptItemGrafting.getGraftedTraitsTag(host).size()==1,"Same host accepted two chest pieces");
            for (int mutation=0;mutation<3;mutation++) {
                var altered = host.copy();
                var row = ConceptItemGrafting.getGraftedTraitsTag(altered).getCompound(0);
                var nested = row.getCompound("paperTag");
                if (mutation==0) row.putString("keyId",PREFIX+OTHER_ID);
                if (mutation>=1) nested.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,OTHER_ID);
                if (mutation==2) nested.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+OTHER_ID);
                var loaded = saved(altered);
                equip(p,MAINHAND,loaded);
                naked.check(s,p,"Tampered armor " + mutation);
                damage(s,p,bare);
                h.assertTrue(ArmorShell.preview(loaded).isEmpty()
                                && ItemMechanicInspector.severItemTrait(loaded,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),
                        "Recovered a forged shell mutation=" + mutation);
            }
            AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_INVALID_PASS sheets=5 grafts=3");
        });
    }

    /** Observe Forge's actual decision without granting immunity or writing a slot. */
    public static final class EffectWitness implements AutoCloseable {
        private final ServerPlayer actor;
        private final MobEffect effect;
        private final ItemStack real;
        private int calls;
        private boolean physicalSlotKept = true;
        private boolean denied;
        private Item visible;

        EffectWitness(ServerPlayer actor, MobEffect effect) {
            this.actor = actor;
            this.effect = effect;
            real = actor.getItemBySlot(HEAD);
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void applicable(MobEffectEvent.Applicable event) {
            if (event.getEntity()!=actor || event.getEffectInstance().getEffect()!=effect) return;
            calls++;
            physicalSlotKept &= actor.getInventory().armor.get(HEAD.getIndex())==real;
            visible = actor.getItemBySlot(HEAD).getItem();
            denied = event.getResult()==Event.Result.DENY;
        }

        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    private static void filter(Site s, MobEffect mycelium, Item mask, Item visible, String stage) {
        var player = s.miner();
        for (var effect : new MobEffect[]{mycelium,MobEffects.POISON}) {
            boolean blocked = visible==mask && effect==mycelium;
            s.h().assertTrue(!player.hasEffect(effect),"Residual effect before " + stage);
            try (var seen = new EffectWitness(player,effect)) {
                boolean accepts = player.canBeAffected(new MobEffectInstance(effect,120));
                boolean added = player.addEffect(new MobEffectInstance(effect,120));
                s.h().assertTrue(seen.calls>=2 && seen.physicalSlotKept && seen.visible==visible
                                && seen.denied==blocked && accepts==!blocked && added==!blocked
                                && player.hasEffect(effect)==!blocked && player.getItemBySlot(HEAD)==seen.real,
                        stage + " effect=" + effect + " calls=" + seen.calls + " slot=" + seen.visible
                                + " denied=" + seen.denied + " allowed=" + accepts + " added=" + added);
            }
            player.removeEffect(effect);
        }
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void sporeGasMaskKeepsItsSelectiveEffectFilter(GameTestHelper h) {
        if (!ModList.get().isLoaded("spore")) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=gas_mask missing=spore");
            h.succeed();
            return;
        }
        run(h,s -> {
            String id = "spore:gas_mask";
            var mycelium = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("spore:mycelium_ef"));
            h.assertTrue(mycelium!=null,"Spore is loaded but the native mycelium effect is missing");
            var p = s.miner();
            var naked = Defense.of(p);
            var donor = tool(id,0);
            var mask = donor.getItem();
            filter(s,mycelium,mask,Items.AIR,"Bare");
            equip(p,HEAD,donor);
            naked.check(s,p,"Original gas mask must have zero defense");
            filter(s,mycelium,mask,mask,"Original gas mask");
            equip(p,HEAD,ItemStack.EMPTY);
            var paper = cut(s,donor,PREFIX+id);
            var cutMask = saved(donor);
            equip(p,HEAD,cutMask);
            filter(s,mycelium,mask,Items.AIR,"Cut gas mask");
            h.assertTrue(p.getItemBySlot(HEAD)==cutMask,"Cut mask lost outside effect event");
            equip(p,HEAD,ItemStack.EMPTY);
            var book = attach(s,Items.BOOK,paper);
            equip(p,MAINHAND,book);
            naked.check(s,p,"Filter must not introduce armor points");
            filter(s,mycelium,mask,mask,"Filter on book");
            h.assertTrue(p.getItemBySlot(HEAD).isEmpty() && p.getMainHandItem()==book,"Virtual helmet leaked outside event");
            equip(p,HEAD,new ItemStack(Items.LEATHER_HELMET));
            filter(s,mycelium,mask,Items.LEATHER_HELMET,"Physical helmet blocks borrowed mask");
            equip(p,HEAD,ItemStack.EMPTY);
            filter(s,mycelium,mask,mask,"Helmet removed");
            equip(p,MAINHAND,ItemStack.EMPTY);
            var returned = cut(s,book,"ungraft:0");
            s.wear(returned,id,0,0);
            equip(p,MAINHAND,book);
            filter(s,mycelium,mask,Items.AIR,"After return");
            equip(p,OFFHAND,attach(s,Items.APPLE,returned));
            filter(s,mycelium,mask,mask,"Transferred to apple");
            AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_FILTER_PASS id={} stages=8 mycelium=selective poison=allowed",id);
        });
    }

    @GameTest(template="arena",batch="knife_armor_shell",timeoutTicks=140)
    public static void armorOnBoatProtectsOnlyPassengersAndKeepsWear(GameTestHelper h) {
        run(h,s -> {
            var p = s.miner();
            var naked = Defense.of(p);
            float bare = hurt(s,p,false);
            equip(p,CHEST,tool(CHEST_ID,0));
            var full = Defense.of(p);
            float reduced = hurt(s,p,false);
            equip(p,CHEST,ItemStack.EMPTY);
            var owner = s.owner();
            var paper = cut(s,tool(CHEST_ID,11),PREFIX+CHEST_ID);
            var boat = EntityType.BOAT.create(s.level());
            boat.moveTo(p.getX(),p.getY(),p.getZ());
            h.assertTrue(s.level().addFreshEntity(boat),"Cannot spawn armor carrier");
            try {
                owner.setShiftKeyDown(true);
                owner.setItemInHand(MAIN_HAND,paper);
                var install = new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat);
                MinecraftForge.EVENT_BUS.post(install);
                h.assertTrue(install.isCanceled() && paper.isEmpty(),"Boat rejected armor paper");
                owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                update(p);
                naked.check(s,p,"Nearby boat");
                damage(s,p,bare);
                h.assertTrue(p.startRiding(boat,true),"Cannot board armored boat");
                update(p);
                full.check(s,p,"Passenger");
                damage(s,p,reduced);
                h.assertTrue(p.getItemBySlot(CHEST).isEmpty(),"Boat put real armor in passenger slot");
                p.stopRiding();
                s.stand(s.floor().west(2));
                update(p);
                naked.check(s,p,"After dismount");
                damage(s,p,bare);
                h.assertTrue(p.startRiding(boat,true),"Cannot reboard armored boat");
                update(p);
                full.check(s,p,"Reboarded");
                damage(s,p,reduced);
                owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                for (int i=0;i<2;i++) MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat));
                var returned = owner.getInventory().removeItemNoUpdate(1);
                h.assertTrue(returned.getItem() instanceof JsonTraitPaperItem && returned.getCount()==1
                                && owner.getInventory().removeItemNoUpdate(0).is(ModItems.CONCEPT_KNIFE.get())
                                && owner.getInventory().isEmpty(),"Missing or duplicated boat armor");
                s.wear(saved(returned),CHEST_ID,11,15);
                update(p);
                h.assertTrue(p.getVehicle()==boat,"Recovery ejected passenger");
                naked.check(s,p,"Recovered while still aboard");
                damage(s,p,bare);
                AboveTheMemeMod.LOGGER.info("ARMOR_SHELL_BOAT_PASS nearby=false passenger=true dismount=false recovered=15");
            } finally {
                p.stopRiding();
                owner.setShiftKeyDown(false);
                boat.discard();
            }
        });
    }
}
