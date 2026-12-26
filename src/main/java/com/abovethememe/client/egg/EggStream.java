package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggPhoto;
import java.util.ArrayDeque;

/** One live direction. Compressed frames cross threads, presentation stays on the render thread. */
final class EggStream {
    private static final int BURST = 4;
    private static final long PERIOD = 1_000_000_000L / 60;
    private final ArrayDeque<EggPhoto> incoming = new ArrayDeque<>(BURST);
    private final ArrayDeque<Picture> ready = new ArrayDeque<>(BURST);
    private boolean running;
    private long next;

    record Picture(EggCodec.Pixels pixels, boolean menu) {}

    // A server tick can deliver multiple frames at once. Keep the newest full reference
    // when falling behind: deltas are independent of each other but need that reference.
    synchronized boolean offer(EggPhoto photo) {
        if (incoming.size() == BURST) {
            EggPhoto first = incoming.removeFirst();
            if (first.reference() && !photo.reference() && incoming.stream().noneMatch(EggPhoto::reference)) {
                incoming.removeFirst();
                incoming.addFirst(first);
            }
        }
        incoming.addLast(photo);
        if (running) return false;
        running = true;
        return true;
    }

    synchronized EggPhoto take() {
        EggPhoto photo = incoming.pollFirst();
        if (photo == null) running = false;
        return photo;
    }

    synchronized void clear() {
        incoming.clear();
        ready.clear();
    }

    void decoded(EggCodec.Pixels pixels, boolean menu) {
        if (!ready.isEmpty() && ready.getLast().menu != menu) ready.clear();
        if (ready.size() == BURST) ready.removeFirst();
        ready.addLast(new Picture(pixels,menu));
    }

    Picture present(long now) {
        if (ready.isEmpty() || now < next) return null;
        // A slow local renderer should discard stale images instead of adding delay.
        if (next != 0 && now-next >= 2*PERIOD) while (ready.size()>1) ready.removeFirst();
        next = next <= now-PERIOD ? now+PERIOD/2 : next+PERIOD;
        return ready.removeFirst();
    }
}
