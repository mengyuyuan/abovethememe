package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;

/** Preserve the topology submitted to a public renderer without changing the portable quad format. */
class FilmFaces {
    interface Tiles { int material(float[] uv,int vertices,short[] local); }
    private Tiles tiles;
    private final float[] uv=new float[8];
    private final List<FilmArt.Quad> faces;
    final short[] points=new short[20];
    int index,color=-1;
    boolean open,overflow;
    private int material,offset;
    private VertexFormat.Mode mode=VertexFormat.Mode.QUADS;
    private boolean odd;
    FilmFaces(List<FilmArt.Quad> faces) { this.faces=faces; }
    static boolean accepts(VertexFormat.Mode mode) {
        return switch(mode) {
            case QUADS,TRIANGLES,TRIANGLE_STRIP,TRIANGLE_FAN -> true;
            default -> false;
        };
    }
    void layer(int layer,VertexFormat.Mode primitive) {
        layer(layer,primitive,0);
    }
    void layer(int layer,VertexFormat.Mode primitive,int offset) {
        layer(layer,primitive,offset,null);
    }
    void layer(int layer,VertexFormat.Mode primitive,int offset,Tiles tiles) {
        finish();
        index=0;odd=false;
        material=layer;
        this.offset=offset;
        this.tiles=tiles;
        mode=primitive;
    }
    void coordinates(float u,float v) {
        if (tiles==null) {
            points[index*5+3]=FilmArt.fixed(u,FilmUv.UNIT);
            points[index*5+4]=FilmArt.fixed(v,FilmUv.UNIT);
        } else {
            uv[index*2]=u+(offset>>16)/(float)FilmUv.UNIT;
            uv[index*2+1]=v+(short)offset/(float)FilmUv.UNIT;
        }
    }
    void finish() {
        if (!open) return;
        open=false;
        if (++index<(mode==VertexFormat.Mode.QUADS?4:3)) return;
        if (faces!=null) {
            if (faces.size()>=FilmArt.QUADS) overflow=true;
            else {
                var face=points.clone();
                int slot=tiles==null?material:tiles.material(uv,index,face);
                // Apply once to the copy. Strips and fans reuse the unmodified source vertices.
                if (tiles==null && offset!=0) for (int j=3;j<20;j+=5) {
                    face[j]+=(short)(offset>>16);
                    face[j+1]+=(short)offset;
                }
                if (index==3) {
                    // The second triangle is degenerate. Keep the winding of odd strip faces.
                    System.arraycopy(face,10,face,15,5);
                    if (odd) for (int k=0;k<5;k++) {
                        short tmp=face[k];
                        face[k]=face[k+5];
                        face[k+5]=tmp;
                    }
                }
                if (slot>=0) faces.add(new FilmArt.Quad(slot,color,face));
            }
        }
        if (mode==VertexFormat.Mode.TRIANGLE_STRIP) {
            if (tiles!=null) System.arraycopy(uv,2,uv,0,4);
            System.arraycopy(points,5,points,0,10);odd=!odd;index=2;
        } else if (mode==VertexFormat.Mode.TRIANGLE_FAN) {
            if (tiles!=null) System.arraycopy(uv,4,uv,2,2);
            System.arraycopy(points,10,points,5,5);index=2;
        } else index=0;
    }
}
