package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggPhoto;

import javax.imageio.*;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Transparency;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.Raster;
import java.awt.image.DataBufferByte;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

import static com.abovethememe.core.egg.EggPhoto.*;

/** Bounded game frames. A skipped delta never invalidates the next one. */
final class EggCodec {
    private EggCodec() {}

    record Pixels(int width, int height, byte[] bgr) {}

    // Each direction has its own small pool. Raw 720p arrays otherwise become hundreds
    // of megabytes of short-lived large allocations per second on a two-way link.
    private static final class Buffers {
        private final ArrayBlockingQueue<byte[]> free = new ArrayBlockingQueue<>(3);
        byte[] borrow(int size) {
            byte[] data;
            while ((data = free.poll()) != null) if (data.length == size) return data;
            return new byte[size];
        }
        void release(Pixels p) { free.offer(p.bgr); }
    }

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

        private float quality;
        private final Buffers buffers = new Buffers();

        byte[] borrow(int size) { return buffers.borrow(size); }

        EggPhoto next(int session, boolean menu, Pixels pixels, long now) throws IOException {
            return next(session,menu,pixels,now,MAX_BYTES);
        }

        EggPhoto next(int session, boolean menu, Pixels pixels, long now, int targetBytes) throws IOException {
            var before = previous;
            try {
                return encode(session,menu,pixels,now,targetBytes);
            } finally {
                Pixels retired = previous == pixels ? before : pixels;
                if (retired != null && retired != previous && (key == null || retired != key.source))
                    buffers.release(retired);
            }
        }

        private EggPhoto encode(int session, boolean menu, Pixels pixels, long now, int targetBytes) throws IOException {
            boolean sameView = cached != null && cached.session() == session && cached.menu() == menu
                    && previous.width == pixels.width && previous.height == pixels.height;
            boolean still = sameView && Arrays.equals(previous.bgr,pixels.bgr);
            if (!sameView) {
                key = null;
                quality = targetBytes < 40_000 ? (menu ? .60f : .50f) : menu ? .79f : .73f;
                retry = 0;
            }
            if (still && refined && (!cached.differential() || now < refresh)) {
                if (now < heartbeat) return null;
                heartbeat = now + 450_000_000L;
                return cached;
            }
            // A small but noisy frame can technically fit lossless while costing ten
            // times more than this connection can deliver in one display interval.
            int limit = still && targetBytes >= 40_000 ? MAX_BYTES : targetBytes;
            EggPhoto frame = null;
            if (key != null && now < refresh && key.similar(pixels)) {
                if (difference == null || difference.length != pixels.bgr.length)
                    difference = new byte[pixels.bgr.length];
                key.xor(difference,pixels.bgr);
                frame = exact(session,menu,pixels,difference,key,limit);
            }
            if (frame == null && (still || retry-- <= 0)) {
                frame = exact(session,menu,pixels,pixels.bgr,null,limit);
                retry = frame == null ? 120 : 0;
                if (frame != null) {
                    key = new Reference(pixels);
                    refresh = now + 900_000_000L;
                }
            }
            if (frame == null) {
                frame = jpeg(session,menu,pixels,still && targetBytes >= 40_000,quality);
                if (frame != null && !still) {
                    // Tune the next picture instead of paying for several JPEG passes on every turn.
                    float ratio = frame.bytes().length/(float)targetBytes;
                    float change = Math.max(-.13f,Math.min(.035f,(1-ratio)*.22f));
                    float floor = targetBytes < 15_000 ? .24f : targetBytes < 40_000 ? .32f : menu ? .58f : .51f;
                    quality = Math.max(floor,Math.min(.91f,quality+change));
                }
            }
            if (frame == null) return null;
            refined = still || frame.lossless();
            previous = pixels;
            cached = frame;
            heartbeat = now + 450_000_000L;
            return frame;
        }
    }

    static final class Decoder {
        private final Buffers buffers = new Buffers();
        private volatile Reference key;

        // Only the immutable delta base can outlive presentation.
        void release(Pixels pixels) {
            var base = key;
            if (base == null || pixels != base.source) buffers.release(pixels);
        }

        Pixels next(EggPhoto frame) throws IOException {
            if (!frame.valid()) return null;
            if (!frame.lossless()) return decodeJpeg(frame,buffers);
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

    private static EggPhoto exact(int session, boolean menu, Pixels pixels, byte[] data, Reference key, int limit) {
        byte[] packed = new byte[limit];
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

    private static final ComponentColorModel SRGB = new ComponentColorModel(
            ColorSpace.getInstance(ColorSpace.CS_sRGB),false,false,Transparency.OPAQUE,DataBuffer.TYPE_BYTE);

    private static BufferedImage image(Pixels pixels) {
        var data = new DataBufferByte(pixels.bgr,pixels.bgr.length);
        var raster = Raster.createInterleavedRaster(data,pixels.width,pixels.height,pixels.width*3,3,
                new int[]{2,1,0},null);
        return new BufferedImage(SRGB,raster,false,null);
    }

    private static EggPhoto jpeg(int epoch, boolean menu, Pixels pixels, boolean still, float moving) throws IOException {
        var image = image(pixels);
        var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            var param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            var bytes = new ByteArrayOutputStream(96*1024);
            // Avoid repeatedly compressing a moving screen at qualities that cannot fit on the wire.
            float[] qualities = still ? new float[]{.95f, .80f, .60f, .32f, .09f}
                    : new float[]{moving, moving*.58f, .20f, .07f};
            for (float quality : qualities) {
                bytes.reset();
                try (var stream = new MemoryCacheImageOutputStream(bytes)) {
                    writer.setOutput(stream);
                    param.setCompressionQuality(quality);
                    var metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(image),param);
                    if (menu && still && quality >= .76f) {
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

    private static Pixels decodeJpeg(EggPhoto frame, Buffers buffers) throws IOException {
        var reader = ImageIO.getImageReadersByFormatName("jpeg").next();
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(frame.bytes()))) {
            reader.setInput(stream,true,true);
            int w = reader.getWidth(0), h = reader.getHeight(0);
            if (!dimensions(w,h)) return null;
            var param = reader.getDefaultReadParam();
            var pixels = new Pixels(w,h,buffers.borrow(w*h*3));
            param.setDestination(image(pixels));
            reader.read(0,param);
            return pixels;
        } finally { reader.dispose(); }
    }
}
