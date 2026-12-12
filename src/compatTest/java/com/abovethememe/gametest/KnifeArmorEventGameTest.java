package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.network.BorrowedArmorPacket;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Exercise the installed mods' listeners through Forge's native damage hooks.
 * No listener in this test contributes armor, changes damage or cancels an event. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeArmorEventGameTest {
    private enum Rule {
        TROLL("iceandfire:forest_troll_leather_chestplate", Items.LEATHER_CHESTPLATE),
        DRAGON("iceandfire:armor_red_chestplate", Items.LEATHER_CHESTPLATE),
        EMU("alexsmobs:emu_leggings", Items.LEATHER_LEGGINGS),
        SPIKES("alexsmobs:spiked_turtle_shell", Items.LEATHER_HELMET);

        final String id;
        final Item blocker;

        Rule(String id, Item blocker) {
            this.id = id;
            this.blocker = blocker;
        }
    }

    private static Item item(String id) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (!(item instanceof ArmorItem)) throw new AssertionError("Missing native armor " + id);
        return item;
    }

    private static void step(ServerPlayer player) {
        ++player.tickCount;
        player.doTick();
    }

    // The real inventory and getItemBySlot must be independently observable, even
    // for canceled damage. Ignore any nested thorns event targeting the attacker.
    public static final class Witness implements AutoCloseable {
        private final ServerPlayer actor;
        private final EquipmentSlot slot;
        private final DamageSource source;
        private ItemStack physical, visible;
        private boolean canceled;
        private int calls;

        Witness(ServerPlayer actor, EquipmentSlot slot, DamageSource source) {
            this.actor = actor;
            this.slot = slot;
            this.source = source;
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public void hurt(LivingHurtEvent event) {
            if (event.getEntity() == actor && event.getSource() == source) record(event.isCanceled());
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public void damage(LivingDamageEvent event) {
            if (event.getEntity() == actor && event.getSource() == source) record(event.isCanceled());
        }

        private void record(boolean canceled) {
            calls++;
            physical = actor.getInventory().armor.get(slot.getIndex());
            visible = actor.getItemBySlot(slot);
            this.canceled = canceled;
        }

        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    private static DamageSource dragon(Entity source, String element) {
        try {
            var registry = Class.forName("com.github.alexthe666.iceandfire.misc.IafDamageRegistry");
            return (DamageSource) registry.getMethod("causeDragon" + element + "Damage", Entity.class)
                    .invoke(null, source);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot construct original dragon " + element + " damage", failure);
        }
    }

    private static float damage(Site s, Rule rule, DamageSource source) {
        if (rule == Rule.SPIKES) return ForgeHooks.onLivingDamage(s.miner(), source, 10);
        if (rule != Rule.EMU) return ForgeHooks.onLivingHurt(s.miner(), source, 10);

        // Control only the probability, keeping the mod's eligibility checks,
        // projectile tag, RNG draw and cancellation on its actual event path.
        try {
            var field = Class.forName("com.github.alexthe666.alexsmobs.config.AMConfig")
                    .getField("emuPantsDodgeChance");
            double old = field.getDouble(null);
            try {
                field.setDouble(null, 1.0);
                return ForgeHooks.onLivingDamage(s.miner(), source, 10);
            } finally {
                field.setDouble(null, old);
            }
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot control emu dodge chance", failure);
        }
    }

    private static void check(Site s, Rule rule, String stage, Item visible, boolean active) {
        var actor = s.miner();
        step(actor);
        var slot = ((ArmorItem) rule.blocker).getEquipmentSlot();
        var raw = actor.getInventory().armor.get(slot.getIndex());
        var hand = actor.getMainHandItem();
        var inventory = actor.getInventory().save(new ListTag());
        var types = rule == Rule.DRAGON ? new String[]{"Fire", "Ice", "Lightning"} : new String[]{rule.name()};
        for (String type : types) {
            var attacker = new Cow(EntityType.COW, s.level());
            attacker.moveTo(actor.getX() + .8, actor.getY(), actor.getZ(), 0, 0);
            float before = attacker.getHealth();
            var sources = s.level().damageSources();
            var source = switch (rule) {
                case TROLL, EMU -> sources.arrow(new Arrow(s.level(), attacker), attacker);
                case DRAGON -> dragon(attacker, type);
                case SPIKES -> sources.mobAttack(attacker);
            };
            String context = rule + "/" + stage + "/" + type;
            try (var observer = new Witness(actor, slot, source)) {
                float amount = damage(s, rule, source);
                s.h().assertTrue(observer.calls == 1 && observer.physical == raw
                        && (visible == Items.AIR ? observer.visible.isEmpty() : observer.visible.is(visible)),
                        context + " wrong event identity, expected " + visible + ", saw " + observer.visible);
                if (active) s.h().assertTrue(observer.visible.hasTag()
                        && rule.id.equals(observer.visible.getTag().getString("armor_test"))
                        && observer.visible.getDamageValue() == 2, context + " lost donor state during event");
                float expected = switch (rule) {
                    case TROLL -> active ? 7 : 10;
                    // Three real pieces (head 10%, legs 20%, feet 10%) stay equipped.
                    case DRAGON -> active ? 3 : 6;
                    case EMU -> active ? 0 : 10;
                    case SPIKES -> 10;
                };
                s.h().assertTrue(observer.canceled == (rule == Rule.EMU && active) && Math.abs(amount - expected) < .001f,
                        context + " expected " + expected + ", got " + amount + " canceled=" + observer.canceled);
                float recoil = rule == Rule.SPIKES && active ? 1 : 0;
                s.h().assertTrue(Math.abs(before - attacker.getHealth() - recoil) < .001f,
                        context + " expected reflected damage " + recoil + ", got " + (before - attacker.getHealth()));
            }
            s.h().assertTrue(actor.getItemBySlot(slot) == raw && actor.getInventory().armor.get(slot.getIndex()) == raw
                    && actor.getMainHandItem() == hand && inventory.equals(actor.getInventory().save(new ListTag())),
                    context + " left a virtual item equipped or changed the real inventory");
        }
    }

    private static ItemStack attach(Site s, ItemStack paper) {
        var maker = s.owner();
        var host = new ItemStack(Items.STICK);
        host.getOrCreateTag().putString("armor_test", "carrier");
        maker.getInventory().setItem(11, host);
        maker.inventoryMenu.setCarried(paper);
        maker.inventoryMenu.clicked(11, 1, ClickType.PICKUP, maker);
        var installed = maker.getInventory().removeItemNoUpdate(11);
        s.h().assertTrue(maker.inventoryMenu.getCarried().isEmpty() && paper.isEmpty() && installed.is(Items.STICK)
                && ConceptItemGrafting.getGraftedTraitsTag(installed).size() == 1, "Failed to graft one armor shell");
        return ItemStack.of(installed.save(new CompoundTag()));
    }

    private static void play(GameTestHelper h, Rule rule) {
        String mod = rule.id.substring(0, rule.id.indexOf(':'));
        if (!ModList.get().isLoaded(mod)) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=armor_{} missing={}", rule, mod);
            h.succeed();
            return;
        }
        arena(h, s -> {
            var actor = s.miner();
            var nativeItem = item(rule.id);
            var slot = ((ArmorItem) nativeItem).getEquipmentSlot();
            if (rule == Rule.DRAGON) {
                actor.setItemSlot(EquipmentSlot.HEAD, new ItemStack(item("iceandfire:dragonsteel_fire_helmet")));
                actor.setItemSlot(EquipmentSlot.LEGS, new ItemStack(item("iceandfire:dragonsteel_ice_leggings")));
                actor.setItemSlot(EquipmentSlot.FEET, new ItemStack(item("iceandfire:armor_blue_boots")));
            }
            var original = new ItemStack(nativeItem);
            original.setDamageValue(2);
            original.getOrCreateTag().putString("armor_test", rule.id);
            actor.setItemSlot(slot, original);
            check(s, rule, "worn", nativeItem, true);

            String key = "armor_shell:" + rule.id;
            h.assertTrue(ItemMechanicInspector.collectItemEntries(original).stream().anyMatch(row ->
                    row.kind() == KIND_ITEM_SPECIAL && key.equals(row.keyId()) && !row.severed()),
                    "Missing visible armor row " + key);
            var sheet = s.cut(original, key);
            h.assertTrue(actor.getInventory().armor.get(slot.getIndex()) == original && original.is(nativeItem),
                    "Cut removed or replaced actual armor");
            check(s, rule, "severed", Items.AIR, false);
            actor.setItemSlot(slot, ItemStack.EMPTY);
            var host = attach(s, sheet);
            actor.setItemInHand(MAIN_HAND, host);
            check(s, rule, "held", nativeItem, true);

            actor.setItemSlot(slot, new ItemStack(rule.blocker));
            check(s, rule, "real_slot_first", rule.blocker, false);
            actor.setItemSlot(slot, original);
            check(s, rule, "severed_still_occupies_slot", Items.AIR, false);
            actor.setItemSlot(slot, ItemStack.EMPTY);
            check(s, rule, "slot_freed", nativeItem, true);

            var back = s.cut(host, "ungraft:0").getOrCreateTag();
            h.assertTrue(rule.id.equals(back.getString(TAG_SOURCE_ITEM_ID)) && key.equals(back.getString(TAG_KEY_ID))
                    && rule.id.equals(back.getCompound(TAG_SOURCE_ITEM_NBT).getString("armor_test"))
                    && back.getCompound(TAG_SOURCE_ITEM_NBT).getInt("Damage") == 2
                    && "carrier".equals(host.getOrCreateTag().getString("armor_test"))
                    && actor.getMainHandItem() == host && !ConceptItemGrafting.hasAnyGraft(host),
                    "Armor recovery lost identity or changed the carrier");
            check(s, rule, "recovered", Items.AIR, false);
            AboveTheMemeMod.LOGGER.info("ARMOR_{}_PASS source={} worn=1 cut=off held=1 occupied=blocked recovered=off inventory=unchanged",
                    rule, rule.id);
        });
    }

    @GameTest(template = "arena", batch = "knife_armor_events", timeoutTicks = 150)
    public static void trollSkinStopsProjectilesThroughTheNativeHurtHook(GameTestHelper h) { play(h, Rule.TROLL); }

    @GameTest(template = "arena", batch = "knife_armor_events", timeoutTicks = 150)
    public static void mixedDragonArmorStopsAllThreeDragonDamageTypes(GameTestHelper h) { play(h, Rule.DRAGON); }

    @GameTest(template = "arena", batch = "knife_armor_events", timeoutTicks = 150)
    public static void emuDodgeUsesTheRealCancellationPath(GameTestHelper h) { play(h, Rule.EMU); }

    @GameTest(template = "arena", batch = "knife_armor_events", timeoutTicks = 150)
    public static void spikedTurtleShellReflectsARealNestedHit(GameTestHelper h) { play(h, Rule.SPIKES); }

    private static BorrowedArmorPacket roundTrip(GameTestHelper h, BorrowedArmorPacket packet) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            BorrowedArmorPacket.encode(packet, buf);
            var decoded = BorrowedArmorPacket.decode(buf);
            h.assertTrue(!buf.isReadable() && packet.matches(decoded), "Incomplete armor snapshot round trip");
            return decoded;
        } finally {
            buf.release();
        }
    }

    @GameTest(template = "arena", batch = "knife_armor_events", timeoutTicks = 150)
    public static void armorSnapshotContainsOnlyTheFourPublicAppearances(GameTestHelper h) {
        arena(h, s -> {
            var actor = s.miner();
            var hat = new ItemStack(Items.LEATHER_HELMET);
            hat.getOrCreateTagElement("display").putInt("color", 0x314265);
            hat.getOrCreateTag().putString("private_marker", "not visible");
            hat.getOrCreateTagElement("Trim").putString("material", "minecraft:gold");
            hat.getOrCreateTagElement("Trim").putString("pattern", "minecraft:ward");
            hat.getOrCreateTagElement("Trim").putString("private_marker", "not visible");
            var packet = new BorrowedArmorPacket(actor, List.of(hat, new ItemStack(Items.IRON_BOOTS),
                    new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.IRON_BOOTS), hat));
            hat.setTag(null);
            var decoded = roundTrip(h, packet);
            var armor = decoded.armor();
            var tag = armor.get(0).getOrCreateTag();
            h.assertTrue(decoded.id() == actor.getId() && decoded.uuid().equals(actor.getUUID())
                            && decoded.dimension().equals(actor.level().dimension().location())
                            && armor.size() == 4 && armor.get(0).is(Items.LEATHER_HELMET) && armor.get(1).isEmpty()
                            && armor.get(2).is(Items.DIAMOND_LEGGINGS) && armor.get(3).is(Items.IRON_BOOTS),
                    "Armor packet lost its owner or shifted an incorrectly equipped piece");
            h.assertTrue(tag.getCompound("display").getInt("color") == 0x314265
                            && tag.getCompound("Trim").getString("material").equals("minecraft:gold")
                            && tag.getCompound("Trim").getString("pattern").equals("minecraft:ward")
                            && !tag.contains("private_marker") && !tag.getCompound("Trim").contains("private_marker"),
                    "Appearance metadata lost or private stack data leaked");
            armor.get(0).setCount(0);
            h.assertTrue(decoded.armor().get(0).is(Items.LEATHER_HELMET)
                    && roundTrip(h, new BorrowedArmorPacket(actor, List.of())).empty(),
                    "Mutable snapshot or failed armor clear");

            var malformed = new FriendlyByteBuf(Unpooled.buffer());
            try {
                malformed.writeVarInt(actor.getId());
                malformed.writeUUID(actor.getUUID());
                malformed.writeResourceLocation(actor.level().dimension().location());
                malformed.writeBoolean(true);
                malformed.writeVarInt(Item.getId(Items.IRON_BOOTS)); // Occupying HEAD on the wire.
                malformed.writeInt(-1);
                malformed.writeBoolean(false);
                malformed.writeZero(3);
                try {
                    BorrowedArmorPacket.decode(malformed);
                    throw new AssertionError("Decoder accepted boots in a helmet slot");
                } catch (DecoderException expected) {
                    h.assertTrue(expected.getMessage().contains("slot"), "Armor validation failed for the wrong reason");
                }
            } finally {
                malformed.release();
            }
            AboveTheMemeMod.LOGGER.info("ARMOR_PACKET_PASS slots=4 owner=checked trim=1 dye=1 private=0 wrongSlot=rejected clear=1");
        });
    }
}
