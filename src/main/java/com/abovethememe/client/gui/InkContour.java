package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.InkSentence;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.client.gui.InkArt.*;

/** A single pen stroke follows the exposed edges. Rebuilt only when the inscription changes. */
final class InkContour {
    private record Edge(Vec3 a,Vec3 b,float alpha) {}
    private final List<Edge> edges=new ArrayList<>();
    final String description;
    final int color;

    static InkContour read(SceneFocus focus,String draft) {
        if (focus==null || !InkSentence.BLOCK.equals(focus.scope()) || draft.isBlank()) return null;
        try {
            var fields=InkSentence.read(draft,"方块");
            var area=InkSentence.Area.take(fields);
            return new InkContour(focus.place(),area,fields.containsKey("填充"));
        } catch (InkSentence.Mistake incomplete) {
            return null;
        }
    }

    private InkContour(BlockPos at,InkSentence.Area a,boolean fill) {
        color=fill?GOLDLIGHT:JADE;
        int r=a.radius();
        int bottom=at.getY()+Math.min(0,a.height()+1),top=bottom+Math.abs(a.height());
        description=(fill?"填充 ":"只改同类 ")+a.shape()+"  ·  "+(a.height()<0?"向下":"向上")+Math.abs(a.height())+" 层  ·  "+
                (fill?"共":"最多")+a.volume()+" 格";
        for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            if (!a.contains(x,z)) continue;
            int l=at.getX()+x,n=at.getZ()+z;
            if (!a.contains(x-1,z)) side(l,n,l,n+1,bottom,top);
            if (!a.contains(x+1,z)) side(l+1,n,l+1,n+1,bottom,top);
            if (!a.contains(x,z-1)) side(l,n,l+1,n,bottom,top);
            if (!a.contains(x,z+1)) side(l,n+1,l+1,n+1,bottom,top);
        }
    }
    private void side(int x,int z,int u,int v,int low,int high) {
        var a=new Vec3(x,high+.014,z);
        var b=new Vec3(u,high+.014,v);
        var c=new Vec3(x,low-.014,z);
        edges.add(new Edge(a,b,.91f));
        edges.add(new Edge(c,new Vec3(u,low-.014,v),.38f));
        edges.add(new Edge(a,c,.19f));
    }
    void draw(ThreadCanvas c,int width,int height,float presence) {
        if (presence<.02f) return;
        for (var edge:edges) {
            var from=ThreadMesh.project(edge.a(),width,height);
            var to=ThreadMesh.project(edge.b(),width,height);
            if (from==null || to==null || from.z<.12f || to.z<.12f) continue;
            if (Math.max(from.x,to.x)<0 || Math.min(from.x,to.x)>width ||
                    Math.max(from.y,to.y)<0 || Math.min(from.y,to.y)>height) continue;
            float opacity=edge.alpha()*presence;
            c.line(from.x,from.y,to.x,to.y,.65f,color,opacity);
            if (edge.alpha()>.8f) c.line(from.x,from.y,to.x,to.y,2.3f,color,opacity*.16f);
        }
    }
}
