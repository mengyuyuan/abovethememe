package com.abovethememe.photo;

import java.io.*;
import java.util.*;
import net.minecraft.nbt.*;

/** A data-only negative. No file paths, class names, texture lookups or scripts in the decoder. */
record FilmArt(String label, int shape, List<Ink> ink, List<Frame> frames) {
    record Ink(int width,int height,int[] rgba,boolean emissive,boolean additive) {
        Ink(int width,int height,int[] rgba) { this(width,height,rgba,false,false); }
    }
    record Frame(int time,List<Quad> faces) {}
    record Quad(int material,int color,short[] points) {}
    static final int MAX=384*1024, TOTAL=4*1024*1024, PART=20000, COUNT=192, ITEM=16384;
    static final int QUADS=2048, SAMPLES=7;
    static final int PLAYER_BODY=2; // shape on player entries only, distinct from attachment overlays
    static final String KEY="FilmArt";
    static short fixed(float n,int units) {
        return (short)Math.max(-32767,Math.min(32767,Math.round(n*units)));
    }

    byte[] bytes() throws IOException {
        var bytes=new ByteArrayOutputStream();
        try (var out=new DataOutputStream(bytes)) {
            int emission=0,additive=0;
            for (int i=0;i<ink.size();i++) {
                if (ink.get(i).emissive) emission|=1<<i;
                if (ink.get(i).additive) additive|=1<<i;
            }
            out.writeByte(emission==0?1:2);
            out.writeUTF(label.substring(0,Math.min(96,label.length())));
            out.writeByte(shape);
            out.writeByte(ink.size());
            if (emission!=0) { out.writeInt(emission); out.writeInt(additive); }
            for (var i:ink) {
                out.writeShort(i.width);
                out.writeShort(i.height);
                for (int pixel:i.rgba) out.writeInt(pixel);
            }
            out.writeByte(frames.size());
            for (var frame:frames) {
                out.writeByte(frame.time);
                out.writeShort(frame.faces.size());
                for (var face:frame.faces) {
                    out.writeByte(face.material);
                    out.writeInt(face.color);
                    for (short coord:face.points) out.writeShort(coord);
                }
            }
        }
        return bytes.toByteArray();
    }

    static FilmArt read(byte[] bytes) {
        if (bytes.length==0 || bytes.length>MAX) return null;
        try (var in=new DataInputStream(new ByteArrayInputStream(bytes))) {
            int version=in.readUnsignedByte();
            if (version!=1 && version!=2) return null;
            String label=in.readUTF();
            int shape=in.readUnsignedByte(),materials=in.readUnsignedByte();
            if (label.length()>96 || shape>3 || materials<1 || materials>32) return null;
            int emission=version==2?in.readInt():0;
            int additive=version==2?in.readInt():0;
            if ((additive&~emission)!=0 || materials<32 && (emission>>>materials)!=0) return null;
            var ink=new ArrayList<Ink>();
            for (int m=0;m<materials;m++) {
                int w=in.readUnsignedShort(),h=in.readUnsignedShort();
                if (w<1 || w>256 || h<1 || h>256 || w*h*4>in.available()) return null;
                int[] colors=new int[w*h];
                for (int i=0;i<colors.length;i++) colors[i]=in.readInt();
                ink.add(new Ink(w,h,colors,(emission&(1<<m))!=0,(additive&(1<<m))!=0));
            }
            int count=in.readUnsignedByte(),prev=-128;
            if (count<1 || count>SAMPLES) return null;
            var frames=new ArrayList<Frame>();
            for (int t=0;t<count;t++) {
                int time=in.readByte(),length=in.readUnsignedShort();
                if (time<=prev || length<1 || length>QUADS || length*45>in.available()) return null;
                prev=time;
                var faces=new ArrayList<Quad>();
                for (int i=0;i<length;i++) {
                    int index=in.readUnsignedByte(),color=in.readInt();
                    if (index>=materials) return null;
                    var pt=new short[20];
                    for (int j=0;j<pt.length;j++) pt[j]=in.readShort();
                    faces.add(new Quad(index,color,pt));
                }
                frames.add(new Frame(time,faces));
            }
            if (in.available()!=0) return null;
            return new FilmArt(label,shape,ink,frames);
        } catch (IOException invalid) { return null; }
    }

    static int skinSide(byte[] bytes) {
        return switch (bytes.length) {
            case 1+64*64*4 -> 64;
            case 1+128*128*4 -> 128;
            case 1+256*256*4 -> 256;
            default -> 0;
        };
    }

    static int layerWidth(byte[] bytes) {
        return switch (bytes.length) {
            case 1+64*32*4 -> 64;
            case 1+128*64*4 -> 128;
            case 1+256*128*4 -> 256;
            default -> skinSide(bytes);
        };
    }
    static boolean valid(String key,byte[] bytes) {
        if (key.length()==66 && (key.startsWith("s/") || key.startsWith("c/")))
            return (key.startsWith("s/")?skinSide(bytes):layerWidth(bytes))!=0 &&
                    key.substring(2).equals(AvatarData.hash(bytes));
        if (key.startsWith("s/")) {
            if (key.length()!=38 || skinSide(bytes)==0) return false;
            try { return key.substring(2).equals(UUID.fromString(key.substring(2)).toString()); }
            catch (IllegalArgumentException invalid) { return false; }
        }
        return (key.startsWith("v/")?FilmForm.read(key,bytes):read(bytes))!=null;
    }
    static int used(CompoundTag art) {
        int sum=0;
        for (String key:art.getAllKeys()) sum+=art.getByteArray(key).length;
        return sum;
    }

    // Damage to optional artwork cannot prevent entry. Never forward unvalidated mesh data.
    static void clean(CompoundTag data) {
        if (!data.contains(KEY)) return;
        var art=data.getCompound(KEY);
        int used=0,entries=0;
        var keys=new ArrayList<>(art.getAllKeys());
        keys.sort(Comparator.comparing(k->k.startsWith("v/")));
        for (String key:keys) {
            byte[] bytes=art.getByteArray(key);
            if (key.length()>320 || key.length()<3 || key.charAt(1)!='/' || "ebivsc".indexOf(key.charAt(0))<0 ||
                    entries>=COUNT || used+bytes.length>TOTAL ||
                    !valid(key,bytes)) art.remove(key);
            else { used+=bytes.length; entries++; }
        }
        if (art.isEmpty()) data.remove(KEY);
    }
}
