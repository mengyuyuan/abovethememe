package com.abovethememe.core.egg;

import com.abovethememe.core.conceptknife.BladeRules;
import com.abovethememe.network.EggMouthPacket;
import com.abovethememe.network.EggAction;
import com.abovethememe.network.EggDelivery;
import com.abovethememe.network.EggUpload;
import com.abovethememe.network.EggSignal;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.ModItems;
import com.abovethememe.item.ContainmentBoxItem;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static com.abovethememe.network.EggSignal.*;

/** One pair per world. Neither player approval nor a render request survives a change of wearer. */
public final class EggBond {
    private static final TicketType<ChunkPos> LISTENING = TicketType.create("abovethememe_egg",
            Comparator.comparingLong(ChunkPos::toLong), 65);
    private EggBond() {}

    static final class Session {
        int epoch = ThreadLocalRandom.current().nextInt();
        final boolean[] approved = new boolean[2];
        final boolean[] share = new boolean[2];
        final EggPhoto.Assembly[] uploads = {new EggPhoto.Assembly(), new EggPhoto.Assembly()};
        final int[] uploading = new int[2], sent = new int[2], seen = new int[2];
        final long[] lastFrame = {-1,-1};
        final int[] frameCount = new int[2], frameBytes = new int[2];
        final BlockPos[] origins = new BlockPos[2];
        final long[] nextFrame = new long[2], freshUntil = new long[2];
        final int[] last = {-1,-1};
        final boolean[] paper = new boolean[2];
        final long[] tapAfter = new long[2], sayAfter = new long[2], viewAfter = new long[2];
        final String[] heard = {"",""};
        final int[] offlineTicks = new int[2];
        final EggResonance[] interaction = {new EggResonance(),new EggResonance()};
        final int[] distress = {-1,-1};
        final int[] ritual = new int[2];
        final ServerLevel[] ritualLevels = new ServerLevel[2];
        final BlockPos[] anchors = new BlockPos[2];
        void reset() {
            epoch++;
            Arrays.fill(approved, false);
            Arrays.fill(share, false);
            for (var upload : uploads) upload.clear();
            Arrays.fill(uploading,0);
            Arrays.fill(sent,0);
            Arrays.fill(seen,0);
            Arrays.fill(lastFrame,-1);
            Arrays.fill(origins,null);
            Arrays.fill(nextFrame, 0);
            Arrays.fill(freshUntil, 0);
            Arrays.fill(last, -1);
            Arrays.fill(paper,false);
            Arrays.fill(heard, "");
            Arrays.fill(offlineTicks, 0);
            Arrays.fill(viewAfter, 0);
            Arrays.fill(ritual, 0);
            Arrays.fill(anchors, null);
            Arrays.fill(ritualLevels, null);
            Arrays.fill(distress,-1);
            Arrays.fill(tapAfter,0);
            Arrays.fill(sayAfter,0);
            Arrays.setAll(interaction, i -> new EggResonance());
        }
    }

