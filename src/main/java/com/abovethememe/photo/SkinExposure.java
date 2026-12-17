package com.abovethememe.photo;

import com.abovethememe.client.slice.PaperPlayer;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.entity.player.PlayerModelPart;
import java.nio.ByteBuffer;
import static org.lwjgl.opengl.GL11.*;

/** Read only an already bound player skin. Never take a URL or a texture path from a packet. */
final class SkinExposure {
    static int flags(AbstractClientPlayer player) {
        int flags=PaperPlayer.slim(player)?128:0;
        for (var part:PlayerModelPart.values()) if (player.isModelPartShown(part)) flags|=part.getMask();
        return flags;
    }
    static byte[] capture(AbstractClientPlayer player) {
        var id=PaperPlayer.surface(player);
        var tex=Minecraft.getInstance().getTextureManager().getTexture(id,null);
        int flags=flags(player);
        if (tex==null) {
            // A first-person player may never have drawn the packaged skin.
            var source=Minecraft.getInstance().getResourceManager().getResource(id);
            if (source.isEmpty()) return null;
            try (var stream=source.get().open();var image=NativeImage.read(stream)) {
                return pixels(image,flags);
            } catch (java.io.IOException ignored) { return null; }
        }
        if (tex instanceof TextureAtlas) return null;
        if (tex instanceof DynamicTexture dyn && dyn.getPixels()!=null) return pixels(dyn.getPixels(),flags);
        // HttpTexture and skin loaders can release their CPU image as soon as the upload is complete.
        int old=glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            glBindTexture(GL_TEXTURE_2D,tex.getId());
            int side=glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_WIDTH);
            if (side<64 || side>2048 || glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_HEIGHT)!=side) return null;
            try (var image=new NativeImage(side,side,false)) {
                image.downloadTexture(0,false);
                return pixels(image,flags);
            }
        } finally { glBindTexture(GL_TEXTURE_2D,old); }
    }
    static byte[] pixels(NativeImage image,int flags) {
        int side=image.getWidth();
        if (side<64 || side>2048 || side!=image.getHeight()) return null;
        int size=side>=256?256:side>=128?128:64;
        var result=ByteBuffer.allocate(1+size*size*4);
        result.put((byte)flags);
        for (int y=0;y<size;y++) for (int x=0;x<size;x++)
            result.putInt(image.getPixelRGBA(x*side/size,y*side/size));
        return result.array();
    }
}
