package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.LivingAttributes;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeLivingAttributesGameTest {
    private static final String SPEED = "minecraft:generic.movement_speed";

    private static ServerPlayer player(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "AttributeQA"));
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void checkSpeed(GameTestHelper h, LivingEntity target, double expected) {
        double value = target.getAttributeValue(Attributes.MOVEMENT_SPEED);
        h.assertTrue(Math.abs(value - expected) < 1e-6, "Movement speed " + value + " expected " + expected);
    }

    @GameTest(template = "arena", batch = "knife_living_attributes")
    public static void mixedOperationsSurviveMobCutAndPlayerReapplication(GameTestHelper h) {
        var actor = player(h);
        var cow = EntityType.COW.create(h.getLevel());
        cow.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.5);
        var cap = SeveredCapabilityProvider.get(cow).orElseThrow(AssertionError::new);
        double[] amount = {.125, .5, -.25};
        String[] keys = {SPEED, "op1|" + SPEED, "op2|" + SPEED};
        String[] descriptions = {"固定加成 +0.125", "基础倍率 +50.00%", "总倍率 -25.00%"};
        for (int op = 0; op <= 2; op++) {
            var paper = createItemAttrPaper(SPEED, amount[op], op, "feet", "Speed", "Boots");
            actor.setItemInHand(MAIN_HAND, paper);
            h.assertTrue(paper.interactLivingEntity(actor, cow, MAIN_HAND).consumesAction() && paper.isEmpty()
                            && cap.getBorrowedCustomAttributes().getOrDefault(keys[op], 0.0) == amount[op],
                    "Could not install speed operation " + op);
        }
        checkSpeed(h, cow, (.5 + .125) * 1.5 * .75);
        var entries = new ArrayList<OpenTraitSeverScreenPacket.TraitEntry>();
        LivingAttributes.appendEntries(cap, entries);
        h.assertTrue(entries.size() == 3, "Operations were combined");
        double playerBase = actor.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double[] remaining = {.5 * 1.5 * .75, .5 * .75, .5};
        for (int op = 0; op <= 2; op++) {
            String key = "attr:" + keys[op];
            var entry = entries.stream().filter(e -> key.equals(e.keyId())).findFirst().orElseThrow();
            h.assertTrue(entry.title().contains(descriptions[op]) && entry.detail().contains(SPEED)
                            && !entry.title().contains("op1|") && !entry.title().contains("op2|"),
                    "The row did not display the operation, sign and units");
            ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(), actor, cow, key);
            ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(), actor, cow, key);
            checkSpeed(h, cow, remaining[op]);
            var paper = actor.getMainHandItem();
            var tag = StackData.getTag(paper);
            h.assertTrue(actor.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1 && tag != null
                            && SPEED.equals(tag.getString(TAG_KEY_ID)) && tag.getInt(TAG_ITEM_OP) == op
                            && tag.getDouble(TAG_MOD_VALUE) == amount[op],
                    "Recovered duplicate sheet, invalid attribute id or wrong operation");
            h.assertTrue(paper.use(h.getLevel(), actor, MAIN_HAND).getResult().consumesAction() && paper.isEmpty(),
                    "Could not give the recovered sheet to a player");
            var operation = AttributeModifier.Operation.BY_ID.apply(op);
            double value = amount[op];
            h.assertTrue(actor.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().stream()
                            .anyMatch(m -> m.operation() == operation && m.amount() == value),
                    "Reapplication changed the attribute operation");
        }
        checkSpeed(h, actor, (playerBase + .125) * 1.5 * .75);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_living_attributes")
    public static void invalidAndInternalKeysCannotBeCutWhileUnloadedModsRemainRecoverable(GameTestHelper h) {
        var actor = player(h);
        var cow = EntityType.COW.create(h.getLevel());
        var cap = SeveredCapabilityProvider.get(cow).orElseThrow(AssertionError::new);
        var invalid = List.of("core:atk", "block:light", "op1|core:speed", "op2|", "op1|bad id",
                "op3|" + SPEED, "op1|op2|" + SPEED);
        for (String key : invalid) {
            cap.putBorrowedCustomAttribute(key, .25);
            ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(), actor, cow, "attr:" + key);
        }
        var entries = new ArrayList<OpenTraitSeverScreenPacket.TraitEntry>();
        LivingAttributes.appendEntries(cap, entries);
        h.assertTrue(entries.isEmpty() && actor.getInventory().isEmpty()
                        && cap.getBorrowedCustomAttributes().keySet().containsAll(invalid),
                "Invalid or reserved key was offered, removed or turned into a paper");
        String absent = "missing_qa:bonus";
        cap.putBorrowedCustomAttribute("op2|" + absent, -.375);
        ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(), actor, cow, "attr:op2|" + absent);
        var tag = StackData.getTag(actor.getMainHandItem());
        h.assertTrue(tag != null && absent.equals(tag.getString(TAG_KEY_ID))
                        && tag.getInt(TAG_ITEM_OP) == 2 && tag.getDouble(TAG_MOD_VALUE) == -.375,
                "A temporarily missing mod lost its attribute id or operation");
        for (var rejected : List.of(actor.getMainHandItem(),
                createItemAttrPaper("bad id", .25, 1, "feet", "Malformed", "QA"),
                createItemAttrPaper(SPEED, .25, 3, "feet", "Invalid operation", "QA"))) {
            h.assertTrue(!com.abovethememe.core.conceptknife.ConceptItemGrafting.canGraft(
                            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK), rejected),
                    "Malformed or missing attribute should not be consumed on an item");
            actor.setItemInHand(MAIN_HAND, rejected);
            rejected.use(h.getLevel(), actor, MAIN_HAND);
            h.assertTrue(rejected.getCount() == 1 && SeveredCapabilityProvider.get(actor).orElseThrow()
                            .getBorrowedCustomAttributes().isEmpty(), "Invalid grant consumed a paper or modified the player");
        }
        h.succeed();
    }
}
