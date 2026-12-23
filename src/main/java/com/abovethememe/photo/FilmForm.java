package com.abovethememe.photo;

import java.util.zip.*;

/** A form is one static model with a fresh rest pose. No local texture identifiers leave the client. */
final class FilmForm {
    static String key(byte[] bytes) { return "v/"+AvatarData.hash(bytes); }
    static FilmArt read(String key,byte[] bytes) {
        if (bytes.length==0 || bytes.length>FilmArt.MAX || !key(bytes).equals(key)) return null;
        var art=FilmArt.read(bytes);
        return art!=null && art.shape()==1 && art.frames().size()==1 && art.frames().get(0).time()==0?art:null;
    }
    // Only the wire representation is compressed. Apply the photo's usual artwork limit to decoded bytes.
    static byte[] pack(byte[] raw) {
        if (raw.length==0 || raw.length>FilmArt.MAX) return null;
        var zip=new Deflater(Deflater.BEST_SPEED);
        try {
            zip.setInput(raw);zip.finish();
            var data=new byte[raw.length];
            int used=zip.deflate(data);
            return zip.finished()?java.util.Arrays.copyOf(data,used):raw;
        } finally { zip.end(); }
    }
    static byte[] unpack(byte[] data,int remaining) {
        int max=Math.min(remaining,FilmArt.MAX);
        if (max<=0 || data.length==0 || data.length>FilmArt.MAX) return null;
        if (data[0]==1 || data[0]==2) return data.length<=max?data:null; // Uncompressed FilmArt.
        var zip=new Inflater();
        try {
            zip.setInput(data);
            var raw=new byte[max+1];
            int n=zip.inflate(raw);
            if (!zip.finished() || zip.getRemaining()!=0 || n==0 || n>max) return null;
            return java.util.Arrays.copyOf(raw,n);
        } catch (DataFormatException invalid) { return null; }
        finally { zip.end(); }
    }
}
