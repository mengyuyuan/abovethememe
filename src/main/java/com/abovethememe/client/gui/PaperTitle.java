package com.abovethememe.client.gui;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.PaperContent;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.image.DataBufferInt;
import java.util.Random;

/** The paper grain is shared by ink. A deferred layer must not replace another hand's texture
 * while the previous person is still queued. The glyph sequences belong to the individual sheet. */
final class PaperTitle {
    private static final int W=512, H=768, RUNES=48, VERSES=4;
    private static final java.util.Map<Integer,ResourceLocation> textures=new java.util.HashMap<>();
    private static boolean unavailable;
    final PaperContent content;
    final ResourceLocation texture;
    final int ink;
    private final FormattedCharSequence[] heading;
    private final FormattedCharSequence[] runes=new FormattedCharSequence[RUNES];
    private final FormattedCharSequence[] verses=new FormattedCharSequence[VERSES];
    private final float width;

    FormattedCharSequence[] heading() { return heading; }
    FormattedCharSequence rune(int i) { return runes[i]; }
    FormattedCharSequence verse(int i) { return verses[i]; }
    float nameWidth() { return width; }
    float nameHeight() { return .008f+.035f*heading.length; }
    static boolean available() { return !unavailable; }

    // The title is a separate floating surface. Break at code-point boundaries, never at seven glyphs.
    static String[] lines(String text) {
        int n=text.codePointCount(0,text.length());
        int units=text.codePoints().map(c->c<=255?1:2).sum();
        int count=Math.min(3,Math.max(1,(units+17)/18));
        if (count==2) {
            int split=text.lastIndexOf(" · ");
            if (split<0) split=text.lastIndexOf('：');
            if (split<0) split=text.lastIndexOf(' ');
            if (split>0 && split>=text.length()/4 && split<=text.length()*3/4)
                return new String[]{text.substring(0,split),text.substring(split)};
        }
        String[] result=new String[count];
        int offset=0;
        for (int i=0;i<count;i++) {
            int end=text.offsetByCodePoints(0,(n*(i+1)+count-1)/count);
            result[i]=text.substring(offset,end);
            offset=end;
        }
        return result;
    }

    // Keep the inscription stable between frames. Only the drawn positions move.
    static String[] inscription(PaperContent data) {
        var random=new Random(data.hashCode());
        String[] words=new String[RUNES+VERSES];
        for (int i=0;i<words.length;i++) {
            StringBuilder word=new StringBuilder();
            int n=i<RUNES ? 1 : 13+random.nextInt(7);
            for (int j=0;j<n;j++) {
                if (j>0 && j%5==0) word.append(' ');
                word.append((char)('a'+random.nextInt(26)));
            }
            words[i]=word.toString();
        }
        return words;
    }

    static PaperTitle prepare(PaperTitle previous,PaperContent data) {
        if (unavailable) return null;
        if (previous!=null && data.equals(previous.content)) return previous;
        try {
            return new PaperTitle(data);
        } catch (RuntimeException | LinkageError | java.awt.AWTError failed) {
            // Leave the vanilla held item in place if the image backend is unavailable.
            unavailable=true;
            return null;
        }
    }

    private PaperTitle(PaperContent data) {
        content=data;
        ink=PaperEtching.ink(data);
        texture=textures.computeIfAbsent(ink,PaperTitle::upload);
        String[] names=lines(data.title());
        heading=new FormattedCharSequence[names.length];
        int units=0;
        for (int i=0;i<heading.length;i++) {
            String name=names[i].strip().replaceFirst("^·\\s*","");
            heading[i]=Component.literal(name).getVisualOrderText();
            units=Math.max(units,name.codePoints().map(c->c<=255?1:2).sum());
        }
        width=Math.min(.34f,.038f+.015f*units);
        String[] words=inscription(data);
        for (int i=0;i<runes.length;i++) runes[i]=ThreadMesh.script(words[i]);
        for (int i=0;i<verses.length;i++) verses[i]=ThreadMesh.script(words[runes.length+i]);
    }

    private static ResourceLocation upload(int ink) {
        ResourceLocation id=ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,
                "dynamic/trait_title/"+Integer.toHexString(ink));
        var art=PaperEtching.paint(ink);
        int[] colors=((DataBufferInt)art.getRaster().getDataBuffer()).getData();
        var pixels=new NativeImage(W,H,false);
        for (int y=0;y<H;y++) for (int x=0;x<W;x++) {
            int c=colors[y*W+x];
            pixels.setPixelRGBA(x,y,(c&0xFF00FF00)|((c&255)<<16)|((c>>>16)&255));
        }
        var texture=new DynamicTexture(pixels);
        texture.setFilter(true,false);
        Minecraft.getInstance().getTextureManager().register(id,texture);
        return id;
    }
}
