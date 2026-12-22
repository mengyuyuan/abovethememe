package com.abovethememe.photo;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.security.MessageDigest;
import net.minecraft.nbt.*;

/** Only numeric, bounded channels and already rasterized pixels cross the album boundary.
 * Neither a renderer nor a YSM runtime is needed to validate a recording. */
final class AvatarData {
    static final String KEY="AvatarLibrary", RIG="PhotoRig", ACTION="PhotoAction", AGE="ActionAge";
    static final int MAX=9<<20, TOTAL=40<<20, MAX_BONES=768, FACES=40000, MAX_CLIP=1<<20;
    static final int FORMAT=0x41564d01;
    static final int HEAD=1,RIGHT=2,LEFT=3;
    record Bone(int parent,int kind,float[] pivot,float[] rotation,float[] vertices) {}
    record Rig(float width,float height,int sizeX,int sizeY,int[] pixels,Bone[] bones) {}
    record Track(int bone,int channel,float[] keys) {}
    record Clip(float duration,boolean loop,Track[] tracks) {
        int keyCount() {
            int n=0;
            for (var track:tracks) n+=track.keys.length/4;
            return n;
        }
    }
    record Source(String id,byte[] rig,Map<String,byte[]> clips,Map<String,Integer> duration) {}

    static String hash(byte[] data) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    static void check(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid photograph avatar data");
    }
    interface Writer { void write(DataOutputStream out) throws IOException; }
    static byte[] encode(Writer writer) throws IOException {
        var bytes=new ByteArrayOutputStream();
        try (var out=new DataOutputStream(new BufferedOutputStream(new DeflaterOutputStream(bytes)))) {
            out.writeInt(FORMAT);
            writer.write(out);
        }
        return bytes.toByteArray();
    }
    private static DataInputStream open(byte[] data,int limit) throws IOException {
        check(data.length>0 && data.length<=limit);
        return new DataInputStream(new BufferedInputStream(new InflaterInputStream(new ByteArrayInputStream(data))));
    }
    private static float[] floats(DataInputStream in,int count,float limit) throws IOException {
        float[] values=new float[count];
        for (int i=0;i<count;i++) check(Math.abs(values[i]=in.readFloat())<=limit);
        return values;
    }
    static Rig rig(byte[] bytes) throws IOException {
        try (var in=open(bytes,MAX)) {
            check(in.readInt()==FORMAT);
            float w=in.readFloat(),h=in.readFloat();
            int sx=in.readUnsignedShort(),sy=in.readUnsignedShort();
            check(w>0 && h>0 && w<=8 && h<=8 && sx>0 && sy>0 && sx<=2048 && sy<=2048);
            int count=in.readUnsignedShort(),remaining=FACES;
            check(count>0 && count<=MAX_BONES);
            Bone[] bones=new Bone[count];
            int[] depths=new int[count];
            for (int i=0;i<count;i++) {
                int parent=in.readShort(),kind=in.readUnsignedByte();
                check(parent>=-1 && parent<i && kind<=LEFT);
                depths[i]=parent<0?0:depths[parent]+1;
                check(depths[i]<=64);
                float[] pivot=floats(in,3,1024),rotation=floats(in,3,3600);
                int faces=in.readUnsignedShort();
                check(faces<=remaining);
                remaining-=faces;
                bones[i]=new Bone(parent,kind,pivot,rotation,floats(in,faces*23,2048));
            }
            check(remaining<FACES);
            int[] pixels=new int[sx*sy];
            for (int i=0;i<pixels.length;i++) pixels[i]=in.readInt();
            // Early samples ended after the pixels. New source models also bind the clip revision.
            int revision=in.readNBytes(33).length;
            check(revision==0 || revision==32);
            return new Rig(w,h,sx,sy,pixels,bones);
        }
    }
    static Clip clip(byte[] bytes,int bones) throws IOException {
        try (var in=open(bytes,MAX_CLIP)) {
            check(in.readInt()==FORMAT);
            float duration=in.readFloat();
            boolean loop=in.readBoolean();
            int count=in.readUnsignedShort(),remaining=60000;
            check(duration>0 && duration<=3600 && count>0 && count<=bones*3);
            Track[] tracks=new Track[count];
            BitSet used=new BitSet();
            for (int i=0;i<count;i++) {
                int bone=in.readUnsignedShort(),channel=in.readUnsignedByte(),length=in.readUnsignedShort();
                check(bone<bones && channel<3 && length>0 && length<=remaining && !used.get(bone*3+channel));
                used.set(bone*3+channel);
                remaining-=length;
                float[] keys=floats(in,length*4,36000);
                for (int j=0;j<keys.length;j+=4) {
                    check(keys[j]>=0 && keys[j]<=3600 && (j==0 || keys[j]>keys[j-4]));
                    if (channel==2) for (int k=1;k<=3;k++) check(Math.abs(keys[j+k])<=16);
                }
                tracks[i]=new Track(bone,channel,keys);
            }
            check(in.read()==-1);
            return new Clip(duration,loop,tracks);
        }
    }
    static boolean name(String s) {
        return !s.isBlank() && s.length()<=96 && s.codePoints().noneMatch(Character::isISOControl);
    }
    static int size(CompoundTag library) {
        int sum=0;
        for (String id:library.getAllKeys()) {
            var group=library.getCompound(id);
            sum+=group.getByteArray("Mesh").length;
            var clips=group.getCompound("Clips");
            for (String key:clips.getAllKeys()) sum+=clips.getByteArray(key).length;
        }
        return sum;
    }
    // Validate before any data is forwarded. A bad optional track can never invalidate the world.
    static void clean(CompoundTag photo) {
        if (!photo.contains(KEY)) return;
        var input=photo.getCompound(KEY);
        var out=new CompoundTag();
        int left=TOTAL,attempts=0,keysLeft=2_000_000;
        for (var id:input.getAllKeys()) {
            if (++attempts>24) break;
            var src=input.getCompound(id);
            var bytes=src.getByteArray("Mesh");
            if (bytes.length==0 || bytes.length>MAX || bytes.length>left || !id.equals(hash(bytes))) continue;
            left-=bytes.length;
            try {
                int bones=rig(bytes).bones.length;
                var group=new CompoundTag();
                group.putByteArray("Mesh",bytes);
                var clips=new CompoundTag();
                var raw=src.getCompound("Clips");
                int tried=0;
                for (String action:raw.getAllKeys()) {
                    if (++tried>128) break;
                    byte[] buffer=raw.getByteArray(action);
                    if (keysLeft<=0 || !name(action) || buffer.length>left || buffer.length>MAX_CLIP) continue;
                    left-=buffer.length;
                    try {
                        keysLeft-=clip(buffer,bones).keyCount();
                        if (keysLeft>=0) clips.putByteArray(action,buffer);
                    }
                    catch (IOException invalid) { /* pose still available */ }
                }
                group.put("Clips",clips);
                out.put(id,group);
            } catch (IOException invalid) { /* ordinary player */ }
        }
        if (out.isEmpty()) photo.remove(KEY); else photo.put(KEY,out);
    }
}