    private static void note(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.AQUA), true);
    }

    private static void give(LivingEntity recipient, ItemStack stack) {
        // A full creative inventory silently consumes items reported as successfully added.
        if (recipient instanceof Player p && p.getInventory().getFreeSlot() >= 0 && p.getInventory().add(stack)) return;
        if (!stack.isEmpty()) recipient.spawnAtLocation(stack);
    }

    // The active shell keeps its own metadata. Pack its partner only while both are loose.
    private static final String PARTNER = "abovethememe:entangled_shell";

    public static boolean paired(ItemStack shell) {
        if (!shell.is(ModItems.QUANTUM_EGG.get())) return false;
        var data = EggLedger.meta(shell, false);
        // A fresh creative or command stack is an unclaimed pair. Legacy issued shells have a seal.
        return data == null || !data.hasUUID(EggLedger.SEAL) || data.contains(PARTNER);
    }

    private static ItemStack pair(ItemStack first, ItemStack second) {
        EggLedger.meta(first, true).put(PARTNER, EggLedger.pack(second));
        return first;
    }

    static ItemStack partner(ItemStack first) {
        var data = EggLedger.meta(first, false);
        return data != null && data.contains(PARTNER, 10)
                ? EggLedger.unpack(data.getCompound(PARTNER)) : ItemStack.EMPTY;
    }

    public static boolean awaken(ServerPlayer p, ItemStack eggs, ItemStack echo) {
        if (!p.isAlive() || p.isSpectator() || !eggs.is(Items.EGG) || eggs.getCount() < 2
                || !echo.is(Items.ECHO_SHARD)) return false;
        var book = EggLedger.get(p.server);
        if (!book.seats[0].isEmpty() || !book.seats[1].isEmpty()) {
            note(p, "两枚蛋已经在这个世界上了。");
            return false;
        }
        eggs.shrink(2);
        echo.shrink(1);
        give(p, pair(book.issue(0, ItemStack.EMPTY), book.issue(1, ItemStack.EMPTY)));
        note(p, "两声轻响。对空右键含一枚，再用手里剩下的那枚右键同伴。");
        return true;
    }

    private static boolean near(ServerPlayer p, LivingEntity e) {
        return p.isAlive() && !p.isSpectator() && e.isAlive() && !e.isRemoved() && !e.isSpectator()
                && e.level() == p.level() && (e == p || p.distanceToSqr(e) <= 25 && p.hasLineOfSight(e));
    }

    public static boolean place(ServerPlayer actor, LivingEntity host, ItemStack stack) {
        if (!near(actor, host) || host instanceof Player && !(host instanceof ServerPlayer)) return false;
        var book = EggLedger.get(actor.server);
        if (book.occupied(host.getUUID())) { note(actor, "嘴里已经有一枚了。"); return false; }
        int i = book.free(stack);
        if (i < 0) { note(actor, "两枚真蛋各有归属，这一枚没有回声。"); return false; }
        var other = book.seats[1-i];
        if (other.hasUUID("host") && !other.getBoolean("player") && !(host instanceof Player)) {
            note(actor, "还需要一位玩家听见它的心声。");
            return false;
        }
        var data = EggLedger.meta(stack, false);
        var spare = partner(stack);
        if (data != null && data.contains(PARTNER)
                && (book.free(spare) != 1-i || paired(spare))) return false;
        // Remember the exact slot before consumption. A single loose shell has no partner.
        var hand = actor.getMainHandItem() == stack ? InteractionHand.MAIN_HAND
                : actor.getOffhandItem() == stack ? InteractionHand.OFF_HAND : null;
        if (hand != null && other.isEmpty() && paired(stack)) {
            spare = book.issue(1-i, ItemStack.EMPTY);
            other = book.seats[1-i];
        }
        if (host.isUsingItem()) host.stopUsingItem();
        var physical = book.issue(i, stack);
        EggLedger.meta(physical, true).remove(PARTNER);
        var seat = book.seats[i];
        // Consume the preset only on successful placement, before this pair's first sample.
        // The stored shell must be neutral if later returned or severed.
        if (preset(physical)) {
            EggLedger.meta(physical,true).remove(PRESET);
            if (host instanceof Player) seat.putBoolean(WATCH_FLAG,true);
        }
        seat.put("item", EggLedger.pack(physical));
        seat.putUUID("host", host.getUUID());
        seat.putUUID("giver", actor.getUUID());
        seat.putBoolean("player", host instanceof Player);
        remember(book, seat, host);
        var identity=host.getPersistentData();
        if (host.level().dimension()==com.abovethememe.photo.Photos.STUDIO &&
                identity.hasUUID("OobPhotoRole") && identity.hasUUID("OobPhotoRoom"))
            enterPhoto(host,identity.getUUID("OobPhotoRoom"),identity.getUUID("OobPhotoRole"));
        stack.shrink(1);
        if (hand != null) actor.setItemInHand(hand, spare);
        else if (!spare.isEmpty()) give(actor, spare);
        book.session.reset();
        // The second egg connects the pair. Inventory images remain separate from the bond.
        if (other.hasUUID("host")) {
            if (!seat.getBoolean("player") || !other.getBoolean("player")) {
                seat.remove(WATCH_FLAG);
                other.remove(WATCH_FLAG);
            }
            for (var end : book.seats) end.putBoolean("bound",true);
            book.setDirty();
        }
        mouth(host,true);
        com.abovethememe.photo.PhotoGesture.mouth(host,true);
        if (host instanceof ServerPlayer p) note(p,book.locked() ? "听见另一端的呼吸了。" : "另一枚蛋在等着回应。");
        else note(actor,"它含住了蛋。");
        return true;
    }

    static void mouth(LivingEntity host, boolean held) {
        if (host != null) ModNetwork.sendToTracking(host,new EggMouthPacket(host.getId(),host.getUUID(),held));
        if (!held && host!=null) com.abovethememe.photo.PhotoGesture.mouth(host,false);
    }

    /** Snapshot the two visible shells once per sampling tick. */
    public static void visibleMouths(MinecraftServer server,Set<UUID> visible) {
        for (var seat:EggLedger.get(server).seats)
            if (seat.hasUUID("host") && !seat.getBoolean("silent")) visible.add(seat.getUUID("host"));
    }

    // The menu returns one actual shell via the normal knife result. Only occupied seats
    // are reissued, so a loose shell, a sealed case and a replayed menu can never duplicate one.
    static ItemStack sever(ServerPlayer actor, LivingEntity host, String key) {
        var book = EggLedger.get(actor.server);
        int i = book.index(host.getUUID());
        if (i < 0 || !EggCord.key(book,i).equals(key)) return ItemStack.EMPTY;
        var other = book.seats[1-i];
        boolean linked = book.locked();
        var peer = linked ? find(actor.server,other,false) : null;
        var shell = book.issue(i,EggLedger.unpack(book.seats[i].getCompound("item")));
        if (linked) pair(shell, book.issue(1-i, EggLedger.unpack(other.getCompound("item"))));
        else rejoin(book, i, actor, shell);
        book.session.reset();
        for (var end : new LivingEntity[]{host,peer}) {
            mouth(end,false);
            if (end instanceof ServerPlayer p)
                ModNetwork.sendToPlayer(p,new EggSignal(book.session.epoch,CLEAR,false,"",false,null));
        }
        return shell;
    }

    private static void remember(EggLedger book, CompoundTag seat, LivingEntity host) {
        String dimension = host.level().dimension().location().toString();
        long chunk = host.chunkPosition().toLong();
        if (!dimension.equals(seat.getString("dimension")) || chunk != seat.getLong("chunk")) {
            seat.putString("dimension", dimension);
            seat.putLong("chunk", chunk);
            book.setDirty();
        }
    }

    public static boolean wearing(LivingEntity host) {
        return host.level() instanceof ServerLevel level && EggLedger.get(level.getServer()).occupied(host.getUUID());
    }

    // Only the ledger of the current save can sign a resident. A UUID written in a
    // photo, clipboard or item is never enough to claim an existing entanglement.
    public static void enterPhoto(LivingEntity host,UUID photo,UUID resident) {
        if (host instanceof Player || !(host.level() instanceof ServerLevel sl)) return;
        var book=EggLedger.get(sl.getServer());
        int i=book.index(host.getUUID());
        if (i<0) return;
        var seat=book.seats[i];
        if (seat.getBoolean("silent") || seat.getBoolean("player")) return;
        if (seat.hasUUID("photo") && seat.getUUID("photo").equals(photo) &&
                seat.hasUUID("resident") && seat.getUUID("resident").equals(resident)) return;
        seat.putUUID("photo",photo);
        seat.putUUID("resident",resident);
        book.setDirty();
    }

    public static void arriveFromPhoto(LivingEntity host,UUID photo,UUID resident,boolean outside) {
        if (host instanceof Player || !(host.level() instanceof ServerLevel sl)) return;
        var book=EggLedger.get(sl.getServer());
        for (var seat:book.seats) {
            if (!seat.hasUUID("host") || seat.getBoolean("player") || seat.getBoolean("silent") ||
                    !seat.hasUUID("photo") || !photo.equals(seat.getUUID("photo")) ||
                    !seat.hasUUID("resident") || !resident.equals(seat.getUUID("resident"))) continue;
            seat.putUUID("host",host.getUUID());
            if (outside) {
                seat.remove("photo");
                seat.remove("resident");
            }
            remember(book,seat,host);
            Arrays.fill(book.session.offlineTicks,0);
            Arrays.fill(book.session.last,-1);
            book.setDirty();
            mouth(host,true);
            return;
        }
    }

    private static LivingEntity find(MinecraftServer server, CompoundTag seat, boolean ticket) {
        if (!seat.hasUUID("host") || seat.getBoolean("silent")) return null;
        UUID id = seat.getUUID("host");
        if (seat.getBoolean("player")) return server.getPlayerList().getPlayer(id);
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(id) instanceof LivingEntity e && !(e instanceof Player)) return e;
        }
        if (ticket && !seat.hasUUID("photo")) for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().location().toString().equals(seat.getString("dimension"))) {
                var pos = new ChunkPos(seat.getLong("chunk"));
                level.getChunkSource().addRegionTicket(LISTENING, pos, 2, pos);
                break;
            }
        }
        return null;
    }

    // If a loose partner was passed to somebody else, leave it with its new owner.
    private static void rejoin(EggLedger book, int i, Player player, ItemStack shell) {
        var inv = player.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            var held = inv.getItem(slot);
            if (book.free(held) == 1-i && !paired(held)) {
                pair(shell, held);
                inv.setItem(slot, ItemStack.EMPTY);
                return;
            }
        }
    }

    private static void clear(EggLedger book, int i, LivingEntity recipient) {
        mouth(find(recipient.getServer(),book.seats[i],false),false);
        var stored = EggLedger.unpack(book.seats[i].getCompound("item"));
        var loose = book.issue(i, stored);
        if (recipient instanceof Player p) rejoin(book, i, p, loose);
        give(recipient, loose);
        book.session.reset();
        if (recipient instanceof ServerPlayer p && !book.occupied(p.getUUID()))
            ModNetwork.sendToPlayer(p, new EggSignal(book.session.epoch, CLEAR, false, "", false, null));
    }

    public static void died(LivingEntity host) {
        if (!(host.level() instanceof ServerLevel sl)) return;
        var book = EggLedger.get(sl.getServer());
        int i = book.index(host.getUUID());
        if (i < 0) return;
        if (book.locked()) {
            if (!(host instanceof Player)) {
                var seat = book.seats[i];
                if (seat.getBoolean("silent")) return;
                remember(book,seat,host);
                seat.remove("returned");
                seat.remove("knocks");
                seat.putLong("lastPos",host.blockPosition().asLong());
                seat.putString("lastWords",book.session.heard[1-i]);
                seat.putBoolean("silent", true);
                book.setDirty();
            }
            return;
        }
        if (!(host instanceof Player)) clear(book, i, host);
    }

    /** 「生」 gives the reconstructed body a new UUID. Only its own death record can inherit the shell. */
    public static void reconstructed(UUID original, LivingEntity body) {
        if (body instanceof Player || !available(body) || !(body.level() instanceof ServerLevel level)) return;
        var book = EggLedger.get(level.getServer());
        int i = book.index(original);
        if (i < 0 || !book.locked() || book.occupied(body.getUUID())) return;
        var seat = book.seats[i];
        if (seat.getBoolean("player") || !seat.getBoolean("silent")) return;
        seat.putUUID("host",body.getUUID());
        seat.remove("silent");
        seat.putBoolean("returned",true);
        seat.remove("lastPos");
        seat.remove("lastWords");
        remember(book,seat,body);
        mouth(body,true);
        com.abovethememe.photo.PhotoGesture.mouth(body,true);
        book.session.reset();
        book.setDirty();
    }

    public static void left(ServerPlayer p) {
        var book = EggLedger.get(p.server);
        if (book.occupied(p.getUUID())) book.session.reset();
    }

    public static boolean take(ServerPlayer player, LivingEntity host) {
        if (!near(player, host)) return false;
        var book = EggLedger.get(player.server);
        int i = book.index(host.getUUID());
        if (book.locked() || i < 0 || host != player && (host instanceof Player || !book.seats[i].getUUID("giver").equals(player.getUUID())))
            return false;
        clear(book, i, player);
        return true;
    }

    private static boolean available(LivingEntity host) {
        return host != null && host.isAlive() && !host.isRemoved() && !host.isSpectator();
    }

    static int mode(EggLedger book, int i, boolean ready) {
        var other = book.seats[1-i];
        if (!other.hasUUID("host")) return ALONE;
        if (other.getBoolean("silent")) return SILENT;
        if (!ready) return book.locked() ? AWAY : PENDING;
        if (book.locked()) return OPEN;
        return book.session.approved[i] ? WAITING : ASK;
    }

    private static final String PRESET = "abovethememe:watch_only";

    public static boolean preset(ItemStack shell) {
        if (!shell.is(ModItems.QUANTUM_EGG.get())) return false;
        var data = EggLedger.meta(shell,false);
        return data != null && data.getBoolean(PRESET);
    }

    private static void togglePreset(ServerPlayer player, EggLedger book, int hand) {
        if (hand != 0 && hand != 1) return;
        var shell = hand == 0 ? player.getMainHandItem() : player.getOffhandItem();
        if (book.free(shell) < 0) return;
        boolean enable = !preset(shell);
        var data = EggLedger.meta(shell,true);
        if (enable) data.putBoolean(PRESET,true);
        else data.remove(PRESET);
        player.getInventory().setChanged();
        player.displayClientMessage(Component.translatable(enable ? "egg.abovethememe.preset_on"
                : "egg.abovethememe.preset_off").withStyle(ChatFormatting.AQUA),true);
    }

    private static final String WATCH_FLAG = "watchOnly";

    // Each player controls only their own outgoing views. The flag belongs to this pair of shells.
    static boolean sendsView(EggLedger book, int source) {
        return !book.seats[source].getBoolean(WATCH_FLAG);
    }

    static int access(EggLedger book, int i) {
        return (book.session.share[i] ? SELF_UI : 0) | (book.session.share[1-i] ? PEER_UI : 0)
                | (sendsView(book,i) ? 0 : WATCH_ONLY) | (sendsView(book,1-i) ? 0 : PEER_WATCH_ONLY);
    }

    private static void setWatchOnly(EggLedger book, int i, boolean watch) {
        if (!book.locked() || !book.seats[i].getBoolean("player") || !book.seats[1-i].getBoolean("player")
                || book.seats[i].getBoolean(WATCH_FLAG) == watch) return;
        if (watch) book.seats[i].putBoolean(WATCH_FLAG,true);
        else book.seats[i].remove(WATCH_FLAG);
        book.setDirty();
        var s = book.session;
        s.uploads[i].clear();
        s.uploading[i] = 0;
        s.seen[i] = s.sent[i];
        s.freshUntil[i] = s.nextFrame[i] = 0;
        s.lastFrame[i] = -1;
        s.origins[i] = null;
        s.last[0] = s.last[1] = -1;
    }

    public static void act(ServerPlayer p, EggAction a) {
        if (!available(p)) return;
        var book = EggLedger.get(p.server);
        int i = book.index(p.getUUID());
        var s = book.session;
        if (a.action() == EggAction.TOGGLE_PRESET) {
            togglePreset(p,book,a.target());
            return;
        }
        if (a.action() == EggAction.RELEASE && p.isShiftKeyDown() && a.target() >= 0
                && p.level().getEntity(a.target()) instanceof LivingEntity e && !(e instanceof Player)) {
            take(p,e);
            return;
        }
        if (i < 0 || a.session() != s.epoch) return;
        if (a.action() == EggAction.SET_WATCH_ONLY) {
            if (a.target() == 0 || a.target() == 1) setWatchOnly(book,i,a.target() == 1);
            return;
        }
        if (a.action() == EggAction.SEVER) {
            if (BladeRules.canCutOutward(p.getMainHandItem()) && BladeRules.permitsShortcut(p)) {
                var shell = sever(p,p,EggCord.key(book,i));
                if (!shell.isEmpty()) give(p,shell);
            }
            return;
        }
        if (a.action() == EggAction.RELEASE && book.locked()) {
            note(p, "主手持概念刀按共感键，即可切开联系。");
            return;
        }
        if (a.action() == EggAction.RELEASE) {
            if (p.isShiftKeyDown()) take(p,p);
            return;
        }
        var other = book.seats[1-i];
        long now = p.server.overworld().getGameTime();
        var peer = find(p.server,other,false);
        var interaction = s.interaction[i];
        if (a.action() == EggAction.TRACE) {
            interaction.trace(book,i,p,peer,now);
            return;
        }
        if (!available(peer)) return;
        if (a.action() == EggAction.VIEW && !book.locked()) {
            confirm(book, i, now);
            return;
        }
        int mode = mode(book,i,true);
        if (mode != OPEN) return;
        if (a.action() == EggAction.RECEIVED) {
            int source = 1-i;
            if (peer instanceof ServerPlayer to && sendsView(book,source) && s.share[i] && s.share[source]
                    && a.target() > s.seen[source] && a.target() <= s.sent[source]) {
                s.seen[source] = a.target();
                ModNetwork.sendToPlayer(to,new EggDelivery(s.epoch,a.target(),null));
            }
            return;
        }
        if (a.action() == EggAction.SHARE_UI && peer instanceof ServerPlayer && !s.share[i]) {
            s.share[i] = true;
            s.last[0] = s.last[1] = -1;
            return;
        }
        if (a.action() == EggAction.BEGIN) {
            interaction.begin(now,peer);
        } else if (a.action() == EggAction.CANCEL) {
            interaction.cancel();
        } else if (a.action() == EggAction.GIVE) {
            interaction.request();
        } else if (a.action() == EggAction.TAP && now >= s.tapAfter[i]) {
            interaction.cancel();
            s.tapAfter[i] = now + 4;
            ModNetwork.sendToPlayer(p, new EggSignal(s.epoch, mode, peer instanceof Player, "", true, null));
            if (peer instanceof ServerPlayer to)
                ModNetwork.sendToPlayer(to, new EggSignal(s.epoch, OPEN, true, "", true, null));
            else interaction.ask(now);
        } else if (a.action() == EggAction.SAY && peer instanceof ServerPlayer to && now >= s.sayAfter[i]) {
            s.sayAfter[i] = now + 20;
            String line = a.text().replaceAll("[\\p{C}§]", "").strip();
            if (line.isEmpty() || p.isTextFilteringEnabled() || to.isTextFilteringEnabled()) return;
            ModNetwork.sendToPlayer(to, new EggSignal(s.epoch, OPEN, true, "「" + line + "」", false, null));
        }
    }

    static void confirm(EggLedger book, int i, long now) {
        var s = book.session;
        if (book.locked() || !book.seats[i].getBoolean("player") || !book.seats[1-i].hasUUID("host")
                || now < s.viewAfter[i]) return;
        s.viewAfter[i] = now + 5;
        s.approved[i] = !s.approved[i];
        if (s.approved[i] && (!book.seats[1-i].getBoolean("player") || s.approved[1-i])) {
            for (var seat : book.seats) seat.putBoolean("bound", true);
            book.setDirty();
            // Keep this exact pair's consent epoch through the ASK -> OPEN transition.
            // A seat change, containment or logout always rotates it.
            if (book.seats[1-i].getBoolean("player")) Arrays.fill(s.share, true);
            Arrays.fill(s.approved,false);
        }
        s.last[0] = s.last[1] = -1;
    }

    static boolean canRelay(EggLedger book, int i, int epoch, long now) {
        var s = book.session;
        return i >= 0 && i < 2 && book.locked() && epoch == s.epoch
                && book.seats[0].getBoolean("player") && book.seats[1].getBoolean("player")
                && sendsView(book,i) && s.share[0] && s.share[1] && now >= s.nextFrame[i];
    }

    /** Route to the other live seat only. No client-specified recipients, disk cache or server-side image decoder. */
    public static void relay(ServerPlayer sender, EggUpload packet) {
        if (!available(sender)) return;
        var book = EggLedger.get(sender.server);
        int i = book.index(sender.getUUID());
        long now = sender.server.overworld().getGameTime();
        if (!canRelay(book,i,packet.session(),now)) return;
        var s = book.session;
        if (packet.serial() <= s.sent[i]) return;
        if (packet.offset() == 0) s.uploading[i] = packet.serial();
        if (s.uploading[i] != packet.serial()) return;
        var photo = s.uploads[i].accept(packet.session(),packet.menu(),packet.total(),packet.offset(),packet.part(),now);
        if (photo == null) return;
        // A 60 Hz client normally sends three frames per server tick. Allow a fourth for
        // jitter while keeping the previous two-maximum-frames byte ceiling per seat.
        if (s.lastFrame[i] != now) {
            s.lastFrame[i] = now;
            s.frameCount[i] = s.frameBytes[i] = 0;
        }
        s.frameBytes[i] += photo.bytes().length;
        if (++s.frameCount[i] >= 4 || s.frameBytes[i] >= 2 * EggPhoto.MAX_BYTES) s.nextFrame[i] = now + 1;
        if (s.frameBytes[i] > 2 * EggPhoto.MAX_BYTES) return;
        if (!(find(sender.server,book.seats[1-i],false) instanceof ServerPlayer peer)
                || !available(peer) || sender == peer) return;
        s.sent[i] = packet.serial();
        ModNetwork.sendToPlayer(peer,new EggDelivery(s.epoch,packet.serial(),photo));
        s.freshUntil[i] = now + 20;
    }

    public static final String SEALED = "quantum_eggs";
    static final String CASE = "abovethememe:egg_case";

    /** The concept knife bridges an absent end, never the beacon or elapsed time. */
    static boolean ritual(EggLedger book, int i, ServerPlayer p, LivingEntity other) {
        if (!book.locked() || book.index(p.getUUID()) != i) return false;
        var s = book.session;
        var box = p.getMainHandItem();
        var pos = p.blockPosition().below();
        if (!available(p) || !p.isShiftKeyDown() || !p.onGround() || p.hurtTime != 0
                || !box.is(ModItems.CONTAINMENT_BOX.get()) || box.getCount() != 1 || ContainmentBoxItem.isSealed(box)
                || !(p.level().getBlockEntity(pos) instanceof BeaconBlockEntity beacon)
                || beacon.getBeamSections().isEmpty()) {
            s.ritual[i] = 0;
            return false;
        }
        if (!pos.equals(s.anchors[i]) || s.ritualLevels[i] != p.level()) {
            s.ritualLevels[i] = (ServerLevel)p.level();
            s.anchors[i] = pos;
            s.ritual[i] = 0;
        }
        boolean local = available(other) && other.level() == p.level() && other.distanceToSqr(p) <= 36;
        if (!local && !book.seats[1-i].getBoolean("silent") && !p.getOffhandItem().is(ModItems.CONCEPT_KNIFE.get())) {
            if (p.tickCount % 30 == 0) note(p, "另一端须在六格内，或在副手持概念刀切离远端。");
            s.ritual[i] = 0;
            return false;
        }
        int ticks = ++s.ritual[i];
        if (ticks % 10 == 1) note(p, "收容共感  " + ticks * 100 / 160 + "%");
        if (ticks < 160) return false;
        mouth(p,false);
        mouth(other,false);
        seal(book, box);
        for (var e : new LivingEntity[]{p,other}) if (e instanceof ServerPlayer sp) {
            ModNetwork.sendToPlayer(sp, new EggSignal(s.epoch, CLEAR, false, "", false, null));
            note(sp,"两声轻响。世界安静了。");
        }
        return true;
    }

    private static void seal(EggLedger book, ItemStack box) {
        UUID id = UUID.randomUUID();
        var tag = EggLedger.meta(box,true);
        tag.putString(ContainmentBoxItem.TAG_SEALED_ANOMALY,SEALED);
        tag.putUUID(CASE,id);
        for (int j = 0; j < 2; j++) {
            var stored = book.seats[j].getCompound("item");
            book.seats[j] = new CompoundTag();
            book.seats[j].putUUID("seal",id);
            book.seats[j].putUUID(CASE,id);
            book.seats[j].put("item",stored);
        }
        book.setDirty();
        book.session.reset();
    }

    public static boolean openCase(ServerPlayer p, ItemStack box) {
        var tag = EggLedger.meta(box,false);
        if (tag == null || !tag.hasUUID(CASE) || !SEALED.equals(ContainmentBoxItem.getSealedType(box))) return false;
        var book = EggLedger.get(p.server);
        for (var seat : book.seats)
            if (!seat.hasUUID(CASE) || !seat.getUUID(CASE).equals(tag.getUUID(CASE))) return false;
        tag.remove(CASE);
        ContainmentBoxItem.clearSeal(box);
        give(p, pair(book.issue(0, EggLedger.unpack(book.seats[0].getCompound("item"))),
                book.issue(1, EggLedger.unpack(book.seats[1].getCompound("item")))));
        return true;
    }

    public static boolean protectedItem(ItemStack stack) {
        return stack.is(ModItems.QUANTUM_EGG.get()) || stack.is(ModItems.CONTAINMENT_BOX.get())
                && SEALED.equals(ContainmentBoxItem.getSealedType(stack));
    }

    private static EggFrame sampleView(Session s, int seat, LivingEntity peer, boolean changed) {
        // The anchor never goes on the wire. Share one local coordinate system for successive
        // poses so sprinting over a block edge cannot look like a sudden step backwards.
        var anchor = s.origins[seat];
        if (changed || anchor == null || !anchor.closerToCenterThan(peer.getEyePosition(),72))
            anchor = s.origins[seat] = BlockPos.containing(peer.getEyePosition());
        return EggFrame.capture(peer,anchor);
    }

    public static void tick(MinecraftServer server) {
        var book = EggLedger.get(server);
        var s = book.session;
        long now = server.overworld().getGameTime();
        for (int i = 0; i < 2; i++) {
            var mine = book.seats[i];
            if (!mine.getBoolean("player") || !(find(server, mine, false) instanceof ServerPlayer player)) continue;
            var other = book.seats[1-i];
            boolean human = other.getBoolean("player");
            boolean renew = !human && available(player) && now % 40 == 0 && s.offlineTicks[i] < 200;
            var peer = find(server, other, renew);
            if (book.locked() && ritual(book, i, player, peer)) return;
            boolean ready = available(player) && available(peer);
            if (peer == null) s.offlineTicks[i] = Math.min(201, s.offlineTicks[i]+1);
            else s.offlineTicks[i] = 0;
            if (peer != null && !human) {
                remember(book,other,peer);
                if (renew && !other.hasUUID("photo")) {
                    var pos = peer.chunkPosition();
                    ((ServerLevel)peer.level()).getChunkSource().addRegionTicket(LISTENING, pos, 2, pos);
                }
                if (peer.getLastHurtByMob() instanceof Player attacker && peer.hurtTime > 0
                        && peer.tickCount - peer.getLastHurtByMobTimestamp() <= 1) {
                    other.remove("rescuer");
                    other.putUUID("fear",attacker.getUUID());
                    other.putLong("fearUntil",now+1200);
                    book.setDirty();
                }
            }
            if (!ready && human && (s.approved[0] || s.approved[1])) s.reset();
            int mode = mode(book,i,ready);
            // Re-sample on both sides of the shutter, even when a live video has just arrived.
            boolean paper = human ? ready && sendsView(book,1-i) &&
                    peer.level().dimension()==com.abovethememe.photo.Photos.STUDIO : other.hasUUID("photo");
            boolean changed = mode != s.last[i] || s.paper[i]!=paper;
            s.paper[i]=paper;
            if (changed) {
                s.heard[i] = "";
                s.distress[i] = -1;
                if (mode != OPEN) s.interaction[i] = new EggResonance();
            }
            var interaction = s.interaction[i];
            if (mode == OPEN) interaction.tick(book,i,player,peer,now);
            boolean reunion = mode == OPEN && !human && other.getBoolean("returned");
            if (reunion) {
                interaction.reunion(now);
                book.setDirty();
            }
            boolean answer = mode == OPEN && !human && (interaction.answer(now,player,peer,other) || reunion);
            // Stagger the two viewers. Animal memories keep their original four-tick clock.
            boolean due = human ? now % 2 == i : now % 4 == 2*i;
            boolean sample = mode == OPEN && sendsView(book,1-i) && (changed || due)
                    && (!human || changed || now >= s.freshUntil[1-i]);
            boolean listen = mode == OPEN && (changed || answer || now % 10 == 0 || peer.hurtTime == 9);
            if (!changed && !sample && !listen && now % 80 != 0) continue;
            String line = "";
            int state = listen ? EggResonance.distress(peer) : s.distress[i];
            boolean vitalChange = state != s.distress[i];
            if (listen && (answer || !interaction.quiet(now) || vitalChange && state > SAFE)) {
                String current = reunion ? InnerVoice.reunion(other)
                        : answer ? InnerVoice.reply(peer,player,other)
                        : peer instanceof ServerPlayer p ? InnerVoice.body(p) : InnerVoice.sense(peer,other);
                if (current.isEmpty() && paper && peer instanceof ServerPlayer p)
                    current=com.abovethememe.photo.Photos.paperFeeling(p);
                if (answer || !current.equals(s.heard[i])) {
                    line = current;
                    s.heard[i] = current;
                }
            }
            s.distress[i] = state;
            if (changed || sample || vitalChange || !line.isEmpty() || now % 80 == 0) {
                String partner = peer instanceof ServerPlayer target ? target.getGameProfile().getName() : "";
                ModNetwork.sendToPlayer(player,new EggSignal(s.epoch,mode,human,line,answer,
                        sample ? sampleView(s,1-i,peer,changed) : null,
                        access(book,i) | (paper?EggResonance.IN_PRINT:0),partner,state,null));
                s.last[i] = mode;
            }
        }
    }
}
