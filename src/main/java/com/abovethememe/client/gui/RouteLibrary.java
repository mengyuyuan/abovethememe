package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.RoutePattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.Util;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.function.IntConsumer;

/** Only explicit copy and paste actions touch the clipboard. Loading edits a preview. */
final class RouteLibrary {
    private final String kind;
    private final ArrayList<RoutePattern> saved=new ArrayList<>();
    private final Minecraft mc=Minecraft.getInstance();
    private final Path file=mc.gameDirectory.toPath().resolve("config/abovethememe/routes-v1.txt");
    private int cursor;
    private long until;
    private String note="";

    RouteLibrary(String kind) {
        this.kind=kind;
        if (!Files.exists(file)) return;
        try (var lines=Files.lines(file)) {
            lines.forEach(line->{
                var p=RoutePattern.parse(line);
                if (p!=null && kind.equals(p.kind()) && !saved.contains(p)) saved.add(p);
            });
            cursor=saved.size()-1;
        } catch (IOException | RuntimeException e) { message("接法库读取失败，仍可用复制和粘贴"); }
    }

    void message(String value) { note=value; until=Util.getMillis()+3800; }
    String messageOr(String fallback) { return until>Util.getMillis() ? note : fallback; }
    private static final int[] X={0,39,98,137,176};
    private static int hit(double mx,double my,int x,int y) {
        if (my>=y && my<y+16) for (int i=0;i<4;i++)
            if (mx>=x+X[i] && mx<x+X[i+1]-2) return i;
        return -1;
    }
    void draw(GuiGraphics g,int mx,int my,int x,int y) {
        var hover=hit(mx,my,x,y);
        String[] labels={"存图","读图 "+saved.size(),"复制","粘贴"};
        for (int i=0;i<4;i++) {
            g.fill(x+X[i],y,x+X[i+1]-2,y+16,i==hover ? 0xFF28615F : 0xFF1F3644);
            g.drawCenteredString(mc.font,labels[i],x+(X[i]+X[i+1])/2-1,y+4,i==hover ? 0xFFFFFFFF : 0xFFAEE7D9);
        }
    }
    boolean click(double mx,double my,int x,int y,int bits,IntConsumer load) {
        return use(hit(mx,my,x,y),bits,load);
    }
    boolean shortcut(int key,int bits,IntConsumer load) {
        return use(switch(key) {
            case GLFW.GLFW_KEY_S -> 0; case GLFW.GLFW_KEY_L -> 1;
            case GLFW.GLFW_KEY_C -> 2; case GLFW.GLFW_KEY_V -> 3;
            default -> -1;
        },bits,load);
    }
    private boolean use(int operation,int bits,IntConsumer apply) {
        if (operation<0) return false;
        var current=new RoutePattern(kind,bits);
        if (!current.valid()) { message("此接法暂不支持存图"); return true; }
        if (operation==0) {
            try {
                if (!saved.contains(current)) {
                    Files.createDirectories(file.getParent());
                    Files.writeString(file,current.code()+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                    saved.add(current);
                }
                cursor=saved.indexOf(current);
                message("已存第 "+(cursor+1)+" 张图 · 换世界后点击读图");
            } catch (IOException | RuntimeException e) { message("无法写入接法库，仍可复制分享"); }
        } else if (operation==1) {
            if (saved.isEmpty()) { message("此类还没有存图，可从其他世界复制接法"); return true; }
            int read=cursor;
            cursor=Math.floorMod(read-1,saved.size());
            apply.accept(saved.get(read).bits());
            message("预览第 "+(read+1)+" / "+saved.size()+" 张 · 再点读图切换");
        } else if (operation==2) {
            mc.keyboardHandler.setClipboard(current.code());
            message("已复制接法 · 不含身份、坐标、纸和电量");
        } else {
            var pattern=RoutePattern.parse(mc.keyboardHandler.getClipboard());
            if (pattern==null || !pattern.kind().equals(kind)) message("剪贴板中没有可用于此动作的接法");
            else { apply.accept(pattern.bits()); message("已载入预览 · 确认后才会改变当地的接法"); }
        }
        return true;
    }
}
