package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggPhoto;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.*;

import static com.abovethememe.core.egg.EggPhoto.*;

/** RGB pixels stay in memory and in OpenGL row order. Never ask ImageIO to select a codec from incoming data. */
final class EggCodec {
    private EggCodec() {}

    static EggPhoto compress(int epoch, boolean menu, byte[] bgr) throws IOException {
        var image = new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_3BYTE_BGR);
        System.arraycopy(bgr,0,((DataBufferByte)image.getRaster().getDataBuffer()).getData(),0,bgr.length);
        var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            var param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            for (float quality : new float[]{.91f, .78f, .59f, .41f, .25f}) {
                var bytes = new ByteArrayOutputStream(MAX_BYTES);
                try (var stream = new MemoryCacheImageOutputStream(bytes)) {
                    writer.setOutput(stream);
                    param.setCompressionQuality(quality);
                    // Preserve coloured text edges in the first two quality tiers.
                    var metadata = writer.getDefaultImageMetadata(new javax.imageio.ImageTypeSpecifier(image),param);
                    if (quality >= .78f && menu) {
                        var format = metadata.getNativeMetadataFormatName();
                        var root = (javax.imageio.metadata.IIOMetadataNode)metadata.getAsTree(format);
                        var channels = root.getElementsByTagName("componentSpec");
                        for (int i=0;i<channels.getLength();i++) {
                            var channel = (javax.imageio.metadata.IIOMetadataNode)channels.item(i);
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
        } finally {
            writer.dispose();
        }
    }

    static byte[] expand(EggPhoto frame) throws IOException {
        if (!frame.valid()) return null;
        var reader = ImageIO.getImageReadersByFormatName("jpeg").next();
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(frame.bytes()))) {
            reader.setInput(stream,true,true);
            if (reader.getWidth(0) != WIDTH || reader.getHeight(0) != HEIGHT) return null;
            var param = reader.getDefaultReadParam();
            var pixels = new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_3BYTE_BGR);
            param.setDestination(pixels);
            reader.read(0,param);
            return ((DataBufferByte)pixels.getRaster().getDataBuffer()).getData();
        } finally {
            reader.dispose();
        }
    }
}
