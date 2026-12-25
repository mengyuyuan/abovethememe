package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushElementTimingGameTest {
    private static boolean cast(ServerLevel level, LivingEntity victim, AuthorCalligraphySpell spell) {
        return AuthorElementalSpellManager.beginElementalEffect(level, null, victim, spell, UUID.randomUUID(),
                victim.getUUID(), victim.position(), victim.blockPosition(), 8521L,
                AuthorElementalSpellManager.DeathTargetInfo.NONE);
    }

    private static void advance(ServerLevel level, int ticks) {
        for (int i = 0; i < ticks; ++i) AuthorElementalSpellManager.tickServer(level.getServer());
    }

    @GameTest(template = "arena", batch = "brush_water_return", timeoutTicks = 80)
    public static void waterTransfersAndReturnsServerPlayer(GameTestHelper h) {
        com.abovethememe.gametest.GameTestProfiles.install(h.getLevel().getServer());
        ServerLevel home = h.getLevel();
        var server = home.getServer();
        var ocean = server.getLevel(AbyssalOceanManager.ABYSSAL_OCEAN_KEY);
        h.assertTrue(home == server.overworld() && ocean != null, "Overworld and abyssal ocean must both load");
        // Real ServerPlayer and vanilla transfer methods. Only the client network transport is local.
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override public SocketAddress getRemoteAddress() {
                return new InetSocketAddress(InetAddress.getLoopbackAddress(), 0);
            }
            @Override public void send(Packet<?> packet) {}
            @Override public void send(Packet<?> packet, PacketSendListener listener) {}
        };
        var channel = new EmbeddedChannel(connection);
        var actor = new ServerPlayer(server, home, new GameProfile(UUID.randomUUID(), "BrushOceanQA"));
        var origin = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(6, 2, 6)));
        try {
            server.getPlayerList().placeNewPlayer(connection, actor);
            actor.teleportTo(home, origin.x, origin.y, origin.z, 36f, 12f);
            actor.setHealth(20.0f);
            var key = com.abovethememe.capability.sever.SeveredCapabilityProvider.CAPABILITY;
            var old = actor.getCapability(key);
            old.orElseThrow(AssertionError::new).getSeveredKeys().add("qa_water");
            actor.setDeltaMovement(-.08, 0, .14);
            h.assertTrue(cast(home, actor, AuthorCalligraphySpell.WATER), "Water must accept a live player");
            for (int tick = 0; tick < 10; ++tick) AbyssalOceanManager.tickServer(server);
            h.assertTrue(actor.level() == home && actor.getAirSupply() < 0,
                    "Undertow must drain air in the source world before the transfer");
            AbyssalOceanManager.tickServer(server);
            h.assertTrue(actor.level() == ocean && actor.getHealth() == 20.0f && ocean.getEntity(actor.getUUID()) == actor,
                    "Tick 11 must transfer the same living player to the deep sea");
            h.assertTrue(actor.getYRot() == 36 && actor.getXRot() == 12
                    && actor.getDeltaMovement().x < 0 && actor.getDeltaMovement().z > 0,
                    "plunge changed the passenger pose or heading");
            h.assertTrue(!old.isPresent() && actor.getCapability(key).orElseThrow(AssertionError::new)
                    .getSeveredKeys().contains("qa_water"), "stale or lost capability on transfer");
            h.assertTrue(Math.abs(actor.getY() - AbyssalOceanManager.ABYSSAL_SUBMERGE_Y) < 0.01,
                    "Submerge at the configured abyss depth");
            h.assertTrue(AuthorElementalSpellManager.beginElementalEffect(ocean, actor, null,
                    AuthorCalligraphySpell.WATER, actor.getUUID(), null, actor.position(), actor.blockPosition(),
                    11L, AuthorElementalSpellManager.DeathTargetInfo.NONE), "Recasting water must begin the return");
            for (int tick = 0; tick < 4; ++tick) AbyssalOceanManager.tickServer(server);
            h.assertTrue(actor.level() == ocean, "Return transition must respect the five-tick warmup");
            AbyssalOceanManager.tickServer(server);
            h.assertTrue(actor.level() == home && actor.position().distanceToSqr(origin) < 1e-6
                    && actor.isAlive() && actor.getDeltaMovement().lengthSqr() < 1e-6,
                    "Return must restore the original world and position without residual undertow");
            h.assertTrue(actor.getCapability(key).orElseThrow(AssertionError::new).getSeveredKeys().contains("qa_water"),
                    "return lost severed data");
            h.assertTrue(!AbyssalOceanManager.returnFromOcean(ocean, actor), "Return tickets must be single-use");
            // A delayed death notification for an already-respawned player is not a teleport request.
            long now = System.currentTimeMillis();
            CalligraphyDeathLedger.recordDeath(home, actor, now);
            h.assertTrue(CalligraphyDeathLedger.consumeEligibleDeaths(home, origin, 36, now, 512).stream()
                    .noneMatch(record -> actor.getUUID().equals(record.playerUuid())),
                    "A living player cannot be recalled again via an old death record");
        } finally {
            if (server.getPlayerList().getPlayer(actor.getUUID()) == actor) server.getPlayerList().remove(actor);
            channel.finishAndReleaseAll();
            AuthorElementalSpellManager.clearAll();
            AbyssalOceanManager.clearRuntime();
            CalligraphyDeathLedger.clearRuntime();
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "brush_fire_wind_timing", timeoutTicks = 80)
    public static void fireAndWindRespectOpeningDamageAndFinale(GameTestHelper h) {
        var level = h.getLevel();
        // As in BrushImpactGameTest, wait before spawning or advancing either spell, never retry a cast.
        for (int i : new int[]{5, 6}) {
            var pos = h.absolutePos(new BlockPos(i, 2, i));
            if (!level.isPositionEntityTicking(pos)) {
                if (h.getTick() >= 40) h.fail("Brush target chunk not entity-ticking at " + pos);
                else h.runAfterDelay(1, () -> fireAndWindRespectOpeningDamageAndFinale(h));
                return;
            }
        }
        var blaze = h.spawnWithNoFreeWill(EntityType.BLAZE, 5, 2, 5);
        blaze.setHealth(10.0f);
        BlockPos grass = blaze.blockPosition().below();
        level.setBlock(grass, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        try {
            h.assertTrue(cast(level, blaze, AuthorCalligraphySpell.FIRE), "Fire must accept a fire-immune mob");
            float hp = blaze.getHealth();
            advance(level, 9);
            h.assertTrue(blaze.getHealth() == hp, "Fire must not burn away health during the opening");
            advance(level, 1);
            h.assertTrue(blaze.isAlive() && blaze.getHealth() < hp, "First ash pulse must land on tick 10");
            float afterFirstPulse = blaze.getHealth();
            advance(level, 4);
            h.assertTrue(blaze.getHealth() == afterFirstPulse,
                    "Burning terrain must not add a second hit to the ash victim on tick 14");
            advance(level, 76);
            h.assertTrue(level.getBlockState(grass).isAir() && blaze.isAlive() && blaze.getHealth() > 0,
                    "Grass must burn while a 10 HP victim survives the overlapping fire through tick 90");
            advance(level, 5);
            h.assertTrue(blaze.isAlive(), "Ash target must survive until the finale");
            advance(level, 1);
            h.assertTrue(!blaze.isAlive(), "Ash must finish the victim on tick 96");
            var wind = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 6, 2, 6);
            // Phayriosis Reborn can mark a mob on spawn and replace it below half health on LivingHurt.
            // Use its uninfected baseline on this one zombie. All damage and event handlers remain live.
            var infection = ForgeRegistries.ATTRIBUTES.getValue(ResourceLocation.tryParse("phayriosisreborn:phayriava"));
            var mark = infection == null ? null : wind.getAttribute(infection);
            double initialMark = mark == null ? 0.0 : mark.getBaseValue();
            if (mark != null) mark.setBaseValue(0.0);
            h.assertTrue(mark == null || mark.getBaseValue() == 0.0, "Wind control must start uninfected");
            hp = wind.getHealth();
            h.assertTrue(wind.getMaxHealth() == 20.0f && hp == 20.0f, "Wind control must start at 20/20 HP");
            AboveTheMemeMod.LOGGER.info("BRUSH_WIND_CONTROL entity=minecraft:zombie hp={} max_hp={} phayriava={} baseline={}",
                    hp, wind.getMaxHealth(), mark == null ? "absent" : initialMark, mark == null ? "absent" : mark.getBaseValue());
            h.assertTrue(cast(level, wind, AuthorCalligraphySpell.WIND), "Wind must start");
            advance(level, 11);
            h.assertTrue(wind.getHealth() == hp && wind.getDeltaMovement().length() > 0.3,
                    "Wind must lift the target before its first damage pulse");
            advance(level, 1);
            h.assertTrue(wind.isAlive() && wind.getHealth() < hp, "First flay must land on tick 12");
            advance(level, 91);
            h.assertTrue(wind.isAlive(), "Wind target must survive until the finale");
            float beforeFinale = wind.getHealth();
            advance(level, 1);
            h.assertTrue(!wind.isAlive(), "Wind must finish on tick 104");
            AboveTheMemeMod.LOGGER.info("BRUSH_FIRE_WIND_PASS fire_finale=96 wind_first=12 wind_hp_at_103={} wind_finale=104",
                    beforeFinale);
        } finally {
            AuthorElementalSpellManager.clearAll();
            AuthorRollbackManager.clearAll();
            CalligraphyDeathLedger.clearRuntime();
        }
        h.succeed();
    }

    @GameTest(template="arena",batch="brush_conversion",timeoutTicks=90)
    public static void windFindsReplacementAfterModConversion(GameTestHelper h) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("phayriosisreborn")) {
            h.succeed();
            return;
        }
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(6,2,6));
        if (!level.isPositionEntityTicking(pos)) {
            if (h.getTick()>=50) h.fail("Conversion test area did not start ticking");
            else h.runAfterDelay(1,()->windFindsReplacementAfterModConversion(h));
            return;
        }
        var source=h.spawnWithNoFreeWill(EntityType.ZOMBIE,6,2,6);
        try {
            h.assertTrue(cast(level,source,AuthorCalligraphySpell.WIND),"Wind must catch the initial mob");
            advance(level,11);
            h.assertTrue(source.isAlive() && source.getDeltaMovement().length()>.3,"Initial target escaped");
            // Trigger the actual mod replacement at a known time. Do not rely on a random low-HP event.
            var convert=Class.forName("net.mcreator.phayriosisreborn.procedures.ConversionProcedure")
                    .getMethod("execute",net.minecraft.world.level.LevelAccessor.class,double.class,double.class,
                            double.class,net.minecraft.world.entity.Entity.class);
            // Phase one sometimes creates a corpse block instead of an entity. Exercise the mod's
            // live-entity branch deterministically, restoring the isolated world setting before any tick.
            var worldVars=Class.forName("net.mcreator.phayriosisreborn.network.PhayriosisrebornModVariables$WorldVariables");
            var vars=worldVars.getMethod("get",net.minecraft.world.level.LevelAccessor.class).invoke(null,level);
            var phase=worldVars.getField("phayriosis_phase");
            double initialPhase=phase.getDouble(vars);
            try {
                phase.setDouble(vars,2.0);
                convert.invoke(null,level,source.getX(),source.getY(),source.getZ(),source);
            } finally {
                phase.setDouble(vars,initialPhase);
            }
            h.assertTrue(phase.getDouble(vars)==initialPhase,"Conversion test leaked a world setting");
            var type=ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse("phayriosisreborn:converted_human"));
            var occupants=level.getEntitiesOfClass(LivingEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(2),
                    entity->entity.isAlive() && entity.getType()==type);
            h.assertTrue(source.isRemoved() && occupants.size()==1,"Expected one actual replacement, removed="+source.isRemoved()+" count="+occupants.size());
            var successor=occupants.get(0);
            h.assertTrue(!source.getUUID().equals(successor.getUUID()),"Expected new identity");
            float hp=successor.getHealth();
            advance(level,1);
            h.assertTrue(successor.isAlive() && successor.getDeltaMovement().length()>.3 && successor.getHealth()<hp,
                    "Wind did not reacquire and affect the new entity");
            float after=successor.getHealth();
            advance(level,91);
            h.assertTrue(successor.isAlive(),"Converted target died before the wind finale");
            advance(level,1);
            h.assertTrue(!successor.isAlive(),"Converted target survived the wind finale");
            AboveTheMemeMod.LOGGER.info("BRUSH_CONVERSION_PASS source=zombie replacement=phayriosisreborn:converted_human phase=2 restored={} converted=11 reacquired=12 hp={}->{} finale=104",initialPhase,hp,after);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not invoke the installed conversion procedure",e);
        } finally {
            AuthorElementalSpellManager.clearAll();
            AuthorRollbackManager.clearAll();
            CalligraphyDeathLedger.clearRuntime();
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "brush_lightning_death_timing", timeoutTicks = 80)
    public static void lightningAndBlockDeathHaveDistinctImpactTicks(GameTestHelper h) {
        var level = h.getLevel();
        var victim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 6, 2, 6);
        var floor = victim.blockPosition().below();
        try {
            level.setBlock(floor, Blocks.STONE.defaultBlockState(), 3);
            h.assertTrue(cast(level, victim, AuthorCalligraphySpell.LIGHTNING), "Lightning must start");
            advance(level, 33);
            h.assertTrue(victim.isAlive() && level.getBlockState(floor).is(Blocks.STONE),
                    "Lightning cannot leave a crater before touchdown");
            advance(level, 1);
            h.assertTrue(!victim.isAlive() && level.getBlockState(floor).isAir(), "Lightning lands on tick 34");
            advance(level, 86);
            var root = floor.above(4);
            level.setBlock(root, Blocks.COPPER_BLOCK.defaultBlockState(), 3);
            level.setBlock(root.east(), Blocks.COPPER_BLOCK.defaultBlockState(), 3);
            level.setBlock(root.west(), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            var death = new AuthorElementalSpellManager.DeathTargetInfo(AuthorElementalSpellManager.DeathMode.BLOCK,
                    null, root, level.getBlockState(root), "@raw:Death", "Death");
            h.assertTrue(AuthorElementalSpellManager.beginElementalEffect(level, null, null, AuthorCalligraphySpell.DEATH,
                    UUID.randomUUID(), null, Vec3.atCenterOf(root), root, 12L, death), "Block death must begin");
            advance(level, 11);
            h.assertTrue(level.getBlockState(root).is(Blocks.COPPER_BLOCK), "Block must remain until tick 12");
            advance(level, 1);
            h.assertTrue(level.getBlockState(root).isAir() && !level.getBlockState(root.east()).isAir(),
                    "The designated block must disappear first");
            advance(level, 2);
            h.assertTrue(level.getBlockState(root.east()).isAir() && level.getBlockState(root.west()).is(Blocks.GOLD_BLOCK),
                    "Only matching neighbors should dissolve in the subsequent wave");
            advance(level, 46);
            var undo = AuthorRollbackManager.undoRegion(level, root, 3, 120, null);
            h.assertTrue(undo.blocksRestored() >= 2 && level.getBlockState(root).is(Blocks.COPPER_BLOCK)
                    && level.getBlockState(root.east()).is(Blocks.COPPER_BLOCK), "Undo must restore the block cluster");
        } finally {
            AuthorElementalSpellManager.clearAll();
            AuthorRollbackManager.clearAll();
            CalligraphyDeathLedger.clearRuntime();
        }
        h.succeed();
    }
}
