package com.abovethememe.photo;

import net.minecraft.commands.Commands;
import com.abovethememe.core.conceptknife.ConceptRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.*;
import net.minecraftforge.event.entity.player.*;

@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid="abovethememe")
public final class PhotoEvents {
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void sound(net.minecraftforge.event.PlayLevelSoundEvent e) {
        if (!(e.getLevel() instanceof ServerLevel) || e.getSound()==null || !e.getSound().isBound()) return;
        var point=e instanceof net.minecraftforge.event.PlayLevelSoundEvent.AtEntity at?at.getEntity().position():
                e instanceof net.minecraftforge.event.PlayLevelSoundEvent.AtPosition pos?pos.getPosition():null;
        if (point!=null) PhotoCues.sound(e.getLevel(),point,e.getSound().value(),e.getSource(),e.getNewVolume(),e.getNewPitch());
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void detonate(net.minecraftforge.event.level.ExplosionEvent.Detonate e) {
        var event=e.getExplosion();
        PhotoCues.burst(e.getLevel(),event,event.getPosition(),
                ((com.abovethememe.mixin.PhotoExplosionAccess)event).above$photoRadius());
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void impact(net.minecraftforge.event.entity.ProjectileImpactEvent e) {
        PhotoCues.object(e.getProjectile(),"Impact",e.getRayTraceResult().getLocation());
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void breed(net.minecraftforge.event.entity.living.BabyEntitySpawnEvent e) {
        var history=PhotoCues.recording(e.getParentA().level());
        if (history!=null && e.getChild()!=null) history.newborns.add(e.getChild());
    }
    @SubscribeEvent public static void start(ServerStartedEvent e) { Photos.start(e.getServer()); }
    @SubscribeEvent public static void stop(ServerStoppingEvent e) { Photos.stop(); }
    @SubscribeEvent public static void loaded(net.minecraftforge.event.level.ChunkEvent.Load e) {
        if (e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk)
            TrailColumns.event(chunk,false);
    }
    @SubscribeEvent public static void unloaded(net.minecraftforge.event.level.ChunkEvent.Unload e) {
        if (e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk)
            TrailColumns.event(chunk,true);
    }
    @SubscribeEvent public static void tick(net.minecraftforge.event.TickEvent.ServerTickEvent e) {
        if (e.phase!=net.minecraftforge.event.TickEvent.Phase.END) return;
        if (Photos.current!=null) Photos.current.tick();
    }
    @SubscribeEvent public static void copySettings(PlayerEvent.Clone e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            var previous=e.getOriginal().getPersistentData();
            for (String key:new String[]{"OobBefore","OobAfter"})
                if (previous.contains(key)) p.getPersistentData().putInt(key,previous.getInt(key));
        }
    }
    @SubscribeEvent public static void watch(net.minecraftforge.event.level.ChunkWatchEvent.Watch e) {
        if (Photos.current!=null && e.getLevel()==Photos.current.server.overworld()) Photos.current.sites.watch(e.getChunk());
    }
    @SubscribeEvent public static void left(net.minecraftforge.event.entity.EntityLeaveLevelEvent e) {
        if (!(e.getEntity() instanceof net.minecraft.world.entity.Mob mob)) return;
        var history=PhotoCues.recording(e.getLevel());
        if (history!=null) history.animals.leave(mob.getUUID(),e.getLevel().getGameTime());
    }
    // The album owns the studio replicas. Do not duplicate them from vanilla region files.
    @SubscribeEvent public static void load(net.minecraftforge.event.entity.EntityJoinLevelEvent e) {
        if (Photos.current!=null && e.getLevel() instanceof ServerLevel sl &&
                Photos.current.server==sl.getServer() && sl.getServer().isSameThread()) {
            Photos.current.exits.joined(e.getEntity());
            Photos.current.sites.joined(e.getEntity());
            if (sl==Photos.current.server.overworld()) {
                var history=Photos.current.history;
                history.props.join(e.getEntity(),!e.loadedFromDisk());
                if (e.getEntity() instanceof net.minecraft.world.entity.Mob mob && history.animals.returning(mob.getUUID()))
                    history.changedLooks.add(mob.getUUID());
            }
            if (!e.loadedFromDisk() && e.getEntity() instanceof net.minecraft.world.entity.LightningBolt bolt)
                PhotoCues.lightning(bolt);
        }
        if (e.loadedFromDisk() && e.getLevel().dimension()==Photos.STUDIO &&
                !(e.getEntity() instanceof net.minecraft.world.entity.player.Player)) e.setCanceled(true);
    }
    @SubscribeEvent public static void moved(net.minecraftforge.event.entity.EntityEvent.EnteringSection e) {
        if (Photos.current!=null && e.didChunkChange() && e.getEntity() instanceof ServerPlayer p &&
                p.level().dimension()==Photos.STUDIO && p.getPersistentData().hasUUID(Photos.IN)) {
            var film=Photos.current.album.active.get(p.getPersistentData().getUUID(Photos.IN));
            if (film!=null && p.getPersistentData().getInt("OobStudioX")==film.dx && p.getPersistentData().getInt("OobStudioZ")==film.dz &&
                    !film.contains(e.getNewPos().center())) Photos.lose(p,film);
        }
        if (Photos.current!=null && e.didChunkChange() && e.getEntity() instanceof net.minecraft.world.entity.LivingEntity actor &&
                actor.level() instanceof ServerLevel sl && sl==Photos.current.server.overworld()) {
            Photos.current.history.footstep(actor.getUUID(),sl.getGameTime(),e.getNewPos().chunk().toLong());
        }
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer) {
            if (e.getTarget() instanceof ServerPlayer other) Finger.sendTo(viewer,other);
            Finger.status(viewer,e.getTarget());
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && Photos.current!=null) {
            Photos.current.exits.carrier(p);
            PhotoActions.disconnect(p);
            Photos.current.departing(p,Photos.current.inside(p));
        }
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && Photos.current!=null) Photos.current.exits.carrier(p);
    }
    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && Photos.current!=null) {
            Photos.current.album.sync(p);
            Finger.sync(p);
            Finger.status(p,p);
        }
    }
    @SubscribeEvent public static void frame(PlayerInteractEvent.EntityInteract e) {
        if (e.getTarget() instanceof net.minecraft.world.entity.decoration.ItemFrame frame &&
                e.getEntity() instanceof ServerPlayer p && PhotoMounts.interact(p,frame,e.getItemStack())) {
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void graft(PlayerInteractEvent.RightClickItem e) {
        var stack=e.getItemStack();
        if (!(stack.getItem() instanceof PhotoPaper) && PhotoCatalog.id(stack)!=null) {
            if (e.getEntity() instanceof ServerPlayer p) PhotoActions.open(p,stack);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
            return;
        }
        if (stack.getItem() instanceof CameraItem || !PhotoCuts.camera(stack)) return;
        if (Photos.current!=null && e.getEntity() instanceof ServerPlayer p && !p.getCooldowns().isOnCooldown(stack.getItem())) {
            p.getCooldowns().addCooldown(stack.getItem(),12);
            PhotoActions.begin(p,stack,false,null);
        }
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        e.setCanceled(true);
    }
    @SubscribeEvent public static void openContainer(PlayerContainerEvent.Open e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PhotoSites.menu(p,e.getContainer(),true);
            if (Photos.current!=null) Photos.current.history.observe(p,e.getContainer(),false);
        }
    }
    @SubscribeEvent public static void closeContainer(PlayerContainerEvent.Close e) {
        if (Photos.current==null || !(e.getEntity() instanceof ServerPlayer p) || p.level()==Photos.current.studio()) return;
        Photos.current.history.observe(p,e.getContainer(),true);
        PhotoSites.menu(p,e.getContainer(),false);
        // Double chests report a compound inventory. Each changed half supplies
        // its own position via FrameHistory.inventory, even with hopper transfers.
        for (var slot:e.getContainer().slots) if (slot.container instanceof net.minecraft.world.entity.Entity carrier)
            Photos.current.exits.stack(slot.getItem(),p.serverLevel(),carrier.position());
    }
    @SubscribeEvent public static void click(PlayerInteractEvent.RightClickBlock e) {
        if (Photos.current==null || !(e.getLevel() instanceof ServerLevel level)) return;
        if (e.getEntity() instanceof ServerPlayer p && ConceptRules.key(e.getItemStack()).equals("photo:guest") &&
                PhotoMounts.lookup(level,e.getPos())!=null) {
            ConceptRules.apply(ConceptRules.block(p,e.getPos()),e.getItemStack());
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
            return;
        }
        if (e.getEntity() instanceof ServerPlayer p && !ConceptRules.special(e.getItemStack()) &&
                !e.getItemStack().is(com.abovethememe.registry.ModItems.CONCEPT_KNIFE.get()) && PhotoMounts.open(p,e.getPos())) {
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
            return;
        }
        if (e.getEntity() instanceof ServerPlayer p) Photos.current.history.handle(p,e.getPos());
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void observeCommand(net.minecraftforge.event.CommandEvent e) {
        PhotoMotion.command(e.getParseResults());
    }
    @SubscribeEvent public static void command(RegisterCommandsEvent e) {
        var root=Commands.literal("oobphoto");
        for (String op:java.util.List.of("reset","time","exit")) {
            root.then(Commands.literal(op).executes(c -> PhotoActions.command(c.getSource().getPlayerOrException(),op)));
        }
        e.getDispatcher().register(root);
    }
}
