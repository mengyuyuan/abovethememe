package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;

/** Preserve the topology submitted to a public renderer without changing the portable quad format. */
class FilmFaces {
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
        finish();
        index=0;odd=false;
        material=layer;
        this.offset=offset;
        mode=primitive;
    }
    void finish() {
        if (!open) return;
        open=false;
        if (++index<(mode==VertexFormat.Mode.QUADS?4:3)) return;
        if (faces!=null) {
            if (faces.size()>=FilmArt.QUADS) overflow=true;
            else {
                var face=points.clone();
                // Apply once to the copy. Strips and fans reuse the unmodified source vertices.
                if (offset!=0) for (int j=3;j<20;j+=5) {
                    face[j]+=(short)(offset>>16);
                    face[j+1]+=(short)offset;
                }
                if (index==3) {
                    // The second triangle is degenerate. Keep the winding of odd strip faces.
                    System.arraycopy(points,10,face,15,5);
                    if (odd) {
                        System.arraycopy(points,5,face,0,5);
                        System.arraycopy(points,0,face,5,5);
                    }
                }
                faces.add(new FilmArt.Quad(material,color,face));
            }
        }
        if (mode==VertexFormat.Mode.TRIANGLE_STRIP) {
            System.arraycopy(points,5,points,0,10);odd=!odd;index=2;
        } else if (mode==VertexFormat.Mode.TRIANGLE_FAN) {
            System.arraycopy(points,10,points,5,5);index=2;
        } else index=0;
    }
}
