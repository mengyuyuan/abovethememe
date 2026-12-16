package com.abovethememe.photo;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Personal times stay outside the photo library and never enter a shared packet. */
final class PhotoBookmarks {
    private final Path file;
    private final TreeSet<Integer> times=new TreeSet<>();
    String error="";
    PhotoBookmarks(UUID viewer,UUID id) {
        file=PhotoPort.folder().resolveSibling("bookmarks").resolve(viewer.toString()).resolve(id+".txt");
        if (!Files.exists(file)) return;
        try (var lines=Files.lines(file)) {
            lines.map(Integer::valueOf).forEach(times::add);
        } catch (IOException | RuntimeException failed) {
            error="书签读取失败，原文件已保留";
        }
    }
    boolean has(int tick) { return times.contains(tick); }
    List<Integer> list() { return List.copyOf(times); }
    void draw(net.minecraft.client.gui.GuiGraphics g,int y,java.util.function.IntUnaryOperator x) {
        for (int tick:times) {
            int left=x.applyAsInt(tick);
            g.fill(left-1,y,left+2,y+4,0xff7c5591);
        }
    }
    void toggle(int tick) {
        if (!error.isEmpty()) return;
        boolean added=times.add(tick);
        if (!added) times.remove(tick);
        try {
            Files.createDirectories(file.getParent());
            Path temp=file.resolveSibling(file.getFileName()+".tmp");
            Files.write(temp,times.stream().map(String::valueOf).toList());
            Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | RuntimeException failed) {
            if (added) times.remove(tick); else times.add(tick);
            error="书签未能保存，请检查磁盘空间";
        }
    }
}
