package com.abovethememe.fabric;

import com.abovethememe.fabric.Events.*;
import com.abovethememe.fabric.Events.TickEvent.Phase;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class CommonInit {
    private static final Bus BUS=Platform.EVENT_BUS;
    private CommonInit() {}
    public static void install() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> Platform.server=server);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            BUS.post(new TagsUpdatedEvent());
            BUS.post(new ServerStartedEvent(server));
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> BUS.post(new ServerStoppingEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            try { BUS.post(new ServerStoppedEvent(server)); }
            finally { Platform.server=null; }
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server,resources,ok)-> {
            if (ok) BUS.post(new TagsUpdatedEvent());
        });
        BUS.post(new AddReloadListenerEvent(listener->Reload.register(PackType.SERVER_DATA,listener)));
        CommandRegistrationCallback.EVENT.register((dispatcher,access,env)->BUS.post(new RegisterCommandsEvent(dispatcher)));
        ServerWorldEvents.LOAD.register((server,level) -> BUS.post(new LevelEvent.Load(level)));
        ServerWorldEvents.UNLOAD.register((server,level) -> BUS.post(new LevelEvent.Unload(level)));
        ServerChunkEvents.CHUNK_LOAD.register((level,chunk) -> BUS.post(new ChunkEvent.Load(chunk)));
        ServerChunkEvents.CHUNK_UNLOAD.register((level,chunk) -> BUS.post(new ChunkEvent.Unload(chunk)));
        if (!GameVersion.MODERN) {
            ServerTickEvents.START_SERVER_TICK.register(server -> BUS.post(new TickEvent.ServerTickEvent(server,Phase.START)));
            ServerTickEvents.START_WORLD_TICK.register(level -> BUS.post(new TickEvent.LevelTickEvent(level,Phase.START)));
        }
        ServerTickEvents.END_SERVER_TICK.register(server -> BUS.post(new TickEvent.ServerTickEvent(server,Phase.END)));
        ServerTickEvents.END_WORLD_TICK.register(level -> BUS.post(new TickEvent.LevelTickEvent(level,Phase.END)));
        ServerPlayConnectionEvents.JOIN.register((net,sender,server) -> BUS.post(new PlayerEvent.PlayerLoggedInEvent(net.player)));
        ServerPlayConnectionEvents.DISCONNECT.register((net,server) -> BUS.post(new PlayerEvent.PlayerLoggedOutEvent(net.player)));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player,from,to) ->
                BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player)));
        ServerPlayerEvents.COPY_FROM.register((old,next,alive) -> {
            var root=old.oob$tag();
            if (root.contains("PlayerPersisted",10)) next.oob$tag().put("PlayerPersisted",root.getCompound("PlayerPersisted").copy());
            BUS.post(new PlayerEvent.Clone(next,old,!alive));
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old,next,alive)->BUS.post(new PlayerEvent.PlayerRespawnEvent(next,alive)));
        EntityTrackingEvents.START_TRACKING.register((target,player)->BUS.post(new PlayerEvent.StartTracking(player,target)));
        ServerEntityEvents.ENTITY_UNLOAD.register((e,level)->BUS.post(new EntityLeaveLevelEvent(e)));
        UseItemCallback.EVENT.register((player,level,hand)-> {
            var stack=player.getItemInHand(hand);
            if(player.isSpectator()) return InteractionResultHolder.pass(stack);
            var event=BUS.fire(new PlayerInteractEvent.RightClickItem(player,hand));
            return new InteractionResultHolder<>(result(event),player.getItemInHand(hand));
        });
        UseEntityCallback.EVENT.register((player,level,hand,target,hit)-> {
            if(player.isSpectator()) return InteractionResult.PASS;
            return result(BUS.fire(hit!=null?
                    new PlayerInteractEvent.EntityInteractSpecific(player,hand,target):
                    new PlayerInteractEvent.EntityInteract(player,hand,target)));
        });
        AttackBlockCallback.EVENT.register((player,level,hand,pos,dir) -> {
            if(player.isSpectator()) return InteractionResult.PASS;
            var event=BUS.fire(new PlayerInteractEvent.LeftClickBlock(player,pos,PlayerInteractEvent.LeftClickBlock.Action.START));
            // A handled client click must still reach the authoritative server.
            return event.isCanceled()?InteractionResult.SUCCESS:InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((level,player,pos,state,be) ->
                !BUS.post(new BlockEvent.BreakEvent(level,pos,state,player)));
    }

    private static InteractionResult result(PlayerInteractEvent event) {
        if(!event.isCanceled()) return InteractionResult.PASS;
        var result=event.getCancellationResult();
        return result==InteractionResult.PASS?InteractionResult.SUCCESS:result;
    }

    public static boolean entering(Entity e,boolean loaded) {
        return BUS.post(new EntityJoinLevelEvent(e,loaded)) && !(e instanceof Player);
    }
}
