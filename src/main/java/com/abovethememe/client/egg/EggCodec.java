package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggPhoto;

import javax.imageio.*;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

import static com.abovethememe.core.egg.EggPhoto.*;

/** Bounded game frames. A skipped delta never invalidates the next one. */
final class EggCodec {
    private EggCodec() {}

    record Pixels(int width, int height, byte[] bgr) {}

    private static int hash(byte[] bytes) {
        var crc = new java.util.zip.CRC32();
        crc.update(bytes);
        return (int)crc.getValue();
    }

    /** A delta only depends on the last full lossless frame. Never chain deltas. */
    private record Reference(Pixels source,int checksum) {
        Reference(Pixels pixels) { this(pixels,hash(pixels.bgr)); }

        boolean matches(Pixels pixels) {
            return source.width == pixels.width && source.height == pixels.height;
        }

        // A turn changes most of the screen. Don't run a whole extra compression pass for that.
        boolean similar(Pixels pixels) {
            if (!matches(pixels)) return false;
            byte[] a = pixels.bgr, b = source.bgr;
            int changes = 0;
            for (int i=0;i<a.length;i+=397)
                if (a[i]!=b[i] && ++changes*397L > a.length/6) return false;
            return true;
        }

        void xor(byte[] output, byte[] data) {
            byte[] base = source.bgr;
            for (int i=0;i<base.length;i++) output[i] = (byte)(data[i]^base[i]);
        }
    }

    /** Owned by one encoder thread. Idle frames have a heartbeat, moving views stay independent. */
    static final class Encoder {
        private Pixels previous;
        private EggPhoto cached;
        private Reference key;
        private long heartbeat, refresh;
        private int retry;
        private boolean refined;
        private byte[] difference;

        EggPhoto next(int session, boolean menu, Pixels pixels, long now) throws IOException {
            boolean sameView = cached != null && cached.session() == session && cached.menu() == menu
                    && previous.width == pixels.width && previous.height == pixels.height;
            boolean still = sameView && Arrays.equals(previous.bgr,pixels.bgr);
            if (!sameView) {
                key = null;
                retry = 0;
            }
            if (still && refined && (!cached.differential() || now < refresh)) {
                if (now < heartbeat) return null;
                heartbeat = now + 450_000_000L;
                return cached;
            }
            EggPhoto frame = null;
            if (key != null && now < refresh && key.similar(pixels)) {
                if (difference == null || difference.length != pixels.bgr.length)
                    difference = new byte[pixels.bgr.length];
                key.xor(difference,pixels.bgr);
                frame = exact(session,menu,pixels,difference,key);
            }
            if (frame == null && (still || retry-- <= 0)) {
                frame = exact(session,menu,pixels,pixels.bgr,null);
                retry = frame == null ? 24 : 0;
                if (frame != null) {
                    key = new Reference(pixels);
                    refresh = now + 900_000_000L;
                }
            }
            if (frame == null) frame = still && !cached.differential() ? cached : jpeg(session,menu,pixels);
            if (frame == null) return null;
            refined = still || frame.lossless();
            previous = pixels;
            cached = frame;
            heartbeat = now + 450_000_000L;
            return frame;
        }
    }

    static final class Decoder {
        private Reference key;

        Pixels next(EggPhoto frame) throws IOException {
            if (!frame.valid()) return null;
            if (!frame.lossless()) return decodeJpeg(frame);
            byte[] bytes = frame.bytes();
            boolean delta = frame.differential();
            if (delta && (key == null || ByteBuffer.wrap(bytes).getInt(8)!=key.checksum)) return null;
            Pixels result = unpack(bytes,delta ? 12 : 8);
            if (result == null) return null;
            if (delta) {
                if (!key.matches(result)) return null;
                key.xor(result.bgr,result.bgr);
            } else key = new Reference(result);
            return result;
        }
    }

    private static EggPhoto exact(int session, boolean menu, Pixels pixels, byte[] data, Reference key) {
        byte[] packed = new byte[MAX_BYTES];
        var header = ByteBuffer.wrap(packed);
        header.putInt(key == null ? RGB : DELTA).putShort((short)pixels.width).putShort((short)pixels.height);
        if (key != null) header.putInt(key.checksum);
        int offset = header.position();
        Deflater codec = new Deflater(Deflater.BEST_SPEED);
        try {
            codec.setInput(data);
            codec.finish();
            int n = codec.deflate(packed,offset,packed.length-offset);
            if (!codec.finished()) return null;
            return new EggPhoto(session,menu,Arrays.copyOf(packed,n+offset));
        } finally { codec.end(); }
    }

    private static Pixels unpack(byte[] bytes,int offset) {
        ByteBuffer header = ByteBuffer.wrap(bytes);
        int width = header.getShort(4), height = header.getShort(6);
        // Dimensions checked by EggPhoto.valid before entering here.
        byte[] data = new byte[width*height*3];
        Inflater codec = new Inflater();
        try {
            codec.setInput(bytes,offset,bytes.length-offset);
            if (codec.inflate(data) != data.length || !codec.finished() || codec.getRemaining()!=0) return null;
            return new Pixels(width,height,data);
        } catch (DataFormatException ex) {
            return null;
        } finally { codec.end(); }
    }

    private static EggPhoto jpeg(int epoch, boolean menu, Pixels pixels) throws IOException {
        var image = new BufferedImage(pixels.width,pixels.height,BufferedImage.TYPE_3BYTE_BGR);
        System.arraycopy(pixels.bgr,0,((DataBufferByte)image.getRaster().getDataBuffer()).getData(),0,pixels.bgr.length);
        var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            var param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            var bytes = new ByteArrayOutputStream(96*1024);
            for (float quality : new float[]{menu ? .96f : .91f, .76f, .50f, .24f, .07f}) {
                bytes.reset();
                try (var stream = new MemoryCacheImageOutputStream(bytes)) {
                    writer.setOutput(stream);
                    param.setCompressionQuality(quality);
                    var metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(image),param);
                    if (menu && quality >= .76f) {
                        var format = metadata.getNativeMetadataFormatName();
                        var root = (IIOMetadataNode)metadata.getAsTree(format);
                        var channels = root.getElementsByTagName("componentSpec");
                        for (int i=0;i<channels.getLength();i++) {
                            var channel = (IIOMetadataNode)channels.item(i);
                            channel.setAttribute("HsamplingFactor","1");
                            channel.setAttribute("VsamplingFactor","1");
                        }
                        metadata.setFromTree(format,root);
                    }
                    writer.write(null,new IIOImage(image,null,metadata),param);
                }
                if (bytes.size() <= MAX_BYTES) return new EggPhoto(epoch,menu,bytes.toByteArray());
            }
            return null;
        } finally { writer.dispose(); }
    }

    private static Pixels decodeJpeg(EggPhoto frame) throws IOException {
        var reader = ImageIO.getImageReadersByFormatName("jpeg").next();
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(frame.bytes()))) {
            reader.setInput(stream,true,true);
            int w = reader.getWidth(0), h = reader.getHeight(0);
            if (!dimensions(w,h)) return null;
            var param = reader.getDefaultReadParam();
            var image = new BufferedImage(w,h,BufferedImage.TYPE_3BYTE_BGR);
            param.setDestination(image);
            reader.read(0,param);
            return new Pixels(w,h,((DataBufferByte)image.getRaster().getDataBuffer()).getData());
        } finally { reader.dispose(); }
    }
}
