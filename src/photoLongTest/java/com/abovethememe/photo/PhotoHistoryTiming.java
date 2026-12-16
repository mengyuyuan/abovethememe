package com.abovethememe.photo;

import java.util.Arrays;
import java.util.function.LongConsumer;

/** Only built for the isolated long run. Samples the history pass, not a whole server tick. */
final class PhotoHistoryTiming implements LongConsumer {
    private final long[] nanos=new long[1200];
    private int size;
    private int batch;

    public void accept(long elapsed) {
        nanos[size++]=elapsed;
        if (size==nanos.length) flush();
    }
    void flush() {
        if (size==0) return;
        Arrays.sort(nanos,0,size);
        System.out.println("DURATION-HISTORY batch="+(++batch)+" ticks="+size+" p95_ns="+percentile(95)
                +" p99_ns="+percentile(99)+" max_ns="+nanos[size-1]);
        size=0;
    }
    private long percentile(int p) {
        return nanos[(p*size+99)/100-1];
    }
}
