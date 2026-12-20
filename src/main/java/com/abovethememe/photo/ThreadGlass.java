package com.abovethememe.photo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Local, GPU-only fragments of the world behind a wire. Two small exposures
 * retain the subject as it was a moment ago. Nothing is read from a peer,
 * serialized, uploaded or retained after closing the dissection.
 */
public final class ThreadGlass implements AutoCloseable {
    private final PhotoPlate facet=new PhotoPlate();
    private final PhotoPlate[] past={new PhotoPlate(),new PhotoPlate()};
    private int index;
    private long exposed;
    private float prismX,prismY,memoryX,memoryY;
    private boolean prism,replay;

    public void refract(float x,float y) {
        prismX=x;prismY=y;prism=true;
    }

    public void glimpse(float x,float y) {
        memoryX=x;memoryY=y;replay=true;
    }

    /** Sample before this frame's wires are submitted. The previous pointer pose has sub-pixel lag. */
    public void before(GuiGraphics g,float focusX,float focusY,long now) {
        if(!prism && !replay) return;
        g.flush();
        if(prism) {
            prism=false;
            int x=Math.round(prismX),y=Math.round(prismY);
            if(crop(g,facet,96,x,y,32,24)) {
                // Slice a small lens into facets. Reversing the offset either side of
                // the crease actually displaces the world texture, even as it moves.
                for(int i=-4;i<5;i++) {
                    int radius=8-Math.abs(i)*3/2;
                    int u=(i<0?-1:1)*(2+Math.abs(i)/2);
                    strip(g,facet,x-radius,y+i,2*radius,1,(16-radius+u)/32f,(12+i*.68f)/24f,
                            2*radius*.85f/32,1/24f);
                }
            }
        }
        if(replay) {
            replay=false;
            if (now-exposed>570 && crop(g,past[index],128,Math.round(focusX),Math.round(focusY),80,45)) {
                index=1-index;
                exposed=now;
            }
            var old=past[index];
            if(old.image!=null && (now-exposed)<355) {
                int x=Math.round(memoryX)-12,y=Math.round(memoryY)-7;
                g.fill(x-1,y-1,x+25,y+15,0xb0e0cbe5);
                strip(g,old,x,y,24,14,0,0,1,1);
            }
        }
        g.flush();
    }

    private static boolean crop(GuiGraphics g,PhotoPlate dst,int limit,int x,int y,int w,int h) {
        if(x<w/2 || y<h/2 || x+w/2>=g.guiWidth() || y+h/2>=g.guiHeight()) return false;
        double dpi=Minecraft.getInstance().getWindow().getGuiScale();
        int left=(int)Math.round((x-w*.5)*dpi),top=(int)Math.round((y-h*.5)*dpi);
        return dst.take(limit,left,top,(int)Math.round(w*dpi),(int)Math.round(h*dpi));
    }

    private static void strip(GuiGraphics g,PhotoPlate layer,int x,int y,int w,int h,float u,float v,float du,float dv) {
        int a=Math.max(1,Math.round(du*layer.width)),b=Math.max(1,Math.round(dv*layer.height));
        g.blit(layer.image,x,y,w,h,u*layer.width,v*layer.height,a,b,layer.width,layer.height);
    }

    @Override public void close() {
        prism=replay=false;
        facet.close();
        for(var frame:past) frame.close();
        index=0;
        exposed=0;
    }
}
