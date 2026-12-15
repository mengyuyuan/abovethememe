package com.abovethememe.core.egg;

import net.minecraft.server.level.ServerPlayer;

public final class EchoProbeGameTest {
    private static EggLedger ledger(ServerPlayer p) { return EggLedger.get(p.server); }
    private static int slot(ServerPlayer p) { return ledger(p).index(p.getUUID()); }
    public static boolean granted(ServerPlayer p) { return ledger(p).session.share[slot(p)]; }
    public static boolean sends(ServerPlayer p) { return EggBond.sendsView(ledger(p),slot(p)); }
    public static int delivered(ServerPlayer p) { return ledger(p).session.seen[slot(p)]; }
    public static int serial(ServerPlayer p) { return ledger(p).session.sent[slot(p)]; }
    public static int epoch(ServerPlayer p) { return ledger(p).session.epoch; }
}
