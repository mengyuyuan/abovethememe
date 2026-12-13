package com.abovethememe.core.dayun;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.core.conceptknife.TraitReactions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** The vanilla menu is the session and the actual lectern page is the player's address.
 * No stored copy of the player, no virtual book inventory and no reconnect lock. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BookBinding {
    private BookBinding() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void open(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND
                || !event.getItemStack().isEmpty() || event.getUseBlock() == net.neoforged.neoforge.common.util.TriState.FALSE
                || player.isShiftKeyDown() || player.isSpectator()) return;
        var level = player.serverLevel();
        BlockPos pos = event.getPos();
        if (!(level.getBlockEntity(pos) instanceof LecternBlockEntity desk) || !desk.hasBook()) return;
        var flat = Flat2dCapabilityProvider.get(player).orElse(null);
        if (flat == null || !TraitReactions.canBind(player, flat, true) || !available(player, pos)) return;
        if (player.openMenu(desk).isEmpty()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        bind(player, desk);
    }

    private static boolean available(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        return player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isVehicle()
                && !PlayerBlockCaptivityManager.isPlayerCaptive(player)
                && LivingLiquefactionHandler.getLiquidForm(player) == LivingLiquefactionHandler.LIQUID_NONE
                && pos.distToCenterSqr(player.position()) < 25 && level.mayInteract(player, pos)
                && level.noCollision(player, new AABB(pos.above()).expandTowards(0, 1, 0).deflate(.01));
    }

    public static boolean bind(ServerPlayer player, LecternBlockEntity desk) {
        var flat = Flat2dCapabilityProvider.get(player).orElse(null);
        var pos = desk.getBlockPos();
        if (flat == null || !TraitReactions.canBind(player, flat, desk.hasBook()) || !available(player, pos)
                || player.serverLevel().getBlockEntity(pos) != desk || !sameBook(player, desk)) return false;
        Flat2dPhysicsHandler.clearManagedNoGravity(player);
        flat.setSurfaceMode(SurfaceMode.BOUND_BOOK);
        flat.setAttachedBlockPos(pos);
        flat.setAttachedFace(desk.getBlockState().getValue(LecternBlock.FACING));
        Flat2dPhysicsHandler.setManagedNoGravity(player, true);
        Flat2dCapabilityEvents.syncToClient(player);
        follow(player, flat, desk.getPage());
        return true;
    }

    private static boolean sameBook(ServerPlayer player, LecternBlockEntity desk) {
        return player.containerMenu instanceof LecternMenu menu && menu.stillValid(player)
                && desk.hasBook() && menu.getBook() == desk.getBook();
    }

    private static void follow(ServerPlayer player, IFlat2dCapability flat, int page) {
        var right = flat.getAttachedFace().getCounterClockWise();
        double side = (page & 1) == 0 ? -.15 : .15;
        var point = Vec3.atCenterOf(flat.getAttachedBlockPos())
                .add(right.getStepX() * side, .66, right.getStepZ() * side);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        if (player.position().distanceToSqr(point) < .0004) return;
        if (player instanceof FakePlayer) player.setPos(point);
        else player.connection.teleport(point.x, point.y, point.z, player.getYRot(), player.getXRot());
        player.serverLevel().sendParticles(ParticleTypes.ENCHANT, point.x, point.y + .08, point.z,
                8, .1, .07, .1, .02);
    }

    static void tick(ServerPlayer player, IFlat2dCapability flat) {
        var level = player.serverLevel();
        var pos = flat.getAttachedBlockPos();
        if (player.isShiftKeyDown() || !available(player, pos) || !TraitReactions.canBind(player, flat, true)
                || !level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof LecternBlockEntity desk)
                || !sameBook(player, desk)) {
            detach(player, flat);
            return;
        }
        follow(player, flat, desk.getPage());
    }

    private static void detach(ServerPlayer player, IFlat2dCapability flat) {
        flat.setSurfaceMode(SurfaceMode.STANDING_PAPER);
        flat.setAttachedBlockPos(BlockPos.ZERO);
        flat.setAttachedFace(Direction.UP);
        Flat2dPhysicsHandler.clearManagedNoGravity(player);
        Flat2dCapabilityEvents.syncToClient(player);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            Flat2dCapabilityProvider.get(player).ifPresent(flat -> {
                if (flat.getSurfaceMode() == SurfaceMode.BOUND_BOOK) detach(player, flat);
            });
    }
}
