package com.abovethememe.photo;

import java.lang.management.ManagementFactory;

/** Record stage boundaries on the server thread. Format and aggregate after the last sample. */
final class ShutterTiming {
    private static volatile long start,flash;
    private static long saved;
    static void gui() {
        if (start==0 || flash!=0 || !Viewer.flashing()) return;
        var mc=net.minecraft.client.Minecraft.getInstance();
        if (mc.player!=null && mc.level!=null && !mc.options.hideGui && mc.screen==null && !PhotoView.active())
            flash=System.nanoTime();
    }
    static void checkWrite(Photo film) {
        if (saved!=0 || film.saves.get()!=0) return;
        var library=PhotoPort.folder().resolve("library");
        if (java.nio.file.Files.isRegularFile(library.resolve(film.id+".card")) &&
                java.nio.file.Files.isRegularFile(library.resolve(film.id+".nbt"))) saved=System.nanoTime();
    }
    static void report() {
        if (flash==0 || saved==0) throw new AssertionError("missing flash or first write");
        System.out.println("TRAIL-FEEDBACK hudMs="+(flash-start)/1e6+" firstWriteUpperMs="+(saved-start)/1e6);
    }
    private final com.sun.management.ThreadMXBean bean=ManagementFactory.getThreadMXBean()
            instanceof com.sun.management.ThreadMXBean b && b.isThreadAllocatedMemoryEnabled()?b:null;
    private final String[] stages=new String[512];
    private final long[] times=new long[512],sizes=new long[512];
    private int n;
    ShutterTiming(FrameHistory history) {
        history.shutterStep=this::mark;
        mark("start");
        // The first ThreadMXBean query may initialize management classes. Start after it.
        start=times[0]=System.nanoTime();
    }
    private void mark(String name) {
        if (n>=times.length) return;
        times[n]=System.nanoTime();
        sizes[n]=bean==null?0:bean.getCurrentThreadAllocatedBytes();
        stages[n++]=name;
    }
    void finish(FrameHistory history) {
        mark("cards");
        history.shutterStep=null;
        var grouped=new java.util.LinkedHashMap<String,long[]>();
        for (int i=1;i<n;i++) {
            var row=grouped.computeIfAbsent(stages[i],k->new long[3]);
            row[0]+=times[i]-times[i-1];
            row[1]+=sizes[i]-sizes[i-1];
            row[2]++;
        }
        System.out.println("TRAIL-PROFILE ms="+(times[n-1]-times[0])/1e6+" bytes="+
                (bean==null?-1:sizes[n-1]-sizes[0])+" steps="+n+" capped="+(n==times.length));
        grouped.forEach((name,row)->System.out.println("TRAIL-STEP "+name+" count="+row[2]+
                " ms="+row[0]/1e6+" bytes="+(bean==null?-1:row[1])));
    }
}
