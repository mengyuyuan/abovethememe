package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.item.*;
import java.nio.ByteBuffer;
import java.util.*;

final class FilmItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static FilmItemRenderer instance;
    private static final Map<ByteBuffer,FilmDisplay.Mesh> cache=new LinkedHashMap<>(32,.75f,true);
    private FilmItemRenderer(Minecraft mc) { super(mc.getBlockEntityRenderDispatcher(),mc.getEntityModels()); }
    static FilmItemRenderer instance() {
        if (instance==null) instance=new FilmItemRenderer(Minecraft.getInstance());
        return instance;
    }
    static void clear() {
        cache.values().forEach(FilmDisplay.Mesh::close);
        cache.clear();
    }

    @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,
                                       MultiBufferSource buffers,int light,int overlay) {
        var bytes=PhotoPort.tag(stack).getByteArray("FilmMesh");
        if (bytes.length>0 && bytes.length<=FilmArt.ITEM) {
            var key=ByteBuffer.wrap(bytes);
            var mesh=cache.get(key);
            if (mesh==null) {
                var art=FilmArt.read(bytes);
                if (art!=null) {
                    if (cache.size()>=64) cache.remove(cache.keySet().iterator().next()).close();
                    mesh=new FilmDisplay.Mesh(art);
                    cache.put(key,mesh);
                }
            }
            if (mesh!=null) {
                mesh.draw(pose,buffers,light,0);
                return;
            }
        }
        FilmDisplay.silhouette(pose,buffers,light,0);
    }
}
