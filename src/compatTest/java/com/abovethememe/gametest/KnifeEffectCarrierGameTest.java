package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.UUID;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/** Registration coverage and actual use are deliberately measured separately. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeEffectCarrierGameTest {
    private static ServerPlayer player(GameTestHelper h, BlockPos pos) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "CarrierQA"));
        player.getAbilities().instabuild = false;
        player.getAbilities().mayBuild = true;
        player.getInventory().clearContent();
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        return player;
    }

    private static ItemStack speed() {
        return JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:speed"),
                new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 37, 2, true, false, false), "sample");
    }

    private static boolean exact(MobEffectInstance inst) {
        return inst != null && inst.getEffect() == MobEffects.MOVEMENT_SPEED && inst.getAmplifier() == 2
                && inst.getDuration() == 37 && inst.isAmbient() && !inst.isVisible() && !inst.showIcon();
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
    }

    private static void install(GameTestHelper h, ServerPlayer p, BlockPos pos, ItemStack paper) {
        p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, paper);
        h.assertTrue(paper.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit(pos))).consumesAction()
                && paper.isEmpty() && hasGraftFlag(h.getLevel(), pos, GRAFT_ABILITY), "install " + pos);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    @GameTest(template = "arena", batch = "knife_carrier_registry", timeoutTicks = 100)
    public static void allRegisteredItemAndBlockTypes(GameTestHelper h) {
        var dose = speed();
        int items = 0, modItems = 0, blocks = 0, modBlocks = 0, effects = 0;
        for (var entry : ForgeRegistries.ITEMS.getEntries()) {
            var id = entry.getKey().location();
            if (entry.getValue() == Items.AIR) continue;
            ItemStack stack = new ItemStack(entry.getValue());
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stack, dose), "cannot graft " + id);
            ItemStack reloaded = ItemStack.of(stack.save(new CompoundTag()));
            var list = ConceptItemGrafting.getGraftedEffectSpecs(reloaded);
            h.assertTrue(reloaded.is(entry.getValue()) && list.size() == 1 && exact(list.get(0)), "item reload " + id);
            var back = ConceptItemGrafting.ungraftAt(reloaded, 0, "QA");
            h.assertTrue(!back.isEmpty() && back.getOrCreateTag().getInt(JsonTraitPaperItem.TAG_EFFECT_DUR) == 37
                    && ConceptItemGrafting.getGraftedEffectSpecs(reloaded).isEmpty(), "item recovery " + id);
            items++;
            if (!id.getNamespace().equals("minecraft")) modItems++;
        }
        for (var entry : ForgeRegistries.BLOCKS.getEntries()) {
            var state = entry.getValue().defaultBlockState();
            if (state.isAir()) continue;
            h.assertTrue(BlockSkillGrafts.canHost(state, dose.getTag()), "cannot host " + entry.getKey());
            blocks++;
            if (!entry.getKey().location().getNamespace().equals("minecraft")) modBlocks++;
        }
        for (var entry : ForgeRegistries.MOB_EFFECTS.getEntries()) {
            var id = entry.getKey().location();
            ItemStack paper = JsonTraitPaperItem.createEffectTraitPaper(id, 1, 55, "registry");
            ItemStack stick = new ItemStack(Items.FLINT);
            h.assertTrue(BlockSkillGrafts.supports(BlockSkillGrafts.sanitize(paper.getTag()))
                    && ConceptItemGrafting.graftTraitOntoItem(stick, paper)
                    && ConceptItemGrafting.getGraftedEffectSpecs(stick).get(0).getEffect() == entry.getValue(),
                    "effect lost " + id);
            effects++;
        }
        h.assertTrue(modItems > 0 && modBlocks > 0 && effects > 30, "missing compat registries");
        AboveTheMemeMod.LOGGER.info("CARRIER_REGISTRY itemRoundTrips={} modItems={} admittedBlocks={} modBlocks={} effects={}",
                items, modItems, blocks, modBlocks, effects);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_carrier_slot", timeoutTicks = 80)
    public static void stackSplitGAndRemoval(GameTestHelper h) {
        var p = player(h, h.absolutePos(new BlockPos(3, 2, 3)));
        var inv = p.getInventory();
        var material = new ItemStack(Items.DIAMOND, 32);
        material.getOrCreateTag().putString("qa_custom", "survived");
        inv.setItem(10, material);
        var paper = speed();
        h.assertTrue(paper.getItem().overrideStackedOnOther(paper, new Slot(inv, 10, 0, 0), ClickAction.SECONDARY, p),
                "stack interaction failed");
        h.assertTrue(paper.isEmpty() && inv.getItem(10).getCount() == 31
                && !ConceptItemGrafting.hasAnyGraft(inv.getItem(10)), "stack copied or consumed");
        ItemStack held = inv.getItem(0);
        h.assertTrue(held.is(Items.DIAMOND) && held.getCount() == 1 && held.getTag().getString("qa_custom").equals("survived"),
                "original stack data lost");
        var spec = NativeMobMechanicEngine.collectAllAvailableActiveSkills(p).stream()
                .filter(x -> x.startsWith("equipped_effect|")).findFirst().orElseThrow();
        NativeMobMechanicEngine.castActiveSkill(p, false);
        h.assertTrue(exact(p.getEffect(MobEffects.MOVEMENT_SPEED)), "G activation changed flags, strength or short duration");
        p.removeEffect(MobEffects.MOVEMENT_SPEED);
        var back = ConceptItemGrafting.ungraftAt(held, 0, "item");
        h.assertTrue(!back.isEmpty() && !NativeMobMechanicEngine.collectAllAvailableActiveSkills(p).contains(spec), "detached skill still active");
        var p2 = player(h, p.blockPosition());
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(h.getLevel(), p2, spec), "stale address granted ability");
        var helmet = new ItemStack(Items.IRON_HELMET);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(helmet, back), "transfer to armor");
        p2.setItemSlot(EquipmentSlot.HEAD, helmet);
        NativeMobMechanicEngine.castActiveSkill(p2, false);
        h.assertTrue(exact(p2.getEffect(MobEffects.MOVEMENT_SPEED)), "armor activation");
        AboveTheMemeMod.LOGGER.info("CARRIER_STACK input=32 plain=31 caster=1 duration=37 ambient=true visible=false icon=false armor=true");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_carrier_target", timeoutTicks = 80)
    public static void harmfulOffhandUsesRealModEffect(GameTestHelper h) {
        var p = player(h, h.absolutePos(new BlockPos(4, 2, 2)));
        var cow = EntityType.COW.create(h.getLevel());
        cow.moveTo(p.getX(), p.getY(), p.getZ()+3, 0, 0);
        cow.setNoAi(true);
        h.getLevel().addFreshEntity(cow);
        p.setXRot(10);
        var id = ResourceLocation.tryParse("spore:corrosion");
        var effect = ForgeRegistries.MOB_EFFECTS.getValue(id);
        h.assertTrue(effect != null && !effect.isBeneficial(), "missing Spore effect");
        var paper = JsonTraitPaperItem.createEffectTraitPaper(id, 1, 54, "spore");
        var host = new ItemStack(Items.PAPER);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, paper), "paper host rejected");
        p.setItemInHand(InteractionHand.OFF_HAND, host);
        NativeMobMechanicEngine.castActiveSkill(p, false);
        h.assertTrue(!p.hasEffect(effect) && cow.hasEffect(effect) && cow.getEffect(effect).getDuration() == 54,
                "offhand failed to deliver real mod effect");
        AboveTheMemeMod.LOGGER.info("CARRIER_TARGET effect={} duration={} item=paper offhand=true", id, cow.getEffect(effect).getDuration());
        cow.discard();
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_carrier_contacts", timeoutTicks = 80)
    public static void stepOnStoneSlabOrWater(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(3, 2, 4));
        var actor = player(h, origin.north(2));
        int x = 0;
        for (var block : new net.minecraft.world.level.block.Block[]{Blocks.STONE, Blocks.STONE_SLAB, Blocks.WATER}) {
            var pos = origin.offset(x++,0,0);
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            install(h, actor, pos, speed());
            var visitor = EntityType.COW.create(level);
            visitor.moveTo(pos.getX()+.5, pos.getY()+(block == Blocks.STONE ? 1 : block == Blocks.STONE_SLAB ? .5 : .1), pos.getZ()+.5);
            visitor.setNoAi(true);
            level.addFreshEntity(visitor);
            visitor.tickCount = Math.floorMod(-visitor.getId(), 4);
            BlockSkillGrafts.contact(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(visitor));
            h.assertTrue(exact(visitor.getEffect(MobEffects.MOVEMENT_SPEED)), "No contact effect at " + block);
            var row = collectBlockEntries(level, pos).stream().filter(e -> e.traitBit() == BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
            h.assertTrue(severBlockTrait(level, pos, row.traitBit(), row.keyId(), actor)
                    && !hasGraftFlag(level, pos, GRAFT_ABILITY) && level.getBlockState(pos).is(block),
                    "unable to recover " + block);
            visitor.discard();
            level.removeBlock(pos, false);
            actor.getInventory().clearContent();
        }
        AboveTheMemeMod.LOGGER.info("CARRIER_CONTACT stone=true slab=true water=true flags=true recovered=true");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_carrier_place", timeoutTicks = 80)
    public static void transferToFunctionalBlockAndBack(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(4, 3, 4));
        var p = player(h, pos.north(2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.removeBlock(pos, false);
        var host = new ItemStack(Items.BARREL);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, speed()), "barrel item");
        p.setItemInHand(InteractionHand.MAIN_HAND, host);
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, pos.below(), hit(pos.below())));
        h.assertTrue(host.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit(pos.below()))).consumesAction()
                && host.isEmpty() && hasGraftFlag(level, pos, GRAFT_ABILITY), "barrel placement");
        var barrel = (net.minecraft.world.level.block.entity.BarrelBlockEntity)level.getBlockEntity(pos);
        barrel.setItem(2, new ItemStack(Items.EMERALD, 5));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setShiftKeyDown(true);
        var evt = new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, pos, hit(pos));
        MinecraftForge.EVENT_BUS.post(evt);
        h.assertTrue(evt.isCanceled() && exact(p.getEffect(MobEffects.MOVEMENT_SPEED)), "activated barrel lost flags");
        var row = collectBlockEntries(level, pos).stream().filter(e -> e.traitBit() == BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
        h.assertTrue(severBlockTrait(level, pos, row.traitBit(), row.keyId(), p) && barrel.getItem(2).getCount() == 5
                && level.getBlockEntity(pos) == barrel, "recovery disturbed stored items");
        var stone = new ItemStack(Items.STONE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stone, p.getInventory().getItem(0))
                && exact(ConceptItemGrafting.getGraftedEffectSpecs(stone).get(0)), "return path damaged effect");
        AboveTheMemeMod.LOGGER.info("CARRIER_BARREL placement=true activation=true recovery=true emeralds=5 regraft=stone");
        barrel.clearContent();
        level.removeBlock(pos, false);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_carrier_relay", timeoutTicks = 80)
    public static void operatorSkillsNeedAPresentOperator(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4,3,4));
        var p = player(h, pos.north(2));
        // Forge's FakePlayerNetHandler overrides both teleport methods with no-ops.
        // Exercise the real vanilla teleport implementation, discarding only outgoing network traffic.
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), p) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        level.setBlockAndUpdate(pos, Blocks.COBBLESTONE.defaultBlockState());
        var origin = p.position();
        var teleport = JsonTraitPaperItem.createNativeSkillPaper("enderman_tp|minecraft:enderman|瞬移", "Enderman");
        var sample = teleport.getTag().copy();
        install(h,p,pos,teleport);
        h.assertTrue(!BlockSkillGrafts.cast(level, Vec3.atCenterOf(pos), p.getUUID(), null, sample, null)
                && origin.equals(p.position()), "redstone moved a bystander");
        p.setShiftKeyDown(true);
        var evt = new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, pos, hit(pos));
        MinecraftForge.EVENT_BUS.post(evt);
        h.assertTrue(evt.isCanceled() && p.position().distanceToSqr(origin) > 1.0
                && level.getBlockState(pos).is(Blocks.COBBLESTONE), "operator ability missing: canceled=" + evt.isCanceled()
                        + " before=" + origin + " after=" + p.position());
        AboveTheMemeMod.LOGGER.info("CARRIER_OPERATOR type=enderman_tp requiresUser=true moved=true");
        clearBlockMask(level,pos);
        level.removeBlock(pos,false);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_carrier_instant", timeoutTicks = 80)
    public static void instantaneousHealingOncePerCast(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4,2,4));
        var p = player(h, pos.north(2));
        p.setHealth(5);
        var paper = JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:instant_health"),0,1,"instant");
        var apple = new ItemStack(Items.APPLE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple,paper), "apple rejected");
        p.setItemInHand(InteractionHand.MAIN_HAND,apple);
        NativeMobMechanicEngine.castActiveSkill(p,false);
        h.assertTrue(p.getHealth() == 9 && !p.hasEffect(MobEffects.HEAL) && apple.getCount() == 1, "instant heal did not run exactly once");
        var recovered = ConceptItemGrafting.ungraftAt(apple,0,"apple");
        level.setBlockAndUpdate(pos, Blocks.MOSS_BLOCK.defaultBlockState());
        install(h,p,pos,recovered);
        for (int i=0; i<2; i++) MinecraftForge.EVENT_BUS.post(
                new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, pos, hit(pos)));
        h.assertTrue(p.getHealth() == 13 && !p.hasEffect(MobEffects.HEAL), "instant block cooldown bypassed or missing");
        AboveTheMemeMod.LOGGER.info("CARRIER_INSTANT apple=5->9 block=9->13 duplicateBlocked=true");
        clearBlockMask(level,pos);
        level.removeBlock(pos,false);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_carrier_product", timeoutTicks = 800)
    public static void everyEffectAcrossBothRegistries(GameTestHelper h) {
        var effects = java.util.List.copyOf(ForgeRegistries.MOB_EFFECTS.getEntries());
        var items = ForgeRegistries.ITEMS.getEntries().stream().filter(e -> e.getValue() != Items.AIR).toList();
        var blocks = ForgeRegistries.BLOCKS.getValues().stream().map(b -> b.defaultBlockState()).filter(b -> !b.isAir()).toList();
        var tested = new int[2];
        for (int n = 0; n < effects.size(); n++) {
            var entry = effects.get(n);
            h.runAfterDelay(n + 1, () -> {
                var id = entry.getKey().location();
                var paper = JsonTraitPaperItem.createEffectTraitPaper(id, 1, 55, "grid");
                for (var item : items) {
                    ItemStack host = new ItemStack(item.getValue());
                    if (!ConceptItemGrafting.graftTraitOntoItem(host, paper)) {
                        throw new AssertionError("rejected " + item.getKey() + " / " + id);
                    }
                    var list = ConceptItemGrafting.getGraftedEffectSpecs(host);
                    if (list.size() != 1 || list.get(0).getEffect() != entry.getValue() || list.get(0).getAmplifier() != 1)
                        throw new AssertionError("lost " + item.getKey() + " / " + id);
                    tested[0]++;
                }
                var clean = BlockSkillGrafts.sanitize(paper.getTag());
                h.assertTrue(BlockSkillGrafts.supports(clean) && clean.getString(JsonTraitPaperItem.TAG_EFFECT_ID).equals(id.toString()),
                        "invalid block effect " + id);
                for (var block : blocks) {
                    if (!BlockSkillGrafts.canHost(block, clean)) throw new AssertionError("rejected " + block + " / " + id);
                    tested[1]++;
                }
            });
        }
        h.runAfterDelay(effects.size() + 2L, () -> {
            h.assertTrue(tested[0] == effects.size()*items.size() && tested[1] == effects.size()*blocks.size(), "partial matrix");
            AboveTheMemeMod.LOGGER.info("CARRIER_PRODUCT effects={} itemAttachments={} blockEligibilityChecks={}",
                    effects.size(), tested[0], tested[1]);
            h.succeed();
        });
    }
}
